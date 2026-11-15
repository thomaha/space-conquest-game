package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;

import com.spaceconquest.engine.combat.TacticalCombatProcessor;
import java.util.List;

/**
 * Command to set the tactical subsystem target priority for a fleet during space combat engagements.
 */
public record TargetSubsystemCommand(
        String fleetId,
        String targetedSubsystem
) implements GameCommand {

    @Override
    public boolean validate(GameState state) {
        if (state == null || fleetId == null || targetedSubsystem == null) {
            return false;
        }
        boolean supportedTarget = List.of(TacticalCombatProcessor.TARGET_SUBSYSTEM_ALL,
                TacticalCombatProcessor.TARGET_SUBSYSTEM_WARP, TacticalCombatProcessor.TARGET_SUBSYSTEM_WEAPONS,
                TacticalCombatProcessor.TARGET_SUBSYSTEM_SHIELDS, TacticalCombatProcessor.TARGET_SUBSYSTEM_ENGINES)
                .contains(targetedSubsystem.toUpperCase(java.util.Locale.ROOT));
        return supportedTarget && (state.fleets().stream().anyMatch(f -> f.id().equals(fleetId))
                || state.independentShips().stream().anyMatch(ship -> ship.id().equals(fleetId)))
                && com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, fleetId);
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) {
            return state;
        }

        List<Fleet> updatedFleets = state.fleets().stream().map(fleet -> fleet.id().equals(fleetId)
                ? fleet.withCombatTargetSubsystem(targetedSubsystem.toUpperCase(java.util.Locale.ROOT)) : fleet).toList();
        List<com.spaceconquest.engine.ship.IndependentShip> updatedShips = state.independentShips().stream()
                .map(ship -> ship.id().equals(fleetId)
                        ? ship.withCombatTargetSubsystem(targetedSubsystem.toUpperCase(java.util.Locale.ROOT)) : ship).toList();
        return state.toBuilder().fleets(updatedFleets).independentShips(updatedShips).build();
    }
}
