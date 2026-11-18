package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.habitation.PassengerTransitProcessor;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipInstance;

/** Assigns actual adult residents to crew stations on a stationary, crew-capable ship. */
public record AssignShipCrewCommand(String fleetId, String shipId, String raceId,
                                    int crewCount) implements GameCommand {
    @Override
    public boolean validate(GameState state) {
        if (state == null || fleetId == null || shipId == null || raceId == null || crewCount <= 0) return false;
        Fleet fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())).findFirst().orElse(null);
        ShipInstance ship = fleet == null ? null : fleet.ships().stream()
                .filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        return fleet != null && ship != null && fleet.ownerEntityId().equals(ship.ownerEntityId())
                && CommandLinkCoverage.canReceiveOrders(state, fleet)
                && PassengerTransitProcessor.canAssignCrew(state, fleetId, shipId, raceId, crewCount);
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        return PassengerTransitProcessor.assignCrew(state, fleetId, shipId, raceId, crewCount);
    }
}
