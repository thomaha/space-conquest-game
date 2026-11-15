package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.ship.ShipModule;

/** Immutable campaign snapshot of one projectile that has not resolved yet. */
public record InFlightCombatProjectile(
        String id,
        String sourceFleetId,
        String targetFleetId,
        String sourceShipId,
        ShipModule weapon,
        double damage,
        double separationMeters,
        double speedMetersPerSecond,
        double initialFlightSeconds,
        double secondsRemaining,
        boolean requiresLiveGuidance
) {
    public InFlightCombatProjectile {
        if (id == null || id.isBlank() || sourceFleetId == null || sourceFleetId.isBlank()
                || targetFleetId == null || targetFleetId.isBlank() || weapon == null) {
            throw new IllegalArgumentException("Projectile identity, participants and weapon are required");
        }
        if (!Double.isFinite(damage) || damage < 0 || !Double.isFinite(separationMeters) || separationMeters < 0
                || !Double.isFinite(speedMetersPerSecond) || speedMetersPerSecond <= 0
                || !Double.isFinite(initialFlightSeconds) || initialFlightSeconds <= 0
                || !Double.isFinite(secondsRemaining) || secondsRemaining < 0) {
            throw new IllegalArgumentException("Projectile flight values must be finite and non-negative");
        }
        sourceShipId = sourceShipId == null ? "" : sourceShipId;
    }
}
