package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;

/** Cancels the persistent salvage and delivery cycle assigned to a ship. */
public record CancelShipSalvageOrderCommand(String ownerId, String shipId) implements GameCommand {
    @Override public boolean validate(GameState state) {
        return state != null && ownerId != null && shipId != null
                && com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)
                && state.shipSalvageOrders().stream().anyMatch(order -> order.shipId().equals(shipId)
                && order.ownerId().equals(ownerId));
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        return state.withShipSalvageOrders(state.shipSalvageOrders().stream()
                .filter(order -> !order.shipId().equals(shipId)).toList());
    }
}
