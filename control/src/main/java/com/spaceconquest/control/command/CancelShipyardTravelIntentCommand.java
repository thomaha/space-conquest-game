package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.ship.*;

/** Clears an owner's saved remote shipyard instruction without changing physical travel already underway. */
public record CancelShipyardTravelIntentCommand(String ownerId, String fleetId) implements GameCommand {
    private Fleet fleet(GameState state) {
        var fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())).findFirst().orElse(null);
        if (fleet != null || !fleetId.startsWith(IndependentShip.FLEET_PROXY_PREFIX)) return fleet;
        String shipId = fleetId.substring(IndependentShip.FLEET_PROXY_PREFIX.length());
        return state.independentShips().stream().filter(ship -> shipId.equals(ship.id()))
                .findFirst().map(IndependentShip::asFleetProxy).orElse(null);
    }
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || fleetId == null) return false;
        var intent = state.shipyardLedger().travelIntents().get(fleetId);
        var fleet = fleet(state);
        return intent != null && ownerId.equals(intent.ownerId())
                && fleet != null && ownerId.equals(fleet.ownerEntityId())
                && CommandLinkCoverage.canReceiveOrders(state, fleet);
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        return state.toBuilder().shipyardLedger(state.shipyardLedger().travelIntent(fleetId, null)).build();
    }
}
