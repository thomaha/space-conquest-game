package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Sequential, fixed-price allocation for buyers sharing local market stock. */
public final class MarketPurchaseQueue {
    public record StockKey(String hubId, String resourceId) {
        public StockKey {
            if (blank(hubId) || blank(resourceId)) throw new IllegalArgumentException("Invalid market stock key");
        }
    }

    public record Receipt(long submissionSequence, String requestId, String buyerId,
                          String hubId, String resourceId, double unitPricePerKg,
                          double purchasedKg, double paymentCredits,
                          double hubProceedsCredits, String tariffRecipientId,
                          double tariffCredits) {}

    public record Settlement(List<Receipt> receipts, Map<StockKey, Double> remainingStockKg,
                              Map<String, Double> remainingBuyerCredits,
                              Map<String, Double> openingHubCreditDebtCredits) {
        public Settlement {
            receipts = List.copyOf(receipts);
            remainingStockKg = Map.copyOf(remainingStockKg);
            remainingBuyerCredits = Map.copyOf(remainingBuyerCredits);
            openingHubCreditDebtCredits = openingHubCreditDebtCredits == null
                    ? Map.of() : Map.copyOf(openingHubCreditDebtCredits);
        }

        public Settlement(List<Receipt> receipts, Map<StockKey, Double> remainingStockKg,
                          Map<String, Double> remainingBuyerCredits) {
            this(receipts, remainingStockKg, remainingBuyerCredits, Map.of());
        }
    }

    private record Request(long sequence, String requestId, String buyerId, String hubId,
                           String resourceId, double requestedKg, double unitPricePerKg,
                           double maximumPricePerKg, double hubProceedsPerKg,
                           String tariffRecipientId) {}

    private final Map<StockKey, Double> remainingStockKg;
    private final Map<String, Double> remainingBuyerCredits;
    private final Map<String, Double> openingHubCreditDebtCredits;
    private final List<Request> pendingRequests = new ArrayList<>();
    private final List<Receipt> allReceipts = new ArrayList<>();
    private final java.util.Set<String> requestIds = new HashSet<>();
    private long nextSequence;
    private boolean closed;

    public MarketPurchaseQueue(Map<StockKey, Double> openingStockKg,
                              Map<String, Double> openingBuyerCredits) {
        this(openingStockKg, openingBuyerCredits, Map.of());
    }

    private MarketPurchaseQueue(Map<StockKey, Double> openingStockKg,
                               Map<String, Double> openingBuyerCredits,
                               Map<String, Double> openingHubCreditDebtCredits) {
        this.remainingStockKg = validatedStock(openingStockKg);
        this.remainingBuyerCredits = validatedCredits(openingBuyerCredits);
        this.openingHubCreditDebtCredits = validatedCredits(openingHubCreditDebtCredits);
    }

    /** Opens one live market-clearing session from current hub stock and facility funding. */
    public static MarketPurchaseQueue openFor(GameState state) {
        Map<StockKey, Double> stock = new HashMap<>();
        for (CommercialHub hub : state.commercialHubs()) for (var order : hub.activeOrders().values())
            stock.put(new StockKey(hub.id(), order.resourceId()), order.supplyKg());
        Map<String, Double> credits = new HashMap<>();
        Map<String, Double> hubCreditDebt = new HashMap<>();
        state.marketAccounts().forEach(account -> hubCreditDebt.put(account.hubId(),
                account.demandBackedCreditDebtCredits()));
        Map<String, IndustryAccount> accounts = new HashMap<>();
        state.industryAccounts().forEach(account -> accounts.put(account.facilityId(), account));
        Map<String, Corporation> corporations = new HashMap<>();
        state.corporations().forEach(owner -> corporations.putIfAbsent(owner.id(), owner));
        Map<String, Empire> empires = new HashMap<>();
        state.empires().forEach(owner -> empires.putIfAbsent(owner.id(), owner));
        var corporationIds = corporations.keySet();
        for (IndustrialFacility facility : state.industrialFacilities()) {
            String buyerId = purchaseAccountId(facility);
            double balance = facilityBalance(facility, accounts, corporations, empires);
            credits.put(buyerId, Math.max(0.0, balance));
        }
        state.corporations().forEach(owner -> credits.put(entityBuyerId(corporationIds, owner.id()),
                Math.max(0.0, owner.liquidCapitalReserves())));
        state.empires().forEach(owner -> credits.put(entityBuyerId(corporationIds, owner.id()),
                Math.max(0.0, owner.treasuryCredits())));
        return new MarketPurchaseQueue(stock, credits, hubCreditDebt);
    }

    public static String entityBuyerId(GameState state, String entityId) {
        if (state.corporations().stream().anyMatch(owner -> owner.id().equals(entityId)))
            return "corporation:" + entityId;
        return "empire:" + entityId;
    }

    private static String entityBuyerId(java.util.Set<String> corporationIds, String entityId) {
        return corporationIds.contains(entityId) ? "corporation:" + entityId : "empire:" + entityId;
    }

    public static String purchaseAccountId(IndustrialFacility facility) {
        if (IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType()))
            return "corporation:" + facility.ownerEntityId();
        if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType()))
            return "facility:" + facility.id();
        if (IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()))
            return "hive:" + facility.id();
        return "empire:" + facility.ownerEntityId();
    }

    private static double facilityBalance(IndustrialFacility facility, Map<String, IndustryAccount> accounts,
                                          Map<String, Corporation> corporations,
                                          Map<String, Empire> empires) {
        if (IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) return Double.MAX_VALUE;
        if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType()))
            return accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()))
                    .operatingCashCredits();
        if (IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) {
            Corporation owner = corporations.get(facility.ownerEntityId());
            return owner == null ? 0.0 : owner.liquidCapitalReserves();
        }
        Empire owner = empires.get(facility.ownerEntityId());
        return owner == null ? 0.0 : owner.treasuryCredits();
    }

    /** Records one request at its currently posted buyer price. */
    public long submit(String requestId, String buyerId, String hubId, String resourceId,
                       double requestedKg, double buyerPricePerKg, double maximumPricePerKg) {
        if (closed) throw new IllegalStateException("Market purchase queue has been closed");
        if (blank(requestId) || blank(buyerId) || blank(hubId) || blank(resourceId)
                || !Double.isFinite(requestedKg) || requestedKg < 0.0
                || !Double.isFinite(buyerPricePerKg) || buyerPricePerKg < 0.0
                || Double.isNaN(maximumPricePerKg) || maximumPricePerKg < 0.0) {
            throw new IllegalArgumentException("Invalid market purchase request");
        }
        return submit(requestId, buyerId, hubId, resourceId, requestedKg, buyerPricePerKg,
                maximumPricePerKg, buyerPricePerKg, null);
    }

    /** Records a purchase where the government tariff is separate from hub proceeds. */
    public long submit(String requestId, String buyerId, String hubId, String resourceId,
                       double requestedKg, double totalPricePerKg, double maximumPricePerKg,
                       double hubProceedsPerKg, String tariffRecipientId) {
        if (closed || blank(requestId) || blank(buyerId) || blank(hubId) || blank(resourceId)
                || !Double.isFinite(requestedKg) || requestedKg < 0.0
                || !Double.isFinite(totalPricePerKg) || totalPricePerKg < 0.0
                || Double.isNaN(maximumPricePerKg) || maximumPricePerKg < 0.0
                || !Double.isFinite(hubProceedsPerKg) || hubProceedsPerKg < 0.0
                || hubProceedsPerKg > totalPricePerKg + 1e-9
                || (totalPricePerKg - hubProceedsPerKg > 1e-9
                && blank(tariffRecipientId))) {
            throw new IllegalArgumentException("Invalid market purchase request");
        }
        requestedKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(requestedKg);
        if (!remainingBuyerCredits.containsKey(buyerId) || !requestIds.add(requestId))
            throw new IllegalArgumentException("Unknown buyer funds or duplicate market request ID");
        long sequence = nextSequence++;
        pendingRequests.add(new Request(sequence, requestId, buyerId, hubId, resourceId,
                requestedKg, totalPricePerKg, maximumPricePerKg, hubProceedsPerKg,
                tariffRecipientId));
        return sequence;
    }

    /** Records a request with a queue-generated unique ID when the caller needs only its receipt. */
    public long submit(String buyerId, String hubId, String resourceId, double requestedKg,
                       double buyerPricePerKg, double maximumPricePerKg) {
        return submit("market-purchase-" + nextSequence, buyerId, hubId, resourceId,
                requestedKg, buyerPricePerKg, maximumPricePerKg);
    }

    public long submit(String buyerId, String hubId, String resourceId, double requestedKg,
                       double totalPricePerKg, double maximumPricePerKg,
                       double hubProceedsPerKg, String tariffRecipientId) {
        return submit("market-purchase-" + nextSequence, buyerId, hubId, resourceId,
                requestedKg, totalPricePerKg, maximumPricePerKg, hubProceedsPerKg,
                tariffRecipientId);
    }

    /** Synchronizes stock made available or consumed by a processor not yet migrated to this queue. */
    public void reconcileStock(String hubId, String resourceId, double availableKg) {
        if (closed || !Double.isFinite(availableKg) || availableKg < 0.0)
            throw new IllegalArgumentException("Invalid market stock reconciliation");
        remainingStockKg.put(new StockKey(hubId, resourceId),
                com.spaceconquest.engine.PhysicalUnitRounding.kilograms(availableKg));
    }

    /** Synchronizes a buyer account after wages, sales or other account activity in the phase. */
    public void reconcileBuyerCredits(String buyerId, double availableCredits) {
        if (closed || blank(buyerId) || !Double.isFinite(availableCredits) || availableCredits < 0.0)
            throw new IllegalArgumentException("Invalid buyer balance reconciliation");
        remainingBuyerCredits.put(buyerId, availableCredits);
    }

    public double availableStockKg(String hubId, String resourceId) {
        return remainingStockKg.getOrDefault(new StockKey(hubId, resourceId), 0.0);
    }

    public double availableBuyerCredits(String buyerId) {
        return remainingBuyerCredits.getOrDefault(buyerId, 0.0);
    }

    /** Clears the current phase in submission order without resetting sequence or balances. */
    public List<Receipt> settlePending() {
        if (closed) throw new IllegalStateException("Market purchase queue has been closed");
        List<Receipt> receipts = new ArrayList<>(pendingRequests.size());
        for (Request request : pendingRequests) {
            StockKey key = new StockKey(request.hubId(), request.resourceId());
            double availableKg = remainingStockKg.getOrDefault(key, 0.0);
            double availableCredits = remainingBuyerCredits.getOrDefault(request.buyerId(), 0.0);
            boolean priceAccepted = request.unitPricePerKg() <= request.maximumPricePerKg();
            double affordableKg = request.unitPricePerKg() <= 0.0
                    ? request.requestedKg() : wholeAffordableKilograms(availableCredits / request.unitPricePerKg());
            double acquiredKg = priceAccepted ? Math.min(request.requestedKg(),
                    Math.min(availableKg, affordableKg)) : 0.0;
            double payment = acquiredKg * request.unitPricePerKg();
            remainingStockKg.put(key, Math.max(0.0, availableKg - acquiredKg));
            remainingBuyerCredits.put(request.buyerId(), Math.max(0.0, availableCredits - payment));
            var receipt = new Receipt(request.sequence(), request.requestId(), request.buyerId(),
                    request.hubId(), request.resourceId(), request.unitPricePerKg(), acquiredKg,
                    payment, acquiredKg * request.hubProceedsPerKg(), request.tariffRecipientId(),
                    Math.max(0.0, payment - acquiredKg * request.hubProceedsPerKg()));
            receipts.add(receipt);
            allReceipts.add(receipt);
        }
        pendingRequests.clear();
        return List.copyOf(receipts);
    }

    /** Checks whether every current request can be filled without changing queue balances. */
    public boolean canFullySettlePending() {
        Map<StockKey, Double> stock = new HashMap<>(remainingStockKg);
        Map<String, Double> credits = new HashMap<>(remainingBuyerCredits);
        for (Request request : pendingRequests) {
            var key = new StockKey(request.hubId(), request.resourceId());
            double availableKg = stock.getOrDefault(key, 0.0);
            double availableCredits = credits.getOrDefault(request.buyerId(), 0.0);
            if (request.unitPricePerKg() > request.maximumPricePerKg()) return false;
            double affordableKg = request.unitPricePerKg() <= 0.0
                    ? request.requestedKg() : wholeAffordableKilograms(availableCredits / request.unitPricePerKg());
            if (Math.min(request.requestedKg(), Math.min(availableKg, affordableKg))
                    + 1e-9 < request.requestedKg()) return false;
            double payment = request.requestedKg() * request.unitPricePerKg();
            stock.put(key, availableKg - request.requestedKg());
            credits.put(request.buyerId(), availableCredits - payment);
        }
        return true;
    }

    /** Drops a candidate batch after a preflight check fails, without spending stock or funds. */
    public void discardPending() {
        if (closed) throw new IllegalStateException("Market purchase queue has been closed");
        pendingRequests.clear();
    }

    /** Closes the daily queue after the final dependent purchasing phase. */
    public Settlement finish() {
        if (closed) throw new IllegalStateException("Market purchase queue has been closed");
        settlePending();
        closed = true;
        return new Settlement(allReceipts, remainingStockKg, remainingBuyerCredits,
                openingHubCreditDebtCredits);
    }

    private static Map<StockKey, Double> validatedStock(Map<StockKey, Double> stock) {
        Map<StockKey, Double> copy = new HashMap<>();
        stock.forEach((key, amount) -> {
            if (key == null || amount == null || !Double.isFinite(amount) || amount < 0.0)
                throw new IllegalArgumentException("Invalid market opening stock");
            copy.put(key, com.spaceconquest.engine.PhysicalUnitRounding.kilograms(amount));
        });
        return copy;
    }

    private static double wholeAffordableKilograms(double affordableKg) {
        return Math.floor(affordableKg + 1e-9);
    }

    private static Map<String, Double> validatedCredits(Map<String, Double> credits) {
        Map<String, Double> copy = new HashMap<>();
        credits.forEach((buyer, amount) -> {
            if (blank(buyer) || amount == null || !Double.isFinite(amount) || amount < 0.0)
                throw new IllegalArgumentException("Invalid market buyer funds");
            copy.put(buyer, amount);
        });
        return copy;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
