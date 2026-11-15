package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.IndependentShip;

import java.util.ArrayList;

/** Orders one independent ship to another star system through the shared travel rules. */
public record MoveIndependentShipCommand(String ownerEntityId, String shipId, String targetSystemId,
                                         boolean emergencyOverride) implements GameCommand {
    public boolean validate(GameState state) {
        IndependentShip ship = find(state);
        return ship != null && ownerEntityId != null && ownerEntityId.equals(ship.ownerEntityId())
                && new MoveFleetCommand(proxyId(ship), targetSystemId, emergencyOverride).validate(withProxy(state, ship));
    }

    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        IndependentShip ship = find(state);
        GameState moved = new MoveFleetCommand(proxyId(ship), targetSystemId, emergencyOverride)
                .apply(withProxy(state, ship));
        Fleet proxy = moved.fleets().stream().filter(item -> proxyId(ship).equals(item.id())).findFirst().orElse(null);
        if (proxy == null) return state;
        var updatedShips = state.independentShips().stream().map(item -> item.id().equals(ship.id())
                ? ship.withFleetProxyState(proxy) : item).toList();
        var remainingFleets = moved.fleets().stream().filter(item -> !proxyId(ship).equals(item.id())).toList();
        return moved.toBuilder().fleets(remainingFleets).independentShips(updatedShips).build();
    }

    private IndependentShip find(GameState state) {
        if (state == null || shipId == null) return null;
        return state.independentShips().stream().filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
    }

    private GameState withProxy(GameState state, IndependentShip ship) {
        var fleets = new ArrayList<>(state.fleets());
        fleets.add(ship.asFleetProxy());
        return state.withFleets(fleets);
    }

    private String proxyId(IndependentShip ship) { return IndependentShip.FLEET_PROXY_PREFIX + ship.id(); }
}
