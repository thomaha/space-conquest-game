package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipyardTravelIntent;

/** Saves a refit at the destination yard and starts the local trip in the same tick. */
public record QueueAndRouteShipRefitCommand(String ownerEntityId, String fleetId, String shipId,
        String targetDesignId, FleetLocation.Kind targetKind, String targetBaseId,
        boolean wholeFleet, QueueShipRefitCommand.StockPolicy stockPolicy) implements GameCommand {
    public QueueAndRouteShipRefitCommand {
        stockPolicy = stockPolicy == null ? QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE : stockPolicy;
    }
    private MoveFleetLocalCommand travel() {
        return new MoveFleetLocalCommand(fleetId, targetKind, targetBaseId);
    }
    private GameCommand refit() {
        return wholeFleet
                ? new QueueArrivedFleetRefitCommand(ownerEntityId, fleetId, targetDesignId, stockPolicy)
                : new QueueShipRefitCommand(ownerEntityId, shipId, targetDesignId, stockPolicy);
    }
    private GameState projectedArrival(GameState state) {
        Fleet fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())).findFirst().orElse(null);
        if (fleet == null || fleet.ships().isEmpty() || targetKind == null || targetBaseId == null) return null;
        Fleet arrived = fleet.withLocation(FleetLocation.at(new FleetLocation.Site(targetKind, targetBaseId, null)));
        String refitShip = shipId == null || shipId.isBlank() ? fleet.ships().getFirst().id() : shipId;
        var intent = new ShipyardTravelIntent(ownerEntityId, fleetId, fleet.currentSystemId(), targetKind,
                targetBaseId, refitShip, targetDesignId, wholeFleet, travelPolicy());
        var arrival = state.withFleets(state.fleets().stream().map(item -> fleetId.equals(item.id()) ? arrived : item).toList());
        return arrival.toBuilder().shipyardLedger(arrival.shipyardLedger().travelIntent(fleetId, intent)).build();
    }
    private ShipyardTravelIntent.RefitPolicy travelPolicy() {
        return stockPolicy == QueueShipRefitCommand.StockPolicy.WAIT_FOR_REQUESTED
                ? ShipyardTravelIntent.RefitPolicy.WAIT_FOR_REQUESTED : ShipyardTravelIntent.RefitPolicy.BEST_AVAILABLE;
    }
    @Override public boolean validate(GameState state) {
        if (ownerEntityId == null || fleetId == null || targetDesignId == null
                || targetBaseId == null || targetKind == null || !travel().validate(state)) return false;
        GameState moved = travel().apply(state);
        GameState arrival = projectedArrival(moved);
        GameCommand order = arrival == null ? null : refit();
        return order != null && order.validate(arrival);
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        GameState moved = travel().apply(state);
        GameState arrival = projectedArrival(moved);
        GameState queued = refit().apply(arrival);
        return moved.toBuilder().shipDesigns(queued.shipDesigns())
                .shipConstructionOrders(queued.shipConstructionOrders()).build();
    }
}
