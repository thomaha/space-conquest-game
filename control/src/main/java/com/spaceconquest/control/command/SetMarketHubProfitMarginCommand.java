package com.spaceconquest.control.command;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.MarketHubOwner;
import com.spaceconquest.engine.market.MarketStockpilePolicy;

/** Sets the owner-controlled margin retained in a local market account. */
public record SetMarketHubProfitMarginCommand(String empireId, String hubId, double marginRate)
        implements GameCommand {
    @Override
    public boolean validate(GameState state) {
        if (state == null || empireId == null || hubId == null || !Double.isFinite(marginRate)
                || marginRate < MarketStockpilePolicy.minimumTransactionProfitMarginRate()
                || marginRate > MarketStockpilePolicy.maximumTransactionProfitMarginRate()) return false;
        CommercialHub hub = state.commercialHubs().stream()
                .filter(value -> hubId.equals(value.id())).findFirst().orElse(null);
        if (hub == null) return false;
        var owner = MarketHubOwner.resolve(state, hub).orElse(null);
        return owner != null && empireId.equals(owner.empireId());
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        return state.withCommercialHubs(state.commercialHubs().stream()
                .map(hub -> hubId.equals(hub.id()) ? hub.withTransactionProfitMarginRate(marginRate) : hub)
                .toList());
    }
}
