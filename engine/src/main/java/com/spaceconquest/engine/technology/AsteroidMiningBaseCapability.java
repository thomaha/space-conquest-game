package com.spaceconquest.engine.technology;

import java.util.Map;

/** Research-defined construction and assayed storage capability for belt logistics bases. */
public record AsteroidMiningBaseCapability(Map<String, Double> constructionMaterialsKg,
                                           double constructionWork,
                                           double storageCapacityKg) {
    public AsteroidMiningBaseCapability {
        constructionMaterialsKg = constructionMaterialsKg == null ? Map.of() : Map.copyOf(constructionMaterialsKg);
        if (constructionMaterialsKg.isEmpty() || constructionMaterialsKg.values().stream()
                .anyMatch(value -> value == null || !Double.isFinite(value) || value <= 0)
                || !Double.isFinite(constructionWork) || constructionWork <= 0
                || !Double.isFinite(storageCapacityKg) || storageCapacityKg <= 0)
            throw new IllegalArgumentException("Invalid asteroid mining base capability");
    }
}
