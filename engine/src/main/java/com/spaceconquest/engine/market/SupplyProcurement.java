package com.spaceconquest.engine.market;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import java.util.*;

/** Funded local procurement. Creating or expiring a promise never creates inventory. */
public final class SupplyProcurement {
    private record HubMaterial(String hubId, String materialId) {}
    private record ContractRoute(String facilityId, String ownerId, String hubId) {}

    private SupplyProcurement() {}
    public static GameState accept(GameState state, String id, String facilityId, String hubId, String material,
                                   double quantity, double wholesalePrice, long deadline) {
        return accept(state, id, facilityId, hubId, material, quantity, wholesalePrice, deadline,
                GridSupplyPricing.forecast(state));
    }
    private static GameState accept(GameState state, String id, String facilityId, String hubId, String material,
                                   double quantity, double wholesalePrice, long deadline,
                                   GridSupplyPricing.Forecast forecast) {
        return accept(state, id, facilityId, hubId, material, quantity, wholesalePrice, deadline,
                forecast, FacilitySupplyPricing.quoteIndexes(state));
    }
    private static GameState accept(GameState state, String id, String facilityId, String hubId, String material,
                                   double quantity, double wholesalePrice, long deadline,
                                   GridSupplyPricing.Forecast forecast,
                                   FacilitySupplyPricing.QuoteIndexes quoteIndexes) {
        var hub = state.commercialHubs().stream().filter(h -> h.id().equals(hubId)).findFirst().orElse(null);
        if (hub == null) return state;
        return accept(state, id, facilityId, hubId, material, quantity, wholesalePrice, deadline,
                forecast, quoteIndexes, new HashMap<>(hub.activeOrders()));
    }
    private static GameState accept(GameState state, String id, String facilityId, String hubId, String material,
                                   double quantity, double wholesalePrice, long deadline,
                                   GridSupplyPricing.Forecast forecast,
                                   FacilitySupplyPricing.QuoteIndexes quoteIndexes,
                                   Map<String, MarketOrder> quoteOrders) {
        if (id == null || id.isBlank() || !Double.isFinite(quantity) || quantity <= 0 || !Double.isFinite(wholesalePrice)
                || wholesalePrice <= 0 || deadline < state.turn() || deadline - state.turn() > 360
                || state.businessLedger().contracts().stream().anyMatch(c -> c.id().equals(id))) return state;
        var hub = state.commercialHubs().stream().filter(h -> h.id().equals(hubId)).findFirst().orElse(null);
        var facility = state.industrialFacilities().stream().filter(f -> f.id().equals(facilityId)).findFirst().orElse(null);
        if (hub == null || facility == null || !hub.id().equals(state.facilityMarketHubIds().get(facility.id()))
                || !hub.entityId().equals(facility.planetId())
                || IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) return state;
        var order = quoteOrders.get(material);
        var quotedOrder = new MarketOrder(material, order == null ? 0 : order.supplyKg(),
                Math.max(order == null ? 0 : order.demandKg(), quantity / (deadline - state.turn() + 1)),
                order == null ? MarketProcessor.basePricePerKg(material) : order.pricePerKg(), 0,
                order == null ? null : order.oreInventory());
        var quoteHub = new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                hub.storageCapacityKg(), hub.currentStoredWeightKg(), hub.logisticsRangeUnits(),
                HubOrderBook.withOrder(quoteOrders, material, quotedOrder), hub.stockTargets(),
                hub.stockHistory(), hub.reservedTradeFuel(), hub.transactionProfitMarginRate());
        var offer = FacilitySupplyPricing.offers(state, quoteHub, forecast.tariffs().getOrDefault(hub.entityId(), .02),
                        forecast.productionEnergyKwh(), List.of(facility), material, quoteIndexes).stream()
                .filter(o -> o.supplierId().equals(facilityId) && o.materialId().equals(material)).findFirst().orElse(null);
        if (offer == null || wholesalePrice + 1e-8 < offer.retailPricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE
                || deadline < state.turn() + Math.ceil(offer.deliveryDays()) - 1) return state;
        var open = state.businessLedger().contracts().stream().filter(c -> c.openAt(state.turn())).toList();
        double committed = open.stream().filter(c -> c.facilityId().equals(facilityId) && c.materialId().equals(material))
                .mapToDouble(SupplyContract::remainingKg).sum();
        double room = MarketStoragePolicy.availableKg(state, hub) - open.stream()
                .filter(c -> c.hubId().equals(hubId)).mapToDouble(SupplyContract::remainingKg).sum();
        double cash = state.marketAccounts().stream().filter(a -> a.hubId().equals(hubId))
                .mapToDouble(MarketAccount::unsettledSalesCredits).findFirst().orElse(0);
        double payment = quantity * wholesalePrice;
        if (!Double.isFinite(payment) || payment > cash || quantity > room
                || committed + quantity > offer.quantityKg() * (deadline - state.turn() + 1) + 1e-6) return state;
        quoteOrders.put(material, quotedOrder);
        var contracts = new ArrayList<>(state.businessLedger().contracts());
        contracts.add(new SupplyContract(id, facilityId, facility.ownerEntityId(), hubId, material, quantity, 0,
                wholesalePrice, payment, state.turn(), deadline, SupplyContract.OPEN));
        GameState funded = state.toBuilder().businessLedger(state.businessLedger().withContracts(contracts)).marketAccounts(
                state.marketAccounts().stream().map(a -> !a.hubId().equals(hubId) ? a
                        : a.spendCash(payment)).toList()).build();
        return funded.toBuilder().financialDebtLedger(funded.financialDebtLedger()
                .recordSupplyContractFunding(hubId, id, payment, state.turn())).build();
    }
    public static GameState cancel(GameState state, String id) {
        var contract = state.businessLedger().contracts().stream().filter(c -> c.id().equals(id)
                && SupplyContract.OPEN.equals(c.status())).findFirst().orElse(null);
        return contract == null ? state : refund(state, contract, SupplyContract.CANCELLED);
    }
    private static GameState refund(GameState state, SupplyContract contract, String reason) {
        var accounts = new LinkedHashMap<String, MarketAccount>();
        state.marketAccounts().forEach(a -> accounts.put(a.hubId(), a));
        MarketAccount before = accounts.getOrDefault(contract.hubId(), new MarketAccount(contract.hubId(), 0.0));
        MarketAccount after = before.receive(contract.escrowCredits());
        accounts.put(contract.hubId(), after);
        double cashReturned = Math.max(0.0, after.unsettledSalesCredits() - before.unsettledSalesCredits());
        double debtRepaid = Math.max(0.0,
                before.demandBackedCreditDebtCredits() - after.demandBackedCreditDebtCredits());
        var ledger = state.financialDebtLedger().recordSupplyContractRefund(contract.hubId(), contract.id(),
                contract.escrowCredits(), cashReturned, debtRepaid, state.turn());
        return state.toBuilder().financialDebtLedger(ledger).marketAccounts(List.copyOf(accounts.values()))
                .businessLedger(state.businessLedger().withContracts(state.businessLedger().contracts().stream()
                        .map(c -> c.id().equals(contract.id()) ? c.closed(reason) : c).toList())).build();
    }
    public static GameState prepare(GameState state) {
        long turn = state.turn();
        var validRoutes = validContractRoutes(state);
        state = expireInvalidContracts(state, validRoutes, turn);
        // Long-lead production needs a funded order before present stock runs out.
        var forecast = GridSupplyPricing.forecast(state);
        var facilitiesByHub = MarketFacilityIndex.byHub(state, state.commercialHubs());
        var quoteIndexes = FacilitySupplyPricing.quoteIndexes(state);
        var accountsByFacility = new HashMap<String, IndustryAccount>();
        state.industryAccounts().forEach(account -> accountsByFacility.putIfAbsent(account.facilityId(), account));
        var committedByHubMaterial = committedByHubMaterial(state, turn);
        var cashByHub = cashByHub(state);
        for (var hub : state.commercialHubs()) {
            // A refill phase may evaluate several supplier facilities against the same local order book.
            // Keep one mutable quote snapshot per hub instead of copying the full book for each contract.
            var quoteOrders = new HashMap<>(hub.activeOrders());
            var hubFacilities = facilitiesByHub.getOrDefault(hub.id(), List.of());
            var leadTimes = SupplyLeadTimes.local(state, hub, hubFacilities, accountsByFacility);
            var inputMaterials = new HashSet<String>();
            for (var f : hubFacilities) {
                var recipe = IndustryRecipeCatalog.forFacility(state, f);
                if (recipe != null && IndustryRecipeCatalog.isUnlocked(state, f))
                    inputMaterials.addAll(recipe.inputsKg().keySet());
            }
            var offers = candidates(state, hub, forecast, inputMaterials, hubFacilities, quoteIndexes)
                    .stream().sorted(Comparator.comparingDouble((SupplyOffer o) -> coverageDays(hub, o))
                            .thenComparingDouble(SupplyOffer::retailPricePerKg).thenComparing(SupplyOffer::supplierId)).toList();
            int accepted = 0;
            for (var offer : offers) {
                var target = hub.stockTargets().get(offer.materialId()); var order = hub.activeOrders().get(offer.materialId());
                double lead = Math.max(offer.deliveryDays(), leadTimes.getOrDefault(offer.materialId(), 0.0));
                boolean forward = lead > 1 || inputMaterials.contains(offer.materialId());
                if (order == null || target == null && (!forward || order.demandKg() <= 0) || accepted >= 2
                        || !forward && offer.retailPricePerKg() > order.pricePerKg() + 1e-6) continue;
                double refillDays = MarketStockpilePolicy.refillHorizonDays();
                double threshold = target == null
                        ? MarketStockpilePolicy.targetStockKg(order, refillDays + lead) : target.reorderThresholdKg();
                double targetStock = target == null
                        ? MarketStockpilePolicy.targetStockKg(order, refillDays + lead) : target.targetStockKg();
                if (order.supplyKg() >= threshold) continue;
                var key = new HubMaterial(hub.id(), offer.materialId());
                double committed = committedByHubMaterial.getOrDefault(key, 0.0);
                double days = Math.min(360, Math.max(1, Math.ceil(lead)));
                double quantity = Math.min(targetStock - order.supplyKg() - committed, offer.quantityKg() * days);
                double wholesalePrice = Math.max(offer.retailPricePerKg(), order.pricePerKg())
                        * IndustryMarketProcessor.WHOLESALE_SHARE;
                double cash = cashByHub.getOrDefault(hub.id(), 0.0);
                quantity = Math.min(quantity, Math.max(0, Math.nextDown(cash)) / wholesalePrice);
                var next = accept(state, "procurement-" + state.turn() + "-" + hub.id() + "-" + offer.supplierId() + "-" + offer.materialId(),
                        offer.supplierId(), hub.id(), offer.materialId(), quantity, wholesalePrice,
                        state.turn() + Math.min(360, (long) days + 7), forecast, quoteIndexes, quoteOrders);
                if (next != state) {
                    state = next;
                    accepted++;
                    committedByHubMaterial.merge(key, quantity, Double::sum);
                    cashByHub.put(hub.id(), cash - quantity * wholesalePrice);
                }
            }
        }
        return state;
    }

    private static GameState expireInvalidContracts(GameState state, Set<ContractRoute> validRoutes, long turn) {
        var accounts = new LinkedHashMap<String, MarketAccount>();
        state.marketAccounts().forEach(account -> accounts.put(account.hubId(), account));
        var contracts = new ArrayList<SupplyContract>(state.businessLedger().contracts().size());
        var financialLedger = state.financialDebtLedger();
        boolean changed = false;
        for (SupplyContract contract : state.businessLedger().contracts()) {
            boolean open = SupplyContract.OPEN.equals(contract.status());
            if (!open) {
                contracts.add(contract);
                continue;
            }
            boolean validRoute = validRoutes.contains(new ContractRoute(contract.facilityId(),
                    contract.supplierOwnerId(), contract.hubId()));
            if (validRoute && contract.openAt(turn)) {
                contracts.add(contract);
                continue;
            }
            MarketAccount account = accounts.getOrDefault(contract.hubId(),
                    new MarketAccount(contract.hubId(), 0));
            MarketAccount refunded = account.receive(contract.escrowCredits());
            accounts.put(contract.hubId(), refunded);
            financialLedger = financialLedger.recordSupplyContractRefund(contract.hubId(), contract.id(),
                    contract.escrowCredits(),
                    Math.max(0.0, refunded.unsettledSalesCredits() - account.unsettledSalesCredits()),
                    Math.max(0.0, account.demandBackedCreditDebtCredits()
                            - refunded.demandBackedCreditDebtCredits()), turn);
            contracts.add(contract.closed(SupplyContract.EXPIRED));
            changed = true;
        }
        return changed ? state.toBuilder().financialDebtLedger(financialLedger)
                .marketAccounts(List.copyOf(accounts.values()))
                .businessLedger(state.businessLedger().withContracts(contracts)).build() : state;
    }

    private static Set<ContractRoute> validContractRoutes(GameState state) {
        Map<String, List<CommercialHub>> hubsById = new HashMap<>();
        state.commercialHubs().forEach(hub -> hubsById.computeIfAbsent(hub.id(), ignored -> new ArrayList<>()).add(hub));
        Set<ContractRoute> routes = new HashSet<>();
        for (var facility : state.industrialFacilities()) {
            String hubId = state.facilityMarketHubIds().get(facility.id());
            boolean hasLocalHub = hubsById.getOrDefault(hubId, List.of()).stream()
                    .anyMatch(hub -> hub.entityId().equals(facility.planetId()));
            if (hasLocalHub) routes.add(new ContractRoute(facility.id(), facility.ownerEntityId(), hubId));
        }
        return routes;
    }

    private static Map<HubMaterial, Double> committedByHubMaterial(GameState state, long turn) {
        Map<HubMaterial, Double> indexed = new HashMap<>();
        for (var contract : state.businessLedger().contracts()) {
            if (contract.openAt(turn)) indexed.merge(new HubMaterial(contract.hubId(), contract.materialId()),
                    contract.remainingKg(), Double::sum);
        }
        return indexed;
    }

    private static Map<String, Double> cashByHub(GameState state) {
        Map<String, Double> indexed = new HashMap<>();
        state.marketAccounts().forEach(account -> indexed.putIfAbsent(account.hubId(),
                account.unsettledSalesCredits()));
        return indexed;
    }

    private static double coverageDays(CommercialHub hub, SupplyOffer offer) {
        var order = hub.activeOrders().get(offer.materialId());
        return order == null || order.demandKg() <= 0 ? Double.POSITIVE_INFINITY : order.supplyKg() / order.demandKg();
    }
    private static List<SupplyOffer> candidates(GameState state, CommercialHub hub,
            GridSupplyPricing.Forecast forecast, Set<String> inputs,
            List<IndustrialFacility> hubFacilities,
            FacilitySupplyPricing.QuoteIndexes quoteIndexes) {
        double price = forecast.tariffs().getOrDefault(hub.entityId(), .02);
        var result = new LinkedHashMap<String, SupplyOffer>();
        for (var offer : FacilitySupplyPricing.offers(state, hub, price, forecast.productionEnergyKwh(),
                hubFacilities, null, quoteIndexes))
            result.put(offer.supplierId() + ":" + offer.materialId(), offer);
        for (var facility : hubFacilities) {
            var recipe = IndustryRecipeCatalog.forFacility(state, facility);
            if (recipe == null || recipe.infrastructure() == null) continue;
            for (String material : recipe.infrastructure().byproductMaterialIds()) {
                var order = hub.activeOrders().get(material);
                if (!inputs.contains(material) || order == null || order.demandKg() <= 0
                        || order.supplyKg() >= MarketStockpilePolicy.targetStockKg(order)) continue;
                for (var offer : FacilitySupplyPricing.offers(state, hub, price,
                        forecast.productionEnergyKwh(), List.of(facility), material, quoteIndexes))
                    if (offer.materialId().equals(material)) result.putIfAbsent(offer.supplierId() + ":" + material, offer);
            }
        }
        return List.copyOf(result.values());
    }
}
