package com.spaceconquest.engine.combat;

/** Shared impact limits loaded from the space-debris data file. */
public record SpaceDebrisPolicy(double maximumHullFractionPerCollision, double collisionRadiusMeters,
                                double avoidanceLateralClearanceMeters, double avoidanceLongitudinalClearanceMeters) {
    public SpaceDebrisPolicy {
        if (!Double.isFinite(maximumHullFractionPerCollision) || maximumHullFractionPerCollision <= 0
                || maximumHullFractionPerCollision > 1 || !Double.isFinite(collisionRadiusMeters)
                || collisionRadiusMeters <= 0 || !Double.isFinite(avoidanceLateralClearanceMeters)
                || avoidanceLateralClearanceMeters <= 0 || !Double.isFinite(avoidanceLongitudinalClearanceMeters)
                || avoidanceLongitudinalClearanceMeters <= 0)
            throw new IllegalArgumentException("Invalid debris impact policy");
    }
}
