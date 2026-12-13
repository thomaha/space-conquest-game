package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetOrganization;

import java.util.List;

/** Removes selected stationary ships from fleet membership. */
public record DetachIndependentShipsCommand(String ownerEntityId, String sourceFleetId,
                                            List<String> shipIds) implements GameCommand {
    public DetachIndependentShipsCommand {
        shipIds = shipIds == null ? null : List.copyOf(shipIds);
    }

    public String problem(GameState state) {
        return FleetOrganization.detachIndependentProblem(state, ownerEntityId, sourceFleetId, shipIds);
    }

    @Override public boolean validate(GameState state) {
        if (problem(state) != null || shipIds == null || !com.spaceconquest.engine.galaxy.CommandLinkCoverage
                .canReceiveOrders(state, FleetOrganization.find(state, sourceFleetId))) return false;
        return shipIds.stream().allMatch(id -> com.spaceconquest.engine.galaxy.CommandLinkCoverage
                .shipCanReceiveOrders(state, id));
    }

    @Override public GameState apply(GameState state) {
        return validate(state) ? FleetOrganization.detachIndependent(state, ownerEntityId, sourceFleetId, shipIds) : state;
    }
}
