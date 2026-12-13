package com.spaceconquest.engine.ship;

/** Shared hold budget for freight, general shipboard supplies and passengers. */
public final class ShipPayloadCapacity {
    private static final double PASSENGER_MASS_KG = 80.0;

    private ShipPayloadCapacity() {}

    public static double occupiedKg(ShipInstance ship) {
        if (ship == null) return Double.POSITIVE_INFINITY;
        if (ship.storedCargoKg().values().stream().anyMatch(kg -> kg == null || !Double.isFinite(kg) || kg < 0))
            return Double.POSITIVE_INFINITY;
        double cargo = ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum();
        // Propellant and electrical fuel use dedicated tanks; general resupply stores share the cargo hold.
        double mass = cargo + ship.supplyFuelMassKg() + ship.cabinAtmosphereMassKg()
                + Math.max(0, ship.passengerCount()) * PASSENGER_MASS_KG;
        return Double.isFinite(mass) && mass >= 0 ? mass : Double.POSITIVE_INFINITY;
    }

    public static double remainingKg(ShipDesign design, ShipInstance ship) {
        if (design == null || ship == null) return 0;
        double occupied = occupiedKg(ship);
        return Double.isFinite(occupied) ? Math.max(0, design.maxCargoMassKg() - occupied) : 0;
    }
}
