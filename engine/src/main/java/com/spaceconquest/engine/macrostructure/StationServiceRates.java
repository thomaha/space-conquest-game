package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.PhysicalUnitRounding;

/** Installed service-module throughput and per-ship docking time captured at construction. */
public record StationServiceRates(double fuelTransferKgPerHour, double cargoTransferKgPerHour,
                                  double dockingHoursPerShipSlot) {
    public StationServiceRates {
        fuelTransferKgPerHour = PhysicalUnitRounding.kilograms(fuelTransferKgPerHour);
        cargoTransferKgPerHour = PhysicalUnitRounding.kilograms(cargoTransferKgPerHour);
        if (!valid(fuelTransferKgPerHour) || !valid(cargoTransferKgPerHour)
                || !valid(dockingHoursPerShipSlot))
            throw new IllegalArgumentException("Invalid station service rates");
    }

    public static StationServiceRates none() { return new StationServiceRates(0, 0, 0); }

    private static boolean valid(double value) { return Double.isFinite(value) && value >= 0; }
}
