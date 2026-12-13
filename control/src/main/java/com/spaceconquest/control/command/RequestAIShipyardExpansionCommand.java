package com.spaceconquest.control.command;

import com.spaceconquest.control.ai.ShipyardInvestmentQuote;
import com.spaceconquest.engine.GameState;

/** Rechecks paid demand, ownership, reserves and saved pending projects at the simulation tick. */
public record RequestAIShipyardExpansionCommand(String ownerEntityId, String systemId, String yardId) implements InvestmentOrderCommand {
    @Override public boolean validate(GameState state) {
        return state != null && ownerEntityId != null && systemId != null && yardId != null
                && ShipyardInvestmentQuote.evaluate(state, ownerEntityId, systemId, yardId) != null;
    }
    @Override public GameState apply(GameState state) {
        if (state == null || ownerEntityId == null || systemId == null || yardId == null) return state;
        var quote = ShipyardInvestmentQuote.evaluate(state, ownerEntityId, systemId, yardId);
        return quote == null ? state : quote.construction().apply(state);
    }
    @Override public boolean belongsTo(GameState state, String ownerType, String ownerId) {
        if (ownerEntityId == null || !ownerEntityId.equals(ownerId)) return false;
        return "EMPIRE".equals(ownerType)
                ? state.empires().stream().anyMatch(empire -> ownerEntityId.equals(empire.id()))
                : "CORPORATION".equals(ownerType)
                && state.corporations().stream().anyMatch(corporation -> ownerEntityId.equals(corporation.id()));
    }
}
