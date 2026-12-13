package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.ShipyardTravelIntent;

/** Queues an independent ship's refit at a destination and starts its trip in the same tick. */
public record QueueAndRouteIndependentShipRefitCommand(String ownerEntityId, String shipId,
        String targetDesignId, FleetLocation.Kind targetKind, String targetBaseId,
        QueueShipRefitCommand.StockPolicy stockPolicy) implements GameCommand {
    public QueueAndRouteIndependentShipRefitCommand {
        stockPolicy = stockPolicy == null ? QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE : stockPolicy;
    }

    private MoveIndependentShipLocalCommand travel() {
        return new MoveIndependentShipLocalCommand(ownerEntityId, shipId, targetKind, targetBaseId, false, null);
    }

    private GameState projectedArrival(GameState state) {
        var independent = find(state);
        if (independent == null) return null;
        var proxy = independent.asFleetProxy().withLocation(FleetLocation.at(new FleetLocation.Site(targetKind, targetBaseId, null)));
        var arrival = state.withIndependentShips(state.independentShips().stream()
                .map(item -> shipId.equals(item.id()) ? independent.withFleetProxyState(proxy) : item).toList());
        String proxyId = IndependentShip.FLEET_PROXY_PREFIX + shipId;
        var intent = new ShipyardTravelIntent(ownerEntityId, proxyId, independent.systemId(), targetKind,
                targetBaseId, shipId, targetDesignId, false, travelPolicy());
        return arrival.toBuilder().shipyardLedger(arrival.shipyardLedger().travelIntent(proxyId, intent)).build();
    }

    private ShipyardTravelIntent.RefitPolicy travelPolicy() {
        return stockPolicy == QueueShipRefitCommand.StockPolicy.WAIT_FOR_REQUESTED
                ? ShipyardTravelIntent.RefitPolicy.WAIT_FOR_REQUESTED : ShipyardTravelIntent.RefitPolicy.BEST_AVAILABLE;
    }

    @Override public boolean validate(GameState state) {
        if (ownerEntityId == null || targetDesignId == null || targetBaseId == null || targetKind == null
                || !travel().validate(state)) return false;
        var moved = travel().apply(state);
        var arrival = projectedArrival(moved);
        return arrival != null && new QueueShipRefitCommand(ownerEntityId, shipId, targetDesignId, stockPolicy).validate(arrival);
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var moved = travel().apply(state);
        var queued = new QueueShipRefitCommand(ownerEntityId, shipId, targetDesignId, stockPolicy).apply(projectedArrival(moved));
        return moved.toBuilder().shipDesigns(queued.shipDesigns())
                .shipConstructionOrders(queued.shipConstructionOrders()).build();
    }

    private IndependentShip find(GameState state) {
        if (state == null || shipId == null) return null;
        return state.independentShips().stream().filter(item -> shipId.equals(item.id())
                && ownerEntityId.equals(item.ownerEntityId())).findFirst().orElse(null);
    }
}
