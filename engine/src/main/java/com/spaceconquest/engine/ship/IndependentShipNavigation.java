package com.spaceconquest.engine.ship;

import java.util.Map;

/** Saved movement commitments for a ship travelling without fleet membership. */
public record IndependentShipNavigation(String targetSystemId, double transitProgress, boolean inWarp,
        String interstellarMode, double interstellarTravelDays, double interstellarDistanceMeters,
        double interstellarAccelerationMps2, double interstellarElapsedDays, double interstellarPeakSpeedMps,
        Map<String, Double> interstellarFuelBudgetKg, FlightMotion flightMotion,
        Map<String, JourneyPropulsion> journeyPropulsion, FleetShieldPolicy.Mode shieldPolicy) {
    public IndependentShipNavigation {
        interstellarMode = interstellarMode == null ? "" : interstellarMode;
        interstellarFuelBudgetKg = interstellarFuelBudgetKg == null ? Map.of() : Map.copyOf(interstellarFuelBudgetKg);
        journeyPropulsion = journeyPropulsion == null ? Map.of() : Map.copyOf(journeyPropulsion);
        shieldPolicy = shieldPolicy == null ? FleetShieldPolicy.Mode.AUTOMATIC : shieldPolicy;
    }

    public static IndependentShipNavigation stationary() {
        return new IndependentShipNavigation("", 0, false, "", 0, 0, 0, 0, 0,
                Map.of(), null, Map.of(), FleetShieldPolicy.Mode.AUTOMATIC);
    }

    public static IndependentShipNavigation fromFleet(Fleet fleet) {
        return new IndependentShipNavigation(fleet.targetSystemId(), fleet.transitProgress(), fleet.isInWarp(),
                fleet.interstellarMode(), fleet.interstellarTravelDays(), fleet.interstellarDistanceMeters(),
                fleet.interstellarAccelerationMps2(), fleet.interstellarElapsedDays(), fleet.interstellarPeakSpeedMps(),
                fleet.interstellarFuelBudgetKg(), fleet.flightMotion(), fleet.journeyPropulsion(), fleet.shieldPolicy());
    }
}
