package com.spaceconquest.frontend;

import com.spaceconquest.engine.SolarSystem;
import javafx.geometry.Point2D;

import static com.almasb.fxgl.dsl.FXGL.getAppHeight;
import static com.almasb.fxgl.dsl.FXGL.getAppWidth;

/** Projects system-centered simulation coordinates into the star-system map. */
final class SystemMapProjection {
    private static final double LIGHT_YEAR_SCALE = 2000.0;
    private static final double MIN_ORBIT_KM = 5.0e7;
    private static final double ORBIT_SQUASH = 0.05;

    private SystemMapProjection() {}

    static Point2D project(SolarSystem system, double xMeters, double yMeters) {
        double centerX = getAppWidth() / 2.0 + system.x() * LIGHT_YEAR_SCALE;
        double centerY = getAppHeight() / 2.0 + system.y() * LIGHT_YEAR_SCALE * 0.1
                - system.z() * LIGHT_YEAR_SCALE * 0.2;
        double sunRadius = system.sunDiameter() / 2.0 / 1_000_000.0 * 15.0;
        double minRadius = sunRadius + 20.0;
        double maxRadius = getAppWidth() / 2.0 - 100.0;
        double maxOrbitKm = system.planets().stream().mapToDouble(com.spaceconquest.engine.Planet::distance)
                .max().orElse(MIN_ORBIT_KM);
        double distanceKm = Math.max(1.0, Math.hypot(xMeters, yMeters) / 1000.0);
        double denominator = Math.log(Math.max(MIN_ORBIT_KM + 1, maxOrbitKm)) - Math.log(MIN_ORBIT_KM);
        double fraction = denominator <= 0 ? 0 : (Math.log(distanceKm) - Math.log(MIN_ORBIT_KM)) / denominator;
        double radius = minRadius + Math.max(0, Math.min(1, fraction)) * (maxRadius - minRadius);
        double angle = Math.atan2(yMeters, xMeters);
        return new Point2D(centerX + radius * Math.cos(angle), centerY + radius * Math.sin(angle) * ORBIT_SQUASH);
    }
}
