package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetOrganization;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Removes a selected proper subset into a named fleet at the same position and progress. */
public record SplitFleetCommand(String ownerEntityId, String sourceFleetId, List<String> shipIds,
                                String newFleetId, String newFleetName) implements GameCommand {
    public SplitFleetCommand { shipIds = shipIds == null ? null : Collections.unmodifiableList(new ArrayList<>(shipIds)); }
    public String problem(GameState state) { return FleetOrganization.splitProblem(state, ownerEntityId, sourceFleetId, shipIds, newFleetId, newFleetName); }
    @Override public boolean validate(GameState state) {
        var fleet = state == null ? null : FleetOrganization.find(state, sourceFleetId);
        return problem(state) == null && fleet != null
                && com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, fleet)
                && shipIds != null && shipIds.stream().allMatch(id -> com.spaceconquest.engine.galaxy
                .CommandLinkCoverage.shipCanReceiveOrders(state, id));
    }
    @Override public GameState apply(GameState state) {
        return validate(state) ? FleetOrganization.split(state, ownerEntityId, sourceFleetId, shipIds, newFleetId, newFleetName) : state;
    }
}
