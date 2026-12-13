package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.logistics.TradeRoute;

import java.util.ArrayList;
import java.util.List;

/**
 * Command to cancel or deactivate an active automated trade route.
 */
public record CancelTradeRouteCommand(
        String routeId,
        String ownerEntityId
) implements GameCommand {

    @Override
    public boolean validate(GameState state) {
        if (state == null || routeId == null || ownerEntityId == null) return false;
        var route = state.tradeRoutes().stream().filter(item -> routeId.equals(item.id())
                && ownerEntityId.equals(item.ownerEntityId())).findFirst().orElse(null);
        if (route == null) return false;
        return route.assignedFreighterIds().stream().allMatch(shipId -> {
            var ship = state.fleets().stream().flatMap(fleet -> fleet.ships().stream())
                    .filter(item -> shipId.equals(item.id())).findFirst().orElseGet(() ->
                            state.independentShips().stream().filter(item -> shipId.equals(item.id()))
                                    .map(com.spaceconquest.engine.ship.IndependentShip::ship).findFirst().orElse(null));
            return ship == null || ship.currentHullHealth() <= 0
                    || com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId);
        });
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;

        List<TradeRoute> updated = new ArrayList<>();
        for (TradeRoute r : state.tradeRoutes()) {
            if (r.id().equals(routeId)) {
                updated.add(r.withActive(false));
            } else {
                updated.add(r);
            }
        }

        return state.toBuilder()
                .tradeRoutes(updated)
                .build();
    }

}
