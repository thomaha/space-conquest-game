package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.market.MarketPurchaseQueue;

import java.util.HashMap;
import java.util.Map;
import java.util.Comparator;

/** Advances construction in proportion to the portion of its material bill actually delivered. */
public final class ConstructionProgress {
    private ConstructionProgress() {}

    public record Step(GameState state, double workHours, Map<String, Double> consumedKg,
                       Map<String, Double> consumedSourcesKg, boolean complete,
                       Map<String, Double> remainingStagedKg) {
        public Step(GameState state, double workHours, Map<String, Double> consumedKg, boolean complete) {
            this(state, workHours, consumedKg, consumedKg, complete, Map.of());
        }

        public Step(GameState state, double workHours, Map<String, Double> consumedKg,
                    Map<String, Double> consumedSourcesKg, boolean complete) {
            this(state, workHours, consumedKg, consumedSourcesKg, complete, Map.of());
        }

        public Step {
            consumedKg = consumedKg == null ? Map.of() : Map.copyOf(consumedKg);
            consumedSourcesKg = consumedSourcesKg == null ? Map.of() : Map.copyOf(consumedSourcesKg);
            remainingStagedKg = remainingStagedKg == null ? Map.of() : Map.copyOf(remainingStagedKg);
        }
    }

    public static Step advance(GameState state, String bodyId, String ownerId,
                               Map<String, Double> requiredKg, Map<String, Double> priorConsumedKg,
                               double priorHours, double requiredHours, double dailyHours) {
        return advance(state, bodyId, ownerId, requiredKg, priorConsumedKg, priorHours,
                requiredHours, dailyHours, null);
    }

    public static Step advance(GameState state, String bodyId, String ownerId,
                               Map<String, Double> requiredKg, Map<String, Double> priorConsumedKg,
                               double priorHours, double requiredHours, double dailyHours,
                               MarketPurchaseQueue sharedPurchases) {
        return advanceWith(state, requiredKg, priorConsumedKg, priorHours, requiredHours,
                Map.of(), dailyHours, (current, request, maximum) -> ConstructionMaterials.buyUpTo(
                        current, bodyId, ownerId, request, maximum, sharedPurchases));
    }

    public static Step advance(GameState state, String bodyId, String ownerId,
                               Map<String, Double> requiredKg, Map<String, Double> priorConsumedKg,
                               Map<String, Double> priorSourcesKg, double priorHours,
                               double requiredHours, double dailyHours) {
        return advance(state, bodyId, ownerId, requiredKg, priorConsumedKg, priorSourcesKg,
                priorHours, requiredHours, dailyHours, null);
    }

    public static Step advance(GameState state, String bodyId, String ownerId,
                               Map<String, Double> requiredKg, Map<String, Double> priorConsumedKg,
                               Map<String, Double> priorSourcesKg, double priorHours,
                               double requiredHours, double dailyHours,
                               MarketPurchaseQueue sharedPurchases) {
        return advanceWith(state, requiredKg, priorConsumedKg, priorHours, requiredHours,
                priorSourcesKg, dailyHours, (current, request, maximum) -> ConstructionMaterials.buyUpTo(
                        current, bodyId, ownerId, request, maximum, sharedPurchases));
    }

    public static Step advanceOrbital(GameState state, String systemId, String siteId,
                                      String ownerId, Map<String, Double> requiredKg,
                                      Map<String, Double> priorConsumedKg, double priorHours,
                                      double requiredHours, double dailyHours) {
        return advanceOrbital(state, systemId, siteId, ownerId, requiredKg, priorConsumedKg,
                priorHours, requiredHours, dailyHours, null);
    }

    public static Step advanceOrbital(GameState state, String systemId, String siteId,
                                      String ownerId, Map<String, Double> requiredKg,
                                      Map<String, Double> priorConsumedKg, double priorHours,
                                      double requiredHours, double dailyHours,
                                      MarketPurchaseQueue sharedPurchases) {
        return advanceWith(state, requiredKg, priorConsumedKg, priorHours, requiredHours,
                Map.of(), dailyHours, (current, request, maximum) -> ConstructionMaterials.buyOrbitalUpTo(
                        current, systemId, siteId, ownerId, request, maximum, sharedPurchases));
    }

    public static Step advanceOrbital(GameState state, String systemId, String siteId,
                                      String ownerId, Map<String, Double> requiredKg,
                                      Map<String, Double> priorConsumedKg, Map<String, Double> priorSourcesKg,
                                      double priorHours, double requiredHours, double dailyHours) {
        return advanceOrbital(state, systemId, siteId, ownerId, requiredKg, priorConsumedKg,
                priorSourcesKg, priorHours, requiredHours, dailyHours, null);
    }

    public static Step advanceOrbital(GameState state, String systemId, String siteId,
                                      String ownerId, Map<String, Double> requiredKg,
                                      Map<String, Double> priorConsumedKg, Map<String, Double> priorSourcesKg,
                                      double priorHours, double requiredHours, double dailyHours,
                                      MarketPurchaseQueue sharedPurchases) {
        return advanceWith(state, requiredKg, priorConsumedKg, priorHours, requiredHours,
                priorSourcesKg, dailyHours, (current, request, maximum) -> ConstructionMaterials.buyOrbitalUpTo(
                        current, systemId, siteId, ownerId, request, maximum, sharedPurchases));
    }

    /** Uses material cargo staged at the site before purchasing the remaining inputs. */
    public static Step advanceOrbitalWithStaged(GameState state, String systemId, String siteId,
            String ownerId, Map<String, Double> requiredKg, Map<String, Double> priorConsumedKg,
            Map<String, Double> priorSourcesKg, Map<String, Double> stagedKg, double priorHours,
            double requiredHours, double dailyHours, MarketPurchaseQueue sharedPurchases) {
        var stock = stagedKg == null ? Map.<String, Double>of() : stagedKg;
        var remainingStock = new HashMap<>(stock);
        Step step = advanceWith(state, requiredKg, priorConsumedKg, priorHours, requiredHours,
                priorSourcesKg, dailyHours, (current, request, maximum) -> {
                    var delivered = takeStaged(request, remainingStock, maximum);
                    double marketLimit = Math.max(0.0, maximum - delivered.totalKg());
                    var marketRequest = remaining(request, delivered.acquiredKg());
                    var purchased = ConstructionMaterials.buyOrbitalUpTo(current, systemId, siteId,
                            ownerId, marketRequest, marketLimit, sharedPurchases);
                    var acquired = new HashMap<>(delivered.acquiredKg());
                    purchased.acquiredKg().forEach((id, kg) -> acquired.merge(id, kg, Double::sum));
                    var sources = new HashMap<>(delivered.acquiredSourcesKg());
                    purchased.acquiredSourcesKg().forEach((id, kg) -> sources.merge(id, kg, Double::sum));
                    return new ConstructionMaterials.Purchase(purchased.state(), acquired, sources);
                });
        return new Step(step.state(), step.workHours(), step.consumedKg(), step.consumedSourcesKg(),
                step.complete(), remainingStock);
    }

    private static ConstructionMaterials.Purchase takeStaged(Map<String, Double> requested,
            Map<String, Double> stock, double maximumKg) {
        var acquired = new HashMap<String, Double>();
        var sources = new HashMap<String, Double>();
        double remainingMass = Math.max(0.0, maximumKg);
        var catalog = MaterialGradePolicy.catalog();
        var needs = requested.entrySet().stream().sorted(Comparator
                .<Map.Entry<String, Double>>comparingInt(entry ->
                        MaterialGradePolicy.minimumGrade(entry.getKey(), catalog)).reversed()
                .thenComparing(Map.Entry::getKey)).toList();
        for (var need : needs) {
            double remainingNeed = need.getValue();
            for (String candidate : MaterialGradePolicy.qualifyingMaterialIds(need.getKey(), catalog)) {
                double used = Math.min(remainingMass,
                        Math.min(remainingNeed, stock.getOrDefault(candidate, 0.0)));
                if (used <= 1e-6) continue;
                stock.computeIfPresent(candidate, (id, amount) -> amount - used <= 1e-6 ? null : amount - used);
                acquired.merge(need.getKey(), used, Double::sum);
                sources.merge(candidate, used, Double::sum);
                remainingNeed -= used;
                remainingMass -= used;
                if (remainingNeed <= 1e-6 || remainingMass <= 1e-6) break;
            }
            if (remainingMass <= 1e-6) break;
        }
        return new ConstructionMaterials.Purchase(null, acquired, sources);
    }

    private interface Buyer {
        ConstructionMaterials.Purchase buy(GameState state, Map<String, Double> request, double maxKg);
    }

    private static Step advanceWith(GameState state, Map<String, Double> requiredKg,
                                    Map<String, Double> priorConsumedKg, double priorHours,
                                    double requiredHours, Map<String, Double> priorSourcesKg,
                                    double dailyHours, Buyer buyer) {
        double totalHours = Math.max(1.0, requiredHours);
        double targetHours = Math.min(totalHours, priorHours + Math.max(0.0, dailyHours));
        Map<String, Double> consumed = new HashMap<>(priorConsumedKg);
        Map<String, Double> sources = new HashMap<>(priorSourcesKg);
        double totalMass = requiredKg.values().stream().mapToDouble(Double::doubleValue).sum();
        GameState current = state;
        if (totalMass > 0.0) {
            double desiredMass = totalMass * targetHours / totalHours;
            double missingMass = Math.max(0.0, desiredMass - mass(consumed));
            ConstructionMaterials.Purchase purchase = buyer.buy(state,
                    remaining(requiredKg, consumed), missingMass);
            current = purchase.state();
            purchase.acquiredKg().forEach((material, kg) -> consumed.merge(material, kg, Double::sum));
            purchase.acquiredSourcesKg().forEach((material, kg) -> sources.merge(material, kg, Double::sum));
        }
        double supportedHours = totalMass <= 0.0 ? targetHours
                : Math.min(targetHours, mass(consumed) / totalMass * totalHours);
        double hours = Math.max(priorHours, supportedHours);
        boolean complete = hours + 0.000001 >= totalHours && requiredKg.entrySet().stream()
                .allMatch(entry -> consumed.getOrDefault(entry.getKey(), 0.0) + 0.000001
                        >= entry.getValue());
        return new Step(current, hours, consumed, sources, complete);
    }

    private static Map<String, Double> remaining(Map<String, Double> required,
                                                  Map<String, Double> consumed) {
        Map<String, Double> request = new HashMap<>();
        for (var entry : required.entrySet()) {
            double quantity = Math.max(0.0,
                    entry.getValue() - consumed.getOrDefault(entry.getKey(), 0.0));
            if (quantity > 0.0) request.put(entry.getKey(), quantity);
        }
        return request;
    }

    private static double mass(Map<String, Double> materials) {
        return materials.values().stream().mapToDouble(Double::doubleValue).sum();
    }
}
