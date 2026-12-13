package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetOrganization;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Adds selected ships to another fleet without altering their physical state. */
public record TransferFleetShipsCommand(String ownerEntityId, String sourceFleetId, String targetFleetId,
                                       List<String> shipIds) implements GameCommand {
    public TransferFleetShipsCommand { shipIds = shipIds == null ? null : Collections.unmodifiableList(new ArrayList<>(shipIds)); }
    public String problem(GameState state) { return FleetOrganization.transferProblem(state, ownerEntityId, sourceFleetId, targetFleetId, shipIds); }
    @Override public boolean validate(GameState state) {
        if (problem(state) != null || shipIds == null) return false;
        var source = FleetOrganization.find(state, sourceFleetId);
        var target = FleetOrganization.find(state, targetFleetId);
        return source != null && target != null
                && com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, source)
                && com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, target)
                && shipIds.stream().allMatch(id -> com.spaceconquest.engine.galaxy.CommandLinkCoverage
                .shipCanReceiveOrders(state, id));
    }
    @Override public GameState apply(GameState state) {
        return validate(state) ? FleetOrganization.transfer(state, ownerEntityId, sourceFleetId, targetFleetId, shipIds) : state;
    }
}
