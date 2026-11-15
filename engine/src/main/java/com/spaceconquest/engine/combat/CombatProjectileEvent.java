package com.spaceconquest.engine.combat;

/** Stable-ID lifecycle event emitted by campaign combat. */
public record CombatProjectileEvent(
        String projectileId,
        Status status,
        String sourceFleetId,
        String targetFleetId,
        String weaponId,
        double secondsRemaining
) {
    public enum Status { LAUNCHED, IN_FLIGHT, IMPACTED, INTERCEPTED, DISCARDED }

    public CombatProjectileEvent {
        if (projectileId == null || projectileId.isBlank() || status == null) {
            throw new IllegalArgumentException("Projectile event identity and status are required");
        }
        sourceFleetId = sourceFleetId == null ? "" : sourceFleetId;
        targetFleetId = targetFleetId == null ? "" : targetFleetId;
        weaponId = weaponId == null ? "" : weaponId;
        if (!Double.isFinite(secondsRemaining) || secondsRemaining < 0) {
            throw new IllegalArgumentException("Remaining flight time must be finite and non-negative");
        }
    }
}
