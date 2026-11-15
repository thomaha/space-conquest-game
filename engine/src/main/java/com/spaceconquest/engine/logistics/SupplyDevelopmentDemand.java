package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.*;
import java.util.*;

/** Bounded purchase requests backed by the source market funding transferred at plan creation. */
public final class SupplyDevelopmentDemand {
    private SupplyDevelopmentDemand() {}
    public static boolean valid(GameState state, SupplyDevelopmentPlan plan) {
        var owner = state.empires().stream().filter(e -> e.id().equals(plan.empireId())).findFirst().orElse(null);
        if (owner == null || plan.closed()) return false;
        return java.util.stream.Stream.of(plan.sourceHubId(), plan.destinationHubId()).allMatch(id ->
                state.commercialHubs().stream().anyMatch(h -> h.id().equals(id) && owner.controlledSystemIds().contains(
                        com.spaceconquest.engine.ship.FleetPositioning.systemForHub(state, h))));
    }
    public static Map<String, Double> requests(GameState state, String hubId) {
        var result = new HashMap<String, Double>();
        for (var plan : state.supplyDevelopmentPlans()) if (plan.sourceHubId().equals(hubId) && valid(state, plan)
                && state.tradeRoutes().stream().noneMatch(r -> r.id().equals(plan.routeId()) && (r.onboardKg() > 0 || r.totalVolumeMovedKg() >= plan.quantityKg())))
            result.merge(plan.materialId(), plan.quantityKg(), Double::sum);
        return Map.copyOf(result);
    }

    public static Map<String, Map<String, Double>> requestsByHub(GameState state) {
        return requestsByHub(state, null);
    }

    /** Uses a caller's body-to-system index when market demand has already built the galaxy topology. */
    public static Map<String, Map<String, Double>> requestsByHub(GameState state,
                                                                  Map<String, String> systemsByBody) {
        Map<String, Empire> owners = new HashMap<>();
        state.empires().forEach(empire -> owners.putIfAbsent(empire.id(), empire));
        Map<String, List<TradeRoute>> routes = new HashMap<>();
        for (TradeRoute route : state.tradeRoutes())
            routes.computeIfAbsent(route.id(), ignored -> new ArrayList<>()).add(route);
        Map<String, Set<String>> controlledHubIds = controlledHubIds(state, owners, systemsByBody);
        Map<String, Map<String, Double>> requests = new HashMap<>();
        for (var plan : state.supplyDevelopmentPlans()) {
            if (plan.closed() || !validPlan(plan, owners, controlledHubIds, routes)) continue;
            requests.computeIfAbsent(plan.sourceHubId(), ignored -> new HashMap<>())
                    .merge(plan.materialId(), plan.quantityKg(), Double::sum);
        }
        requests.replaceAll((hubId, materials) -> Map.copyOf(materials));
        return Map.copyOf(requests);
    }

    private static Map<String, Set<String>> controlledHubIds(GameState state, Map<String, Empire> owners,
                                                              Map<String, String> systemsByBody) {
        Map<String, Set<String>> ownersBySystem = new HashMap<>();
        for (Empire owner : owners.values())
            for (String systemId : owner.controlledSystemIds())
                ownersBySystem.computeIfAbsent(systemId, ignored -> new HashSet<>()).add(owner.id());
        Map<String, Set<String>> controlled = new HashMap<>();
        for (CommercialHub hub : state.commercialHubs()) {
            String systemId = systemsByBody == null
                    ? com.spaceconquest.engine.ship.FleetPositioning.systemForHub(state, hub)
                    : systemsByBody.get(hub.entityId());
            if (systemId == null) continue;
            for (String ownerId : ownersBySystem.getOrDefault(systemId, Set.of()))
                controlled.computeIfAbsent(ownerId, ignored -> new HashSet<>()).add(hub.id());
        }
        return controlled;
    }

    private static boolean validPlan(SupplyDevelopmentPlan plan, Map<String, Empire> owners,
                                     Map<String, Set<String>> controlledHubIds,
                                     Map<String, List<TradeRoute>> routes) {
        if (owners.get(plan.empireId()) == null
                || !controlledHubIds.getOrDefault(plan.empireId(), Set.of()).contains(plan.sourceHubId())
                || !controlledHubIds.getOrDefault(plan.empireId(), Set.of()).contains(plan.destinationHubId()))
            return false;
        return routes.getOrDefault(plan.routeId(), List.of()).stream().noneMatch(route ->
                route.onboardKg() > 0 || route.totalVolumeMovedKg() >= plan.quantityKg());
    }
    public static GameState refresh(GameState state, GameState previous) {
        return state.withCommercialHubs(state.commercialHubs().stream().map(h -> {
            var orders = new HashMap<>(h.activeOrders());
            requests(state, h.id()).forEach((id, kg) -> {
                var old = orders.get(id);
                double local = Math.max(0, (old == null ? 0 : old.demandKg()) - requests(previous, h.id()).getOrDefault(id, 0.0));
                orders.put(id, new MarketOrder(id, old == null ? 0 : old.supplyKg(), local + kg,
                        old == null ? com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(id) : old.pricePerKg(), old == null ? 1 : old.shortcomingScore(), old == null ? null : old.withSupply(old == null ? 0 : old.supplyKg()).oreInventory()));
            });
            return new CommercialHub(h.id(), h.entityId(), h.transactionTariffRate(), h.storageCapacityKg(), h.currentStoredWeightKg(), h.logisticsRangeUnits(),
                    orders, h.stockTargets(), h.stockHistory(), h.reservedTradeFuel(), h.transactionProfitMarginRate());
        }).toList());
    }
}
