package com.spaceconquest.engine.industry;

import java.util.Map;

/** Application-owned crew, rated work and reusable physical construction equipment. */
public record ConstructionCapability(ProductionEquipment equipment, Map<String, Double> equipmentMaterialsKg) {
    public ConstructionCapability {
        equipmentMaterialsKg = Map.copyOf(equipmentMaterialsKg);
        if (equipment == null || equipment.installation() != null || equipment.parallelLines() != 1
                || equipment.autonomousFraction() != 0 || equipmentMaterialsKg.entrySet().stream()
                .anyMatch(e -> e.getKey().isBlank() || !Double.isFinite(e.getValue()) || e.getValue() <= 0))
            throw new IllegalArgumentException("Invalid construction capability");
    }
}
