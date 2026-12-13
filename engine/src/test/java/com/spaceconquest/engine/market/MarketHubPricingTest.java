package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdEmployment;
import com.spaceconquest.engine.economy.HouseholdEconomyProcessor;
import com.spaceconquest.engine.economy.HouseholdWellbeing;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.MarketOrder;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketHubPricingTest {
    @Test
    void defaultOwnerProfitMarginIsOneTenthOfTheFormerFivePercentBaseline() {
        assertEquals(0.005, MarketStockpilePolicy.defaultTransactionProfitMarginRate(), 1e-12);
    }

    @Test
    void positiveMarginAddsOwnerProfitToBuyerPrice() {
        CommercialHub hub = hub(0.05);

        assertEquals(105, MarketHubPricing.buyerPrice(hub, 100));
    }

    @Test
    void negativeMarginReducesBuyerPrice() {
        CommercialHub hub = hub(-0.20);

        assertEquals(80, MarketHubPricing.buyerPrice(hub, 100));
    }

    @Test
    void buyerMarginIsRetainedAsWorkingCapital() throws Exception {
        GameState base = householdMarket();
        var baseline = settle(base, 0);
        var subsidized = settle(base, -0.20);
        var profitable = settle(base, 0.15);

        assertTrue(subsidized.unsettledSalesCredits() < baseline.unsettledSalesCredits());
        assertTrue(profitable.unsettledSalesCredits() > baseline.unsettledSalesCredits());
    }

    private MarketAccount settle(GameState state, double margin) throws Exception {
        var hub = state.commercialHubs().getFirst().withTransactionProfitMarginRate(margin);
        var result = new HouseholdEconomyProcessor().process(state.withCommercialHubs(java.util.List.of(hub)),
                DataModelLoader.loadRaces());
        return result.marketAccounts().getFirst();
    }

    private GameState householdMarket() {
        var population = new Population("human", Map.of(25, 1_000L));
        var planet = new Planet("earth", "Earth", "", 1, 9.81, 0, 0, 1,
                "TERRESTRIAL", "BREATHABLE", true, 0.5, java.util.List.of(), java.util.List.of(), java.util.List.of(population));
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "Yellow", java.util.List.of(planet), java.util.List.of());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 10_000, 0,
                java.util.List.of("sol"), java.util.List.of(), Map.of(), java.util.List.of(), java.util.List.of());
        var household = new HouseholdAccount("earth", "sol", "owner", "human", "technician", 1_000,
                10_000, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0, HouseholdWellbeing.healthy(), HouseholdEmployment.none());
        var orders = Map.of(
                "food_matrix", new MarketOrder("food_matrix", 10_000, 0, 4, 0),
                "purified_water", new MarketOrder("purified_water", 10_000, 0, 1, 0),
                "fine_food", new MarketOrder("fine_food", 1_000, 0, 8, 0),
                "exclusive_food", new MarketOrder("exclusive_food", 1_000, 0, 24, 0),
                "consumer_goods", new MarketOrder("consumer_goods", 10_000, 0, 12, 0),
                "luxury_goods", new MarketOrder("luxury_goods", 1_000, 0, 24, 0));
        var hub = new CommercialHub("market", "earth", 0, 100_000, 22_000, 10, orders)
                .withTransactionProfitMarginRate(0);
        return GameState.builder().solarSystems(java.util.List.of(system)).empires(java.util.List.of(owner))
                .householdAccounts(java.util.List.of(household)).commercialHubs(java.util.List.of(hub))
                .marketAccounts(java.util.List.of(new MarketAccount("market", 0))).build();
    }

    private CommercialHub hub(double margin) {
        return new CommercialHub("hub", "earth", 0, 1_000, 0, 1, Map.of(), Map.of(),
                com.spaceconquest.engine.market.HubStockHistory.empty(), Map.of(), margin);
    }
}
