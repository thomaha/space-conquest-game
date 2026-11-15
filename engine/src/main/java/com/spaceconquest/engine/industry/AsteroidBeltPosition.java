package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.AsteroidBelt;

/** Stable local coordinates for a minor body near its belt's representative orbital site. */
public record AsteroidBeltPosition(double offsetXKm, double offsetYKm, double offsetZKm) {
    public AsteroidBeltPosition {
        if (!Double.isFinite(offsetXKm) || !Double.isFinite(offsetYKm) || !Double.isFinite(offsetZKm))
            throw new IllegalArgumentException("Invalid asteroid position");
    }

    public static AsteroidBeltPosition forDeposit(AsteroidBelt belt, String depositId) {
        if (belt == null || belt.distanceKm() == null || depositId == null || depositId.isBlank()) return null;
        long seed = Integer.toUnsignedLong((belt.id() + ":asteroid:" + depositId).hashCode());
        double angle = fraction(seed) * Math.PI * 2;
        double elevation = (fraction(seed / 17 + 31) - .5) * Math.toRadians(12);
        double distance = 25_000 + seed / 131 % 475_001;
        double horizontal = distance * Math.cos(elevation);
        return new AsteroidBeltPosition(horizontal * Math.cos(angle), horizontal * Math.sin(angle),
                distance * Math.sin(elevation));
    }

    private static double fraction(long value) {
        return (value & 0xffff_ffffL) / 4_294_967_296.0;
    }
}
