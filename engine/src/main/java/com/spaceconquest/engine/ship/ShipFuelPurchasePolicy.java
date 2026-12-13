package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.*;
import java.util.*;

/** Shared stock and price gate for automatic full-tank propellant purchases. */
public final class ShipFuelPurchasePolicy {
    private ShipFuelPurchasePolicy() {}

    public static Map<String, Double> fullPropellantRequirements(GameState state, ShipInstance ship) {
        var design = FleetSupplySimulation.design(state, ship);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (design == null || drive == null) return Map.of();
        double refillKg = Math.max(0, design.fuelCapacityKg() - ship.currentFuelKg());
        var requirements = new HashMap<>(drive.propellantMaterials(refillKg));
        var reactor = PropulsionCatalog.preferredReactorFuel(state, drive, ship, design);
        if (reactor != null && refillKg > 0)
            requirements.merge(reactor.materialId(), refillKg * reactor.kgPerPropellantKg(), Double::sum);
        requirements.values().removeIf(value -> value <= 1e-6);
        return Map.copyOf(requirements);
    }

    public static boolean normalPrice(GameState state, CommercialHub current,
                                      Map<String, Double> requirements) {
        return normalPrice(state, current, requirements, null);
    }

    private static boolean normalPrice(GameState state, CommercialHub current,
                                       Map<String, Double> requirements, String ownerId) {
        if (state == null || current == null || requirements == null || requirements.isEmpty()
                || !operational(state, current) || !stocked(current, requirements)) return false;
        double currentPrice = price(state, current, requirements, ownerId);
        double cheapest = state.commercialHubs().stream().filter(hub -> operational(state, hub)
                        && stocked(hub, requirements))
                .mapToDouble(hub -> price(state, hub, requirements, ownerId)).min().orElse(Double.POSITIVE_INFINITY);
        return Double.isFinite(currentPrice) && Double.isFinite(cheapest)
                && currentPrice <= cheapest * 1.10 + 1e-9;
    }

    public static boolean normalPriceForFullTank(GameState state, ShipInstance ship,
                                                  CommercialHub current) {
        return normalPrice(state, current, fullPropellantRequirements(state, ship), ship.ownerEntityId());
    }

    private static boolean operational(GameState state, CommercialHub hub) {
        return FleetPositioning.hubSite(state, hub) != null
                && state.orbitalStations().stream().noneMatch(station ->
                station.id().equals(hub.entityId()) && !station.isOperational());
    }

    private static boolean stocked(CommercialHub hub, Map<String, Double> required) {
        return required.entrySet().stream().allMatch(entry -> {
            var order = hub.activeOrders().get(entry.getKey());
            var target = hub.stockTargets().get(entry.getKey());
            double buffer = target == null ? 0 : target.reorderThresholdKg();
            return order != null && order.supplyKg() >= entry.getValue() + buffer;
        });
    }

    private static double price(GameState state, CommercialHub hub, Map<String, Double> required, String ownerId) {
        double total = 0;
        for (var entry : required.entrySet()) {
            var order = hub.activeOrders().get(entry.getKey());
            if (order == null || !Double.isFinite(order.pricePerKg()) || order.pricePerKg() < 0)
                return Double.POSITIVE_INFINITY;
            total += entry.getValue() * com.spaceconquest.engine.market.MarketTariffPolicy
                    .quote(state, hub, ownerId, order.pricePerKg()).totalPricePerKg();
        }
        return total;
    }
}
