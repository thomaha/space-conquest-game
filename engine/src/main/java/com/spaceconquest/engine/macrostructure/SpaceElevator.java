package com.spaceconquest.engine.macrostructure;

import java.util.Map;

/**
 * Planetary surface-to-geostationary orbit macro-structure tether.
 * Drastically cuts planetary launch costs to near-zero for material transit.
 *
 * @param id                               unique space elevator identifier
 * @param planetId                         host planet identifier
 * @param ownerEntityId                    empire or corporation owner identifier
 * @param transitThroughputCapacityKgPerTurn maximum payload capacity per turn in kg
 * @param surfaceToOrbitCostDiscount       discount fraction applied to surface-to-orbit transit (e.g. 0.95 = 95% off)
 * @param structuralIntegrityPercent       current structural health (0.0 to 100.0)
 * @param isOperational                    true if tether is functional
 * @param constructionMaterialSourcesKg    actual materials incorporated during construction
 */
public record SpaceElevator(
        String id,
        String planetId,
        String ownerEntityId,
        double transitThroughputCapacityKgPerTurn,
        double surfaceToOrbitCostDiscount,
        double structuralIntegrityPercent,
        boolean isOperational,
        Map<String, Double> constructionMaterialSourcesKg
) {
    public SpaceElevator(String id, String planetId, String ownerEntityId,
                         double transitThroughputCapacityKgPerTurn, double surfaceToOrbitCostDiscount,
                         double structuralIntegrityPercent, boolean isOperational) {
        this(id, planetId, ownerEntityId, transitThroughputCapacityKgPerTurn, surfaceToOrbitCostDiscount,
                structuralIntegrityPercent, isOperational, Map.of());
    }

    public SpaceElevator {
        constructionMaterialSourcesKg = constructionMaterialSourcesKg == null
                ? Map.of() : Map.copyOf(constructionMaterialSourcesKg);
        if (!Double.isFinite(surfaceToOrbitCostDiscount) || surfaceToOrbitCostDiscount < 0 || surfaceToOrbitCostDiscount > 1)
            throw new IllegalArgumentException("Invalid elevator lift discount");
        if (constructionMaterialSourcesKg.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getKey().isBlank() || entry.getValue() == null || !Double.isFinite(entry.getValue())
                || entry.getValue() < 0)) throw new IllegalArgumentException("Invalid elevator construction materials");
    }
}
