package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import java.util.List;


/**
 * Command to set the tactical operational stance of a fleet.
 */
public record SetFleetStanceCommand(
        String fleetId,
        String newStance
) implements GameCommand {

    @Override
    public boolean validate(GameState state) {
        if (state == null || fleetId == null || newStance == null) {
            return false;
        }
        boolean stanceValid = "PASSIVE".equalsIgnoreCase(newStance)
                || "AGGRESSIVE".equalsIgnoreCase(newStance)
                || "PATROL".equalsIgnoreCase(newStance)
                || "ESCORT".equalsIgnoreCase(newStance);
        var fleet = state.fleets().stream().filter(item -> item.id().equals(fleetId)).findFirst().orElse(null);
        return stanceValid && fleet != null && com.spaceconquest.engine.galaxy.CommandLinkCoverage
                .canReceiveOrders(state, fleet);
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) {
            return state;
        }

        List<Fleet> updatedFleets = state.fleets().stream().map(fleet -> fleet.id().equals(fleetId)
                ? fleet.withStance(newStance.toUpperCase()) : fleet).toList();
        return state.withFleets(updatedFleets);
    }
}
