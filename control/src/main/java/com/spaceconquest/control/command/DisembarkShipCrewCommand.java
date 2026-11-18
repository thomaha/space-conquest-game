package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.habitation.PassengerTransitProcessor;

/** Returns an assigned crew to the population at the ship's current planetary or station port. */
public record DisembarkShipCrewCommand(String fleetId, String shipId) implements GameCommand {
    @Override
    public boolean validate(GameState state) {
        if (state == null || fleetId == null || shipId == null) return false;
        var fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())).findFirst().orElse(null);
        return fleet != null && CommandLinkCoverage.canReceiveOrders(state, fleet)
                && PassengerTransitProcessor.canDisembarkCrew(state, fleetId, shipId);
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        return PassengerTransitProcessor.disembarkCrew(state, fleetId, shipId);
    }
}
