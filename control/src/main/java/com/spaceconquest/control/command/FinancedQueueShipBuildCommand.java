package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.EconomicOwnership;

/** Queues a ship build with its quoted materials and service budget held in order escrow. */
public record FinancedQueueShipBuildCommand(String ownerEntityId, String designId, String systemId)
        implements InvestmentOrderCommand {
    private QueueShipBuildCommand queue() {
        return new QueueShipBuildCommand(ownerEntityId, designId, systemId);
    }

    @Override public boolean belongsTo(GameState state, String ownerType, String ownerId) {
        return ownerEntityId != null && ownerEntityId.equals(ownerId)
                && InvestmentOrderPurchaseQuote.ownerType(state, ownerEntityId) != null
                && InvestmentOrderPurchaseQuote.ownerType(state, ownerEntityId).equals(ownerType);
    }

    @Override public boolean validate(GameState state) {
        if (!belongsTo(state, InvestmentOrderPurchaseQuote.ownerType(state, ownerEntityId), ownerEntityId)
                || !queue().validate(state)) return false;
        var cost = queue().financingCost(state);
        return cost.isPresent() && EconomicOwnership.cash(state, ownerEntityId) + 0.000001 >= cost.getAsDouble();
    }

    @Override public GameState apply(GameState state) {
        return validate(state) ? queue().applyWithInvestmentEscrow(state) : state;
    }
}
