package com.spaceconquest.engine.market;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Recoverable valuable content follows application-declared recovery paths, never ore-name branches. */
public final class OrePricing {
    private OrePricing() {}
    private record BidPriceKey(String material, OreAssay assay) {}
    private record AssayValueKey(String material, OreAssay assay) {}
    private static final class OrderIdentityKey {
        private final MarketOrder order;
        private final int hashCode;

        private OrderIdentityKey(MarketOrder order) {
            this.order = order;
            hashCode = System.identityHashCode(order);
        }

        @Override public int hashCode() { return hashCode; }
        @Override public boolean equals(Object other) {
            return other instanceof OrderIdentityKey key && order == key.order;
        }
    }
    private static final class OrderBookPrices {
        private final ConcurrentHashMap<BidPriceKey, Double> bids = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<AssayValueKey, Double> values = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<OrderIdentityKey, Double> stockFactors = new ConcurrentHashMap<>();
    }
    private static final ReferenceQueue<Map<String, MarketOrder>> EXPIRED_BID_BOOKS = new ReferenceQueue<>();
    private static final Map<OrderBookReference, OrderBookPrices> BID_PRICES = new HashMap<>();

    private static final class OrderBookReference extends WeakReference<Map<String, MarketOrder>> {
        private final int identityHash;

        private OrderBookReference(Map<String, MarketOrder> orders, ReferenceQueue<Map<String, MarketOrder>> queue) {
            super(orders, queue);
            identityHash = System.identityHashCode(orders);
        }

        @Override public int hashCode() { return identityHash; }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof OrderBookReference reference)) return false;
            Map<String, MarketOrder> orders = get();
            return orders != null && orders == reference.get();
        }
    }

    private static final class Routes {
        private static final Map<String, List<AssayProcess>> BY_FEED = build();
        private static final Map<String, List<RefineryProcess>> REFINERS_BY_FEED = buildRefiners();
        private static Map<String, List<AssayProcess>> build() {
            var result = new HashMap<String, List<AssayProcess>>();
            for (var recipe : IndustryRecipeCatalog.all()) if (recipe.assayProcess() != null)
                result.computeIfAbsent(recipe.assayProcess().feedstock(), ignored -> new ArrayList<>()).add(recipe.assayProcess());
            return Map.copyOf(result);
        }
        private static Map<String, List<RefineryProcess>> buildRefiners() {
            var result = new HashMap<String, List<RefineryProcess>>();
            for (var recipe : IndustryRecipeCatalog.all()) {
                var process = recipe.refineryProcess();
                if (process == null) continue;
                for (String feedstock : process.feedstocks())
                    result.computeIfAbsent(feedstock, ignored -> new ArrayList<>()).add(process);
            }
            result.replaceAll((feedstock, processes) -> processes.stream().distinct().toList());
            return Map.copyOf(result);
        }
    }
    public static MarketOrder withIncoming(MarketOrder order, OreInventory incoming, CommercialHub hub) {
        double added = incoming.massKg(order.resourceId());
        var before = new MarketOrder(order.resourceId(), Math.max(0, order.supplyKg() - added), order.demandKg(),
                order.pricePerKg(), order.shortcomingScore(), order.oreInventory());
        var after = order.withInventory(order.oreInventory().plus(incoming));
        double priorGrade = stockFactor(before, hub);
        double price = priorGrade <= 1e-12 ? MarketProcessor.basePricePerKg(order.resourceId()) * stockFactor(after, hub)
                : order.pricePerKg() * stockFactor(after, hub) / priorGrade;
        return new MarketOrder(order.resourceId(), order.supplyKg(), order.demandKg(), price, order.shortcomingScore(), after.oreInventory());
    }
    public static double gradeFactor(String material, OreAssay assay, CommercialHub hub) {
        OreAssay standard = OreAssay.standard(material);
        if (assay == standard || assay.sameComposition(standard)) return 1;
        double reference = value(material, standard, hub);
        return reference <= 1e-12 ? 1 : Math.max(0, value(material, assay, hub) / reference);
    }
    public static double stockFactor(MarketOrder order, CommercialHub hub) {
        if (order.oreInventory().lots().isEmpty()) return 1;
        if (hub == null) return gradeFactor(order.resourceId(),
                order.oreInventory().assay(order.resourceId(), order.supplyKg()), null);
        return bidPrices(hub.activeOrders()).stockFactors.computeIfAbsent(new OrderIdentityKey(order), ignored -> gradeFactor(
                order.resourceId(), order.oreInventory().assay(order.resourceId(), order.supplyKg()), hub));
    }
    public static double incomingBid(CommercialHub destination, MarketOrder source) {
        return bidPrice(destination, source.resourceId(), source.oreInventory().assay(source.resourceId(), source.supplyKg()));
    }
    /** Existing posted price is for the hub's blend. Incoming lots are priced for their own content. */
    public static double bidPrice(CommercialHub hub, String material, OreAssay incoming) {
        return bidPrices(hub.activeOrders()).bids.computeIfAbsent(new BidPriceKey(material, incoming),
                ignored -> calculateBidPrice(hub, material, incoming));
    }

    private static double calculateBidPrice(CommercialHub hub, String material, OreAssay incoming) {
        var order = hub.activeOrders().get(material);
        double posted = order == null ? MarketProcessor.basePricePerKg(material) : order.pricePerKg();
        double current = order == null ? 1 : stockFactor(order, hub);
        OreAssay standard = OreAssay.standard(material);
        double desired = incoming == standard || incoming.sameComposition(standard)
                ? 1 : gradeFactor(material, incoming, hub);
        if (current <= 1e-12) return MarketProcessor.basePricePerKg(material) * desired;
        return Math.max(0, posted * desired / current);
    }

    private static OrderBookPrices bidPrices(Map<String, MarketOrder> orders) {
        synchronized (BID_PRICES) {
            OrderBookReference expired;
            while ((expired = (OrderBookReference) EXPIRED_BID_BOOKS.poll()) != null) BID_PRICES.remove(expired);
            var lookup = new OrderBookReference(orders, null);
            OrderBookPrices cached = BID_PRICES.get(lookup);
            if (cached != null) return cached;
            var created = new OrderBookPrices();
            BID_PRICES.put(new OrderBookReference(orders, EXPIRED_BID_BOOKS), created);
            return created;
        }
    }
    public static double value(String material, OreAssay assay, CommercialHub hub) {
        if (hub == null) return calculateValue(material, assay, null);
        return bidPrices(hub.activeOrders()).values.computeIfAbsent(new AssayValueKey(material, assay),
                ignored -> calculateValue(material, assay, hub));
    }

    private static double calculateValue(String material, OreAssay assay, CommercialHub hub) {
        double value = 0;
        for (var element : assay.massPercent().entrySet())
            value += element.getValue() / 100 * recoverableValue(material, element.getKey(), hub, new HashSet<>());
        for (var process : Routes.REFINERS_BY_FEED.getOrDefault(material, List.of())) {
            var remaining = new TreeMap<>(assay.elementsKg(1));
            process.profiles().getFirst().reagentsKg().forEach((reagent, kg) ->
                    OreAssay.standard(reagent).elementsKg(kg / process.feedstockKgPerBatch())
                            .forEach((element, amount) -> remaining.merge(element, amount, Double::sum)));
            double recoveredValue = 0;
            for (String product : process.products()) {
                var fractions = OreAssay.standard(product).elementsKg(1);
                double possible = fractions.entrySet().stream().mapToDouble(e -> remaining.getOrDefault(e.getKey(), 0.0) / e.getValue()).min().orElse(0);
                double kg = possible * process.profiles().getFirst().recoveryFractions().getOrDefault(product, 0.0);
                var order = hub == null ? null : hub.activeOrders().get(product);
                recoveredValue += kg * (order == null ? MarketProcessor.basePricePerKg(product) : Math.max(0, order.pricePerKg()));
                fractions.forEach((element, fraction) -> remaining.put(element, Math.max(0, remaining.getOrDefault(element, 0.0) - fraction * kg)));
            }
            value = Math.max(value, recoveredValue);
        }
        return value;
    }
    private static double recoverableValue(String material, String element, CommercialHub hub, Set<String> visited) {
        if (!visited.add(material)) return 0;
        double best = 0;
        for (var process : Routes.BY_FEED.getOrDefault(material, List.of())) {
            double route = 0;
            for (var output : process.outputFractions().entrySet()) {
                if (output.getKey().equals(process.residue())) continue;
                double fraction = output.getValue().getOrDefault(element, 0.0);
                if (fraction <= 0) continue;
                var composition = OreAssay.standard(output.getKey()).massPercent();
                if (composition.size() == 1 && composition.getOrDefault(element, 0.0) == 100) {
                    var price = hub == null ? null : hub.activeOrders().get(output.getKey());
                    route += fraction * (price == null ? MarketProcessor.basePricePerKg(output.getKey()) : Math.max(0, price.pricePerKg()));
                } else route += fraction * recoverableValue(output.getKey(), element, hub, new HashSet<>(visited));
            }
            best = Math.max(best, route);
        }
        for (var process : Routes.REFINERS_BY_FEED.getOrDefault(material, List.of())) {
            double route = 0;
            for (var product : process.products()) {
                var composition = OreAssay.standard(product).massPercent();
                if (!composition.containsKey(element)) continue;
                double recovery = process.profiles().getFirst().recoveryFractions().getOrDefault(product, 0.0);
                if (composition.size() == 1 && composition.get(element) == 100) {
                    var price = hub == null ? null : hub.activeOrders().get(product);
                    route += recovery * (price == null ? MarketProcessor.basePricePerKg(product) : Math.max(0, price.pricePerKg()));
                } else route += recovery * recoverableValue(product, element, hub, new HashSet<>(visited));
            }
            best = Math.max(best, route);
        }
        return best;
    }
}
