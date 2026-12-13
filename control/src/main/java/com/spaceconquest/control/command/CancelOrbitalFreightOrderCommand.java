package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipMiningProcessor;

/** Cancels an automated orbital freight assignment while central command is in contact. */
public record CancelOrbitalFreightOrderCommand(String ownerId, String shipId) implements GameCommand {
    @Override public boolean validate(GameState state) {
        var order = state == null ? null : state.orbitalFreightOrders().stream()
                .filter(item -> item.shipId().equals(shipId) && item.ownerId().equals(ownerId))
                .findFirst().orElse(null);
        var fleet = state == null ? null : ShipMiningProcessor.fleet(state, shipId);
        return state != null && ownerId != null && shipId != null && order != null
                && fleet != null && !fleet.location().inTransit()
                && com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId);
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        return state.withOrbitalFreightOrders(state.orbitalFreightOrders().stream()
                .filter(order -> !order.shipId().equals(shipId)).toList());
    }
}
