package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Applies application-defined propulsion wear only on interstellar movement days powered by the ship. */
public final class ShipPropulsionWearProcessor {
    private ShipPropulsionWearProcessor() {}

    public static GameState apply(GameState beforeMovement, GameState afterMovement) {
        Map<String, Fleet> beforeById = beforeMovement.fleets().stream()
                .collect(Collectors.toMap(Fleet::id, fleet -> fleet));
        List<Fleet> fleets = afterMovement.fleets().stream().map(after ->
                wearFleet(beforeById.get(after.id()), beforeMovement, after)).toList();
        return afterMovement.withFleets(fleets);
    }

    private static Fleet wearFleet(Fleet before, GameState state, Fleet after) {
        double hours = poweredTravelHours(before, after);
        if (hours <= 0) return after;
        var ships = after.ships().stream().map(ship -> {
            ShipDesign design = FleetSupplySimulation.design(state, ship);
            ShipModuleDamage wear = ship.moduleDamage().poweredHourWear(design, hours);
            return wear == ship.moduleDamage() ? ship : ship.withModuleDamage(wear);
        }).toList();
        return ships.equals(after.ships()) ? after : after.withShips(ships);
    }

    private static double poweredTravelHours(Fleet before, Fleet after) {
        if (before == null || before.ships().isEmpty()) return 0;
        LocalFlight localFlight = before.location().localFlight();
        if (localFlight != null)
            return localFlight.advancedInPowerTick() && !localFlight.interrupted() ? 24 : 0;
        if (before.location().inTransit() || !(Fleet.MODE_WARP.equals(before.interstellarMode())
                || Fleet.MODE_SUBLIGHT.equals(before.interstellarMode()))) return 0;
        boolean moved = !before.currentSystemId().equals(after.currentSystemId())
                || after.transitProgress() > before.transitProgress() + 1e-9
                || after.interstellarElapsedDays() > before.interstellarElapsedDays() + 1e-9;
        return moved ? FlightFuelLimits.availableHours(before, 24) : 0;
    }
}
