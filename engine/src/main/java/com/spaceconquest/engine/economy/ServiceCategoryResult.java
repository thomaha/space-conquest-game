package com.spaceconquest.engine.economy;

/** Saved baseline need, total requested output and delivery for one body-local service category. */
public record ServiceCategoryResult(double requiredUnits, double requestedUnits, double deliveredUnits) {
    public ServiceCategoryResult {
        if (!Double.isFinite(requiredUnits) || requiredUnits < 0
                || !Double.isFinite(requestedUnits) || requestedUnits < requiredUnits - 1e-7
                || !Double.isFinite(deliveredUnits) || deliveredUnits < 0
                || deliveredUnits > requestedUnits + 1e-7) {
            throw new IllegalArgumentException("Invalid service category result");
        }
    }

    public ServiceCategoryResult(double requiredUnits, double deliveredUnits) {
        this(requiredUnits, requiredUnits, deliveredUnits);
    }

    public double coverageRatio() {
        return Math.clamp(deliveryRatio(), 0.0, 1.0);
    }

    public double deliveryRatio() {
        if (requiredUnits <= 0) return 1.0;
        return deliveredUnits / requiredUnits;
    }
}
