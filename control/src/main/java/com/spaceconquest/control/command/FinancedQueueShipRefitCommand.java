package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;

/** Reserves the ready refit's material and service-fee budget in the saved yard order. */
public record FinancedQueueShipRefitCommand(String ownerEntityId, String shipId, String targetDesignId)
        implements InvestmentOrderCommand {
    private QueueShipRefitCommand queue() {
        return new QueueShipRefitCommand(ownerEntityId, shipId, targetDesignId,
                QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE);
    }

    @Override public boolean belongsTo(GameState state, String ownerType, String ownerId) {
        return ownerEntityId != null && ownerEntityId.equals(ownerId)
                && InvestmentOrderPurchaseQuote.belongsToShip(state, shipId, ownerType, ownerId);
    }

    @Override public boolean validate(GameState state) {
        return belongsTo(state, InvestmentOrderPurchaseQuote.ownerType(state, ownerEntityId), ownerEntityId)
                && queue().validateForFinancing(state);
    }

    @Override public GameState apply(GameState state) {
        return validate(state) ? queue().applyWithInvestmentEscrow(state) : state;
    }
}
