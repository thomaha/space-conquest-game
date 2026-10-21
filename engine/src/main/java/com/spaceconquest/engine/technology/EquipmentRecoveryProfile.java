package com.spaceconquest.engine.technology;

import java.util.Map;

/** Conserved scrap products per kilogram of an installed equipment material. */
public record EquipmentRecoveryProfile(Map<String, Double> outputsKgPerInputKg) {
    public EquipmentRecoveryProfile {
        outputsKgPerInputKg = outputsKgPerInputKg == null ? Map.of() : Map.copyOf(outputsKgPerInputKg);
        double total = outputsKgPerInputKg.values().stream().mapToDouble(Double::doubleValue).sum();
        if (outputsKgPerInputKg.isEmpty() || outputsKgPerInputKg.entrySet().stream()
                .anyMatch(e -> e.getKey() == null || e.getKey().isBlank() || !Double.isFinite(e.getValue()) || e.getValue() <= 0)
                || !Double.isFinite(total) || Math.abs(total - 1) > 1e-9)
            throw new IllegalArgumentException("Equipment recovery outputs must conserve one kilogram");
    }
}
