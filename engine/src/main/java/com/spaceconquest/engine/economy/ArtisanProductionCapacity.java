package com.spaceconquest.engine.economy;

import java.util.Map;

/** Limits artisan participation to staffed opportunities with realized local output. */
public final class ArtisanProductionCapacity {
    private static final double OUTPUT_EPSILON_KG = 1e-9;

    private ArtisanProductionCapacity() {}

    public static long viableWorkers(long availableJobs, long producingWorkers,
                                     Map<String, Double> producedKg) {
        if (availableJobs <= 0 || producingWorkers <= 0 || !hasOutput(producedKg)) return 0;
        return Math.min(availableJobs, producingWorkers);
    }

    private static boolean hasOutput(Map<String, Double> producedKg) {
        return producedKg != null && producedKg.values().stream()
                .filter(value -> value != null && Double.isFinite(value))
                .anyMatch(value -> value > OUTPUT_EPSILON_KG);
    }
}
