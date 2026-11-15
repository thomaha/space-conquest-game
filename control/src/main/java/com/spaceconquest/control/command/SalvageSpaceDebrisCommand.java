package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.SpaceDebrisSalvageProcessor;

/** Performs one manual day of salvage work unless an automatic salvage order owns the ship. */
public record SalvageSpaceDebrisCommand(String shipId, String debrisFieldId) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)
                || state.shipSalvageOrders().stream().anyMatch(order -> order.shipId().equals(shipId))) return false;
        return SpaceDebrisSalvageProcessor.canSalvage(state, shipId, debrisFieldId);
    }

    @Override public GameState apply(GameState state) {
        return validate(state) ? SpaceDebrisSalvageProcessor.salvage(state, shipId, debrisFieldId) : state;
    }
}
