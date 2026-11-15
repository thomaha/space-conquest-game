package com.spaceconquest.engine.ship;

/** Defines a reactor or drive feed material and its consumption/performance factors. */
public record DriveFuelCapability(String materialId, double exhaustMultiplier, double kgPerPropellantKg) {
    public DriveFuelCapability {
        if (materialId == null || materialId.isBlank() || !Double.isFinite(exhaustMultiplier)
                || exhaustMultiplier <= 0 || !Double.isFinite(kgPerPropellantKg) || kgPerPropellantKg < 0) {
            throw new IllegalArgumentException("Invalid drive fuel capability: " + materialId);
        }
    }
}
