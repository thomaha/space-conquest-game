package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;

/** Queues each changed, living ship in a fleet as a separate shared-capacity yard job. */
public record QueueFleetRefitCommand(String ownerEntityId, String fleetId, String targetDesignId,
                                     QueueShipRefitCommand.StockPolicy stockPolicy) implements GameCommand {
    public QueueFleetRefitCommand(String ownerEntityId, String fleetId, String targetDesignId) {
        this(ownerEntityId, fleetId, targetDesignId, QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE);
    }
    public QueueFleetRefitCommand {
        stockPolicy = stockPolicy == null ? QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE : stockPolicy;
    }
    private Fleet fleet(GameState state) {
        return state == null ? null : state.fleets().stream().filter(item -> fleetId.equals(item.id())
                && ownerEntityId.equals(item.ownerEntityId())).findFirst().orElse(null);
    }
    @Override public boolean validate(GameState state) {
        Fleet fleet = fleet(state);
        if (fleet == null || fleet.ships().size() < 2
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, fleet)) return false;
        int changes = 0;
        for (var ship : fleet.ships()) {
            if (ship.currentHullHealth() <= 0) continue;
            var quote = stockPolicy == QueueShipRefitCommand.StockPolicy.WAIT_FOR_REQUESTED
                    ? ShipRefitQuote.inspectRequested(state, ownerEntityId, ship.id(), targetDesignId)
                    : ShipRefitQuote.inspect(state, ownerEntityId, ship.id(), targetDesignId);
            if (quote.comparison() != null && quote.comparison().noChange()) continue;
            boolean accepted = quote.ready() || stockPolicy == QueueShipRefitCommand.StockPolicy.WAIT_FOR_REQUESTED
                    && quote.canWaitForStock();
            if (!accepted) return false;
            changes++;
        }
        return changes > 0;
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        Fleet fleet = fleet(state);
        GameState updated = state;
        for (var ship : fleet.ships()) {
            if (ship.currentHullHealth() <= 0) continue;
            var quote = stockPolicy == QueueShipRefitCommand.StockPolicy.WAIT_FOR_REQUESTED
                    ? ShipRefitQuote.inspectRequested(updated, ownerEntityId, ship.id(), targetDesignId)
                    : ShipRefitQuote.inspect(updated, ownerEntityId, ship.id(), targetDesignId);
            if (quote.comparison() == null || quote.comparison().noChange()) continue;
            updated = new QueueShipRefitCommand(ownerEntityId, ship.id(), targetDesignId, stockPolicy).apply(updated);
        }
        return updated;
    }
}
