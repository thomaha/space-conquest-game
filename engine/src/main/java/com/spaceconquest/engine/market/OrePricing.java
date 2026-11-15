package com.spaceconquest.engine.market;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.util.*;

/** Recoverable valuable content follows application-declared recovery paths, never ore-name branches. */
public final class OrePricing {
    private OrePricing() {}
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
        double reference = value(material, OreAssay.standard(material), hub);
        return reference <= 1e-12 ? 1 : Math.max(0, value(material, assay, hub) / reference);
    }
    public static double stockFactor(MarketOrder order, CommercialHub hub) {
        if (order.oreInventory().lots().isEmpty()) return 1;
        return gradeFactor(order.resourceId(), order.oreInventory().assay(order.resourceId(), order.supplyKg()), hub);
    }
    public static double incomingBid(CommercialHub destination, MarketOrder source) {
        return bidPrice(destination, source.resourceId(), source.oreInventory().assay(source.resourceId(), source.supplyKg()));
    }
    /** Existing posted price is for the hub's blend. Incoming lots are priced for their own content. */
    public static double bidPrice(CommercialHub hub, String material, OreAssay incoming) {
        var order = hub.activeOrders().get(material);
        double posted = order == null ? MarketProcessor.basePricePerKg(material) : order.pricePerKg();
        double current = order == null ? 1 : stockFactor(order, hub);
        double desired = gradeFactor(material, incoming, hub);
        if (current <= 1e-12) return MarketProcessor.basePricePerKg(material) * desired;
        return Math.max(0, posted * desired / current);
    }
    public static double value(String material, OreAssay assay, CommercialHub hub) {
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
