package com.spaceconquest.control.command;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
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
        assertEquals(250, updated.marketAccounts().getFirst().targetOperatingCapitalCredits());
    }

    @Test
    void withdrawingCapitalReturnsCreditsToEmpireTreasury() {
        GameState state = state(1_000, 100);
        var command = new SetMarketHubCapitalCommand("owner", "hub", 40);

        GameState updated = command.apply(state);

        assertEquals(1_060, updated.empires().getFirst().treasuryCredits());
        assertEquals(40, updated.marketAccounts().getFirst().unsettledSalesCredits());
        assertEquals(40, updated.marketAccounts().getFirst().targetOperatingCapitalCredits());
    }

    @Test
    void changingTheCapitalTargetPreservesOutstandingDemandCreditDebt() {
        GameState state = state(1_000, 100).withMarketAccounts(List.of(new MarketAccount("hub", 100, 25)));

        GameState updated = new SetMarketHubCapitalCommand("owner", "hub", 150).apply(state);

        assertEquals(150, updated.marketAccounts().getFirst().unsettledSalesCredits());
        assertEquals(150, updated.marketAccounts().getFirst().targetOperatingCapitalCredits());
        assertEquals(25, updated.marketAccounts().getFirst().demandBackedCreditDebtCredits());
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

    @Test
    void confirmsLoanAndMovesTheProceedsDirectlyIntoHubCapital() {
        GameState initial = state(50, 100);
        var lender = new Empire("lender", "Lender", "human", "Individualist", 1_000, 0,
                List.of(), List.of(), Map.of(), List.of(), List.of());
        initial = initial.withEmpires(List.of(initial.empires().getFirst(), lender));
        var purchase = new SetMarketHubCapitalCommand("owner", "hub", 250);

        assertFalse(purchase.validate(initial));
        assertTrue(purchase.belongsTo(initial, "EMPIRE", "owner"));
        var principal = InvestmentOrderPurchaseQuote.totalCost(initial, "EMPIRE", "owner", purchase);
        assertTrue(principal.isPresent());
        assertEquals(150, principal.getAsDouble());
        var offers = InvestmentLoanOffers.forPurchase(initial, "EMPIRE", "owner",
                "market_hub_capitalization", principal.getAsDouble(), purchase);
        assertEquals(1, offers.size());
        assertTrue(offers.getFirst().command().validate(initial));

        GameState financed = offers.getFirst().command().apply(initial);

        assertEquals(50, financed.empires().stream().filter(empire -> "owner".equals(empire.id()))
                .findFirst().orElseThrow().treasuryCredits());
        assertEquals(850, financed.empires().stream().filter(empire -> "lender".equals(empire.id()))
                .findFirst().orElseThrow().treasuryCredits());
        assertEquals(250, financed.marketAccounts().getFirst().unsettledSalesCredits());
        assertEquals(1, financed.financialDebtLedger().instruments().size());
    }

    @Test
    void corporationOwnedHubCanUseItsOwnBorrowerAccount() {
        GameState initial = state(50, 100);
        var parent = initial.empires().getFirst();
        var lender = new Empire("lender", "Lender", "human", "Individualist", 1_000, 0,
                List.of(), List.of(), Map.of(), List.of(), List.of());
        var corporation = new Corporation("corp", "Company", parent.id(), "station", "LOGISTICS",
                0, List.of(), List.of(), List.of());
        var station = new OrbitalStation("station", "Station", "sol", "", "corp", "PUBLIC_STATE", 1,
                List.of(), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true);
        var hub = new CommercialHub("hub", "station", 0, 10_000, 0, 1, Map.of());
        initial = initial.withEmpires(List.of(parent, lender)).toBuilder().corporations(List.of(corporation))
                .orbitalStations(List.of(station)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount("hub", 100))).build();
        var purchase = new SetMarketHubCapitalCommand(parent.id(), "hub", 250);

        assertTrue(purchase.belongsTo(initial, "CORPORATION", "corp"));
        var principal = InvestmentOrderPurchaseQuote.totalCost(initial, "CORPORATION", "corp", purchase);
        assertTrue(principal.isPresent());
        var offers = InvestmentLoanOffers.forPurchase(initial, "CORPORATION", "corp",
                "market_hub_capitalization", principal.getAsDouble(), purchase);
        assertEquals(1, offers.size());
        var financed = offers.getFirst().command().apply(initial);

        assertEquals(0, financed.corporations().getFirst().liquidCapitalReserves());
        assertEquals(850, financed.empires().stream().filter(empire -> "lender".equals(empire.id()))
                .findFirst().orElseThrow().treasuryCredits());
        assertEquals(250, financed.marketAccounts().getFirst().unsettledSalesCredits());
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
