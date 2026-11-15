package com.spaceconquest.control.command;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.market.MarketStockpilePolicy;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SetMarketHubProfitMarginCommandTest {
    @Test
    void ownerCanSetPositiveMarginWithoutMovingWorkingCapital() {
        GameState state = state();
        var command = new SetMarketHubProfitMarginCommand("owner", "hub", 0.15);

        assertTrue(command.validate(state));
        GameState updated = command.apply(state);

        assertEquals(0.15, updated.commercialHubs().getFirst().transactionProfitMarginRate());
        assertEquals(state.marketAccounts(), updated.marketAccounts());
        assertEquals(1_000, updated.empires().getFirst().treasuryCredits());
    }

    @Test
    void ownerCanChooseNegativeMarginToSubsidizeTrade() {
        GameState state = state();
        var command = new SetMarketHubProfitMarginCommand("owner", "hub", -0.20);

        assertTrue(command.validate(state));
        assertEquals(-0.20, command.apply(state).commercialHubs().getFirst().transactionProfitMarginRate());
    }

    @Test
    void rejectsUnauthorizedAndOutOfRangeMargins() {
        GameState state = state();
        var unauthorized = new SetMarketHubProfitMarginCommand("other", "hub", 0.1);
        var outOfRange = new SetMarketHubProfitMarginCommand("owner", "hub",
                MarketStockpilePolicy.maximumTransactionProfitMarginRate() + 0.01);

        assertFalse(unauthorized.validate(state));
        assertSame(state, unauthorized.apply(state));
        assertFalse(outOfRange.validate(state));
    }

    private GameState state() {
        var empire = new Empire("owner", "Owner", "human", "Individualist", 1_000, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var station = new OrbitalStation("station", "Station", "sol", "", "owner", "PUBLIC_STATE", 1,
                List.of(), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true);
        var hub = new CommercialHub("hub", "station", 0, 10_000, 0, 1, Map.of());
        return GameState.builder().empires(List.of(empire)).orbitalStations(List.of(station))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", 100))).build();
    }
}
