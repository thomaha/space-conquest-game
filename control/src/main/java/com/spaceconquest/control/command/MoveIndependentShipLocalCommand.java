package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.IndependentShip;

import java.util.ArrayList;

/** Starts a validated same-system journey for a ship outside fleet membership. */
public record MoveIndependentShipLocalCommand(String ownerEntityId, String shipId,
        FleetLocation.Kind targetKind, String targetEntityId, boolean emergencyOverride,
        Double targetParkingAltitudeKm) implements GameCommand {

    public boolean validate(GameState state) {
        IndependentShip ship = find(state, shipId);
        if (ship == null || ownerEntityId == null || !ownerEntityId.equals(ship.ownerEntityId())
                || targetKind == null || targetEntityId == null)
            return false;
        return delegated(ship).validate(withProxy(state, ship));
    }

    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        IndependentShip ship = find(state, shipId);
        GameState moved = delegated(ship).apply(withProxy(state, ship));
        Fleet proxy = moved.fleets().stream().filter(item -> proxyId(ship).equals(item.id())).findFirst().orElse(null);
        if (proxy == null) return state;
        var updatedShips = state.independentShips().stream().map(item -> item.id().equals(ship.id())
                ? ship.withFleetProxyState(proxy) : item).toList();
        var remainingFleets = moved.fleets().stream().filter(item -> !proxyId(ship).equals(item.id())).toList();
        return moved.toBuilder().fleets(remainingFleets).independentShips(updatedShips).build();
    }

    private MoveFleetLocalCommand delegated(IndependentShip ship) {
        return new MoveFleetLocalCommand(proxyId(ship), targetKind, targetEntityId,
                emergencyOverride, targetParkingAltitudeKm);
    }

    private GameState withProxy(GameState state, IndependentShip ship) {
        var fleets = new ArrayList<>(state.fleets());
        fleets.add(ship.asFleetProxy());
        return state.withFleets(fleets);
    }

    private IndependentShip find(GameState state, String id) {
        if (state == null || id == null) return null;
        return state.independentShips().stream().filter(item -> id.equals(item.id())).findFirst().orElse(null);
    }

    private String proxyId(IndependentShip ship) { return IndependentShip.FLEET_PROXY_PREFIX + ship.id(); }
}
