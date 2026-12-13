package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetOrganization;

/** Executes a previously saved fleet-refit choice after the fleet reaches its remote yard. */
record QueueArrivedFleetRefitCommand(String ownerId, String fleetId, String targetDesignId,
        QueueShipRefitCommand.StockPolicy stockPolicy) implements GameCommand {
    QueueArrivedFleetRefitCommand {
        stockPolicy = stockPolicy == null ? QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE : stockPolicy;
    }
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || fleetId == null) return false;
        var fleet = FleetOrganization.find(state, fleetId);
        if (fleet == null || !ownerId.equals(fleet.ownerEntityId())) return false;
        boolean changed = false;
        for (var ship : fleet.ships()) {
            if (ship.currentHullHealth() <= 0) continue;
            var quote = stockPolicy == QueueShipRefitCommand.StockPolicy.WAIT_FOR_REQUESTED
                    ? ShipRefitQuote.inspectRequested(state, ownerId, ship.id(), targetDesignId)
                    : ShipRefitQuote.inspect(state, ownerId, ship.id(), targetDesignId);
            if (quote.comparison() != null && quote.comparison().noChange()) continue;
            var order = new QueueShipRefitCommand(ownerId, ship.id(), targetDesignId, stockPolicy);
            if (!order.validate(state)) return false;
            changed = true;
        }
        return changed;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var result = state;
        var fleet = FleetOrganization.find(state, fleetId);
        for (var ship : fleet.ships()) {
            if (ship.currentHullHealth() <= 0) continue;
            var order = new QueueShipRefitCommand(ownerId, ship.id(), targetDesignId, stockPolicy);
            if (order.validate(result)) result = order.apply(result);
        }
        return result;
    }
}
