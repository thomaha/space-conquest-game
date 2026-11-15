package com.spaceconquest.engine.technology;

import java.util.Map;

/** Marketable products and explicitly disposed residue per kilogram of source material. */
public record EquipmentRecoveryProfile(Map<String, Double> outputsKgPerInputKg, double residualKgPerInputKg) {
    public EquipmentRecoveryProfile(Map<String, Double> outputsKgPerInputKg) { this(outputsKgPerInputKg, 0); }
    public EquipmentRecoveryProfile {
        outputsKgPerInputKg = outputsKgPerInputKg == null ? Map.of() : Map.copyOf(outputsKgPerInputKg);
        double recovered = outputsKgPerInputKg.values().stream().mapToDouble(Double::doubleValue).sum();
        if (outputsKgPerInputKg.entrySet().stream()
                .anyMatch(e -> e.getKey() == null || e.getKey().isBlank() || !Double.isFinite(e.getValue()) || e.getValue() <= 0)
                || !Double.isFinite(recovered) || !Double.isFinite(residualKgPerInputKg) || residualKgPerInputKg < 0
                || residualKgPerInputKg > 1 || Math.abs(recovered + residualKgPerInputKg - 1) > 1e-9)
            throw new IllegalArgumentException("Recovery products and residue must account for one kilogram");
    }
}
