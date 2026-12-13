package com.spaceconquest.engine;

import java.util.Map;

/** Data-defined bulk atmosphere used to determine which gases a body can supply. */
public record AtmosphericProfile(String id, double surfacePressureKpa, Map<String, Double> moleFractions) {
    public AtmosphericProfile {
        if (id == null || id.isBlank() || !Double.isFinite(surfacePressureKpa) || surfacePressureKpa < 0
                || moleFractions == null || moleFractions.entrySet().stream().anyMatch(entry ->
                entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null
                        || !Double.isFinite(entry.getValue()) || entry.getValue() < 0 || entry.getValue() > 1)
                || moleFractions.values().stream().mapToDouble(Double::doubleValue).sum() > 1.000001)
            throw new IllegalArgumentException("Invalid atmospheric profile");
        moleFractions = Map.copyOf(moleFractions);
    }

    public double partialPressureAtm(String gasMaterialId) {
        return surfacePressureKpa * moleFractions.getOrDefault(gasMaterialId, 0.0) / 101.325;
    }
}
