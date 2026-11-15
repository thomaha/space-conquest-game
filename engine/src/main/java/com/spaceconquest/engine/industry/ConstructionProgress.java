package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.market.MarketPurchaseQueue;

import java.util.HashMap;
import java.util.Map;

/** Advances construction in proportion to the portion of its material bill actually delivered. */
public final class ConstructionProgress {
    private ConstructionProgress() {}

    public record Step(GameState state, double workHours, Map<String, Double> consumedKg,
                       Map<String, Double> consumedSourcesKg, boolean complete) {
        public Step(GameState state, double workHours, Map<String, Double> consumedKg, boolean complete) {
            this(state, workHours, consumedKg, consumedKg, complete);
        }

        public Step {
            consumedKg = consumedKg == null ? Map.of() : Map.copyOf(consumedKg);
            consumedSourcesKg = consumedSourcesKg == null ? Map.of() : Map.copyOf(consumedSourcesKg);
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
