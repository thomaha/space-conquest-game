package com.spaceconquest.engine.ship;

import java.util.HashMap;
import java.util.Map;

/** Cumulative realized direct-to-hub sales grouped by owner, ship, belt and resource. */
public record MiningEconomicsTotals(String ownerId, String shipId, String beltId,
                                    Map<String, MiningResourceEconomics> byMaterial) {
    public MiningEconomicsTotals {
        if (ownerId == null || ownerId.isBlank() || shipId == null || shipId.isBlank()
                || beltId == null || beltId.isBlank()) throw new IllegalArgumentException("Invalid mining economics owner");
        byMaterial = byMaterial == null ? Map.of() : Map.copyOf(byMaterial);
    }

    public static MiningEconomicsTotals empty(String ownerId, String shipId, String beltId) {
        return new MiningEconomicsTotals(ownerId, shipId, beltId, Map.of());
    }

    public static String key(String ownerId, String shipId, String beltId) {
        return ownerId + "\n" + shipId + "\n" + beltId;
    }

    public MiningEconomicsTotals withSale(String materialId, long turn, double quantityKg, double saleCredits,
                                         double estimatedFuelCostCredits, boolean hasCostQuote) {
        var next = new HashMap<>(byMaterial);
        next.put(materialId, next.getOrDefault(materialId, MiningResourceEconomics.empty()).withSale(
                turn, quantityKg, saleCredits, estimatedFuelCostCredits, hasCostQuote));
        return new MiningEconomicsTotals(ownerId, shipId, beltId, next);
    }
}
