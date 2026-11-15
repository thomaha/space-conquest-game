package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.combat.TacticalCombatProcessor;

/** A ship operating outside fleet membership while retaining its own location and combat order. */
public record IndependentShip(ShipInstance ship, String systemId, double coordinateX, double coordinateY,
                              FleetLocation location, String combatTargetSubsystem, FleetFuelPolicy fuelPolicy,
                              IndependentShipNavigation navigation) {
    public static final String FLEET_PROXY_PREFIX = "independent_ship:";

    public IndependentShip(ShipInstance ship, String systemId, double coordinateX, double coordinateY,
                           FleetLocation location, String combatTargetSubsystem) {
        this(ship, systemId, coordinateX, coordinateY, location, combatTargetSubsystem,
                FleetFuelPolicy.automatic(), IndependentShipNavigation.stationary());
    }

    public IndependentShip(ShipInstance ship, String systemId, double coordinateX, double coordinateY,
                           FleetLocation location, String combatTargetSubsystem, FleetFuelPolicy fuelPolicy) {
        this(ship, systemId, coordinateX, coordinateY, location, combatTargetSubsystem,
                fuelPolicy, IndependentShipNavigation.stationary());
    }
    public IndependentShip {
        if (ship == null || systemId == null || systemId.isBlank() || location == null
                || !Double.isFinite(coordinateX) || !Double.isFinite(coordinateY))
            throw new IllegalArgumentException("Independent ship needs a ship, system, coordinates and location");
        if (combatTargetSubsystem == null || combatTargetSubsystem.isBlank())
            combatTargetSubsystem = TacticalCombatProcessor.TARGET_SUBSYSTEM_ALL;
        if (fuelPolicy == null) fuelPolicy = FleetFuelPolicy.automatic();
        if (navigation == null) navigation = IndependentShipNavigation.stationary();
    }

    public String id() { return ship.id(); }
    public String ownerEntityId() { return ship.ownerEntityId(); }

    /** Temporary one-ship adapter for shared sensor and combat calculations. */
    public Fleet asFleetProxy() {
        return new Fleet(FLEET_PROXY_PREFIX + id(), id(), ownerEntityId(), systemId, navigation.targetSystemId(),
                coordinateX, coordinateY, navigation.transitProgress(), navigation.inWarp(), "PASSIVE",
                java.util.List.of(ship), location, navigation.interstellarMode(), navigation.interstellarTravelDays(),
                navigation.interstellarDistanceMeters(), navigation.interstellarAccelerationMps2(),
                navigation.interstellarElapsedDays(), navigation.interstellarPeakSpeedMps(),
                navigation.interstellarFuelBudgetKg(), navigation.flightMotion(), navigation.journeyPropulsion(),
                fuelPolicy, null, null, null, navigation.shieldPolicy(), combatTargetSubsystem);
    }

    public IndependentShip withFleetProxyState(Fleet proxy) {
        if (proxy == null || !proxy.id().equals(FLEET_PROXY_PREFIX + id()) || proxy.ships().size() != 1)
            throw new IllegalArgumentException("Fleet proxy must represent this independent ship");
        return new IndependentShip(proxy.ships().getFirst(), proxy.currentSystemId(), proxy.coordinateX(),
                proxy.coordinateY(), proxy.location(), proxy.combatTargetSubsystem(), proxy.fuelPolicy(),
                IndependentShipNavigation.fromFleet(proxy));
    }

    public IndependentShip withShip(ShipInstance value) {
        return new IndependentShip(value, systemId, coordinateX, coordinateY, location, combatTargetSubsystem,
                fuelPolicy, navigation);
    }

    public IndependentShip withCombatTargetSubsystem(String value) {
        return new IndependentShip(ship, systemId, coordinateX, coordinateY, location, value, fuelPolicy, navigation);
    }
}
