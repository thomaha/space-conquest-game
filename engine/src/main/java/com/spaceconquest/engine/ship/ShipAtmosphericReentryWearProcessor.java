package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SolarRadiation;

import java.util.List;

/** Applies technology-defined mount wear when a fleet completes an atmospheric return to a surface. */
public final class ShipAtmosphericReentryWearProcessor {
    private ShipAtmosphericReentryWearProcessor() {}

    public static GameState apply(GameState beforeMovement, GameState afterMovement) {
        var priorById = beforeMovement.fleets().stream().collect(java.util.stream.Collectors.toMap(Fleet::id, fleet -> fleet));
        List<Fleet> fleets = afterMovement.fleets().stream().map(after ->
                enteredAtmosphericSurface(priorById.get(after.id()), afterMovement, after)
                        ? wearFleet(afterMovement, after) : after).toList();
        return afterMovement.withFleets(fleets);
    }

    private static boolean enteredAtmosphericSurface(Fleet prior, GameState after, Fleet fleet) {
        var arrival = fleet.location();
        if (prior == null || prior.location().current().kind() == FleetLocation.Kind.SURFACE
                || arrival.inTransit() || arrival.current().kind() != FleetLocation.Kind.SURFACE) return false;
        var system = after.solarSystems().stream().filter(item -> item.id().equals(fleet.currentSystemId()))
                .findFirst().orElse(null);
        return SolarRadiation.hasAtmosphere(system, arrival.current().entityId());
    }

    private static Fleet wearFleet(GameState state, Fleet fleet) {
        var ships = fleet.ships().stream().map(ship -> {
            ShipDesign design = FleetSupplySimulation.design(state, ship);
            ShipModuleDamage wear = ship.moduleDamage().atmosphericReentryWear(design);
            return wear == ship.moduleDamage() ? ship : ship.withModuleDamage(wear);
        }).toList();
        return ships.equals(fleet.ships()) ? fleet : fleet.withShips(ships);
    }
}
