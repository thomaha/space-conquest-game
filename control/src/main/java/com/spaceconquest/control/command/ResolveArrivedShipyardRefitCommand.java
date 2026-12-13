package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;

/** Applies a player's revised refit choice at the yard and clears its saved travel instruction atomically. */
public record ResolveArrivedShipyardRefitCommand(String ownerId, String fleetId, String shipId,
        String targetDesignId, boolean wholeFleet, QueueShipRefitCommand.StockPolicy stockPolicy) implements GameCommand {
    public ResolveArrivedShipyardRefitCommand {
        stockPolicy = stockPolicy == null ? QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE : stockPolicy;
    }
    private ShipyardTravelIntent intent(GameState state) {
        return state.shipyardLedger().travelIntents().get(fleetId);
    }
    private Fleet fleet(GameState state) {
        var fleet = FleetOrganization.find(state, fleetId);
        if (fleet != null || !fleetId.startsWith(IndependentShip.FLEET_PROXY_PREFIX)) return fleet;
        String independentId = fleetId.substring(IndependentShip.FLEET_PROXY_PREFIX.length());
        return state.independentShips().stream().filter(ship -> independentId.equals(ship.id()))
                .findFirst().map(IndependentShip::asFleetProxy).orElse(null);
    }
    private boolean arrivedAtSavedYard(GameState state, Fleet fleet, ShipyardTravelIntent intent) {
        return fleet != null && intent != null && ownerId.equals(intent.ownerId())
                && intent.systemId().equals(fleet.currentSystemId()) && !fleet.location().inTransit()
                && fleet.location().current().kind() == intent.destinationKind()
                && intent.yardId().equals(fleet.location().current().entityId());
    }
    private GameCommand refit() {
        return wholeFleet ? new QueueFleetRefitCommand(ownerId, fleetId, targetDesignId, stockPolicy)
                : new QueueShipRefitCommand(ownerId, shipId, targetDesignId, stockPolicy);
    }
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || fleetId == null || targetDesignId == null
                || !wholeFleet && (shipId == null || shipId.isBlank())) return false;
        var intent = intent(state); var fleet = fleet(state);
        if (!arrivedAtSavedYard(state, fleet, intent) || !intent.queuesRefit()
                || !targetDesignId.equals(intent.targetDesignId())
                || wholeFleet != intent.wholeFleet()
                || !wholeFleet && !shipId.equals(intent.shipId())) return false;
        if (!com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, fleet)) return false;
        return refit().validate(state);
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var queued = refit().apply(state);
        if (queued.shipConstructionOrders().size() <= state.shipConstructionOrders().size()) return state;
        return queued.toBuilder().shipyardLedger(queued.shipyardLedger().travelIntent(fleetId, null)).build();
    }
}
