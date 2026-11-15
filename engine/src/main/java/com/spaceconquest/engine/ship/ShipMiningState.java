package com.spaceconquest.engine.ship;

import java.util.*;

/** Immutable saved mining orders and cumulative economic results indexed by ship identity. */
public record ShipMiningState(Map<String, ShipMiningOrder> orders,
                              Map<String, MiningEconomicsTotals> economics) {
    public ShipMiningState(Map<String, ShipMiningOrder> orders) { this(orders, Map.of()); }
    public ShipMiningState {
        orders = orders == null ? Map.of() : Map.copyOf(orders);
        economics = economics == null ? Map.of() : Map.copyOf(economics);
    }
    public static ShipMiningState empty() { return new ShipMiningState(Map.of(), Map.of()); }
    public ShipMiningState with(String shipId, ShipMiningOrder order) {
        var next = new HashMap<>(orders); if (order == null) next.remove(shipId); else next.put(shipId, order);
        return new ShipMiningState(next, economics);
    }
    public ShipMiningState withSale(String ownerId, String shipId, String beltId, String materialId,
                                    long turn, double quantityKg, double saleCredits,
                                    double estimatedFuelCostCredits, boolean hasCostQuote) {
        var next = new HashMap<>(economics);
        String key = MiningEconomicsTotals.key(ownerId, shipId, beltId);
        next.put(key, next.getOrDefault(key, MiningEconomicsTotals.empty(ownerId, shipId, beltId)).withSale(
                materialId, turn, quantityKg, saleCredits, estimatedFuelCostCredits, hasCostQuote));
        return new ShipMiningState(orders, next);
    }
}
