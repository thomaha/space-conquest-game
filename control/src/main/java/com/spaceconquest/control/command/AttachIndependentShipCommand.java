package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetOrganization;

/** Adds one independent ship to a fleet at the same stationary site. */
public record AttachIndependentShipCommand(String ownerEntityId, String shipId,
                                           String targetFleetId) implements GameCommand {
    public String problem(GameState state) {
        return FleetOrganization.attachIndependentProblem(state, ownerEntityId, shipId, targetFleetId);
    }

    @Override public boolean validate(GameState state) {
        if (problem(state) != null || !com.spaceconquest.engine.galaxy.CommandLinkCoverage
                .shipCanReceiveOrders(state, shipId)) return false;
        var target = FleetOrganization.find(state, targetFleetId);
        return target != null && com.spaceconquest.engine.galaxy.CommandLinkCoverage
                .canReceiveOrders(state, target);
    }

    @Override public GameState apply(GameState state) {
        return validate(state) ? FleetOrganization.attachIndependent(state, ownerEntityId, shipId, targetFleetId) : state;
    }
}
