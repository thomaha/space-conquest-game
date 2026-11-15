package com.spaceconquest.control.command;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SetMarketHubCapitalCommandTest {
    @Test
    void increasingCapitalTransfersCreditsFromEmpireTreasury() {
        GameState state = state(1_000, 100);
        var command = new SetMarketHubCapitalCommand("owner", "hub", 250);

        assertTrue(command.validate(state));
        GameState updated = command.apply(state);

        assertEquals(850, updated.empires().getFirst().treasuryCredits());
        assertEquals(250, updated.marketAccounts().getFirst().unsettledSalesCredits());
    }

    @Test
    void withdrawingCapitalReturnsCreditsToEmpireTreasury() {
        GameState state = state(1_000, 100);
        var command = new SetMarketHubCapitalCommand("owner", "hub", 40);

        GameState updated = command.apply(state);

        assertEquals(1_060, updated.empires().getFirst().treasuryCredits());
        assertEquals(40, updated.marketAccounts().getFirst().unsettledSalesCredits());
    }

    @Test
    void rejectsAnUnaffordableIncreaseWithoutChangingEitherBalance() {
        GameState state = state(50, 100);
        var command = new SetMarketHubCapitalCommand("owner", "hub", 200);

        assertFalse(command.validate(state));
        assertSame(state, command.apply(state));
        assertEquals(50, state.empires().getFirst().treasuryCredits());
        assertEquals(100, state.marketAccounts().getFirst().unsettledSalesCredits());
    }

    @Test
    void rejectsFundingChangesByANonOwner() {
        GameState state = state(1_000, 100);
        var command = new SetMarketHubCapitalCommand("other", "hub", 250);

        assertFalse(command.validate(state));
        assertSame(state, command.apply(state));
    }

    private GameState state(double treasury, double hubFunds) {
        var empire = new Empire("owner", "Owner", "human", "Individualist", treasury, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var station = new OrbitalStation("station", "Station", "sol", "", "owner", "PUBLIC_STATE", 1,
                List.of(), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true);
        var hub = new CommercialHub("hub", "station", 0, 10_000, 0, 1, Map.of());
        return GameState.builder().empires(List.of(empire)).orbitalStations(List.of(station))
                .commercialHubs(List.of(hub)).marketAccounts(List.of(new MarketAccount("hub", hubFunds))).build();
    }
}
