package com.spaceconquest.engine.ship;

/** Cylindrical body with a conical nose and flat aft cap for a geometric surface-area estimate. */
public record ShipHullGeometry(double cylindricalLengthM, double diameterM, double noseLengthM) {
    public ShipHullGeometry(double cylindricalLengthM, double diameterM) {
        this(cylindricalLengthM, diameterM, 0);
    }
    public ShipHullGeometry {
        if (!Double.isFinite(cylindricalLengthM) || cylindricalLengthM <= 0
                || !Double.isFinite(diameterM) || diameterM <= 0
                || !Double.isFinite(noseLengthM) || noseLengthM < 0)
            throw new IllegalArgumentException("Hull dimensions must be finite and positive");
    }

    public double internalVolumeM3() {
        double radius = diameterM / 2;
        return Math.PI * radius * radius * cylindricalLengthM
                + Math.PI * radius * radius * noseLengthM / 3;
    }

    public double externalSurfaceAreaM2() {
        double radius = diameterM / 2;
        double noseSlant = Math.hypot(radius, noseLengthM);
        double noseArea = noseLengthM == 0 ? Math.PI * radius * radius : Math.PI * radius * noseSlant;
        return 2 * Math.PI * radius * cylindricalLengthM + Math.PI * radius * radius + noseArea;
    }
}
