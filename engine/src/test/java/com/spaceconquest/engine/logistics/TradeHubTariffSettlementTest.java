package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.IndustryMarketProcessor;
import com.spaceconquest.engine.market.MarketHubPricing;
import com.spaceconquest.engine.ship.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TradeHubTariffSettlementTest {
    @Test
    void destinationMarginIsIncludedInTariffAndTariffGoesToGoverningEmpire() {
        var seller = empire("seller", 1_000, List.of());
        var government = empire("government", 5_000, List.of("sol"));
        var planet = new Planet("earth", "Earth", "", 1, 9.81, 0, 0, 1,
                "TERRESTRIAL", "BREATHABLE", true, .5, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1,
                "Yellow", List.of(planet), List.of());
        var order = new MarketOrder("purified_water", 0, 100, 8, 1);
        var hub = new CommercialHub("destination", "earth", .05, 1_000, 0, 10,
                Map.of("purified_water", order)).withTransactionProfitMarginRate(.10);
        var design = new ShipDesign("cargo-design", "Cargo ship", "seller", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 1_000, 1_000, 0, 0, 0, 0, 0, true, false);
        var ship = new ShipInstance("ship", design.id(), "seller", 100, 0, 0,
                Map.of("purified_water", 100.0), 0, "", ShipInstance.MODE_CONSCIOUS, ShipPowerState.empty());
        var fleet = new Fleet("fleet", "Freighter", "seller", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.surface("earth")));
        var route = new TradeRoute("route", "Delivery", "seller", "origin", "destination",
                "purified_water", 100, 0, 1_000, List.of("ship"), 0, true, TradeRoute.DELIVERING,
                100, 0, 0, 0, false, "", Map.of("purified_water", new TradeCargo(100, 0)));
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(seller, government))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount("destination", 10_000))).tradeRoutes(List.of(route)).build();

        double postedBid = com.spaceconquest.engine.market.OrePricing.bidPrice(hub, "purified_water",
                com.spaceconquest.engine.industry.OreAssay.standard("purified_water"));
        double sale = postedBid * IndustryMarketProcessor.WHOLESALE_SHARE * 100;
        double tariff = MarketHubPricing.buyerPrice(hub, postedBid) * 100 * hub.transactionTariffRate();
        var delivered = new LogisticsProcessor().processTradeRoutes(state).state();

        assertEquals(1_000 + sale - tariff, balance(delivered, "seller"), 1e-6);
        assertEquals(5_000 + tariff, balance(delivered, "government"), 1e-6);
        assertEquals(10_000 - sale, delivered.marketAccounts().getFirst().unsettledSalesCredits(), 1e-6);
    }

    private Empire empire(String id, double credits, List<String> systems) {
        return new Empire(id, id, "human", "Individualist", credits, 0,
                systems, List.of(), Map.of(), List.of(), List.of());
    }

    private double balance(GameState state, String id) {
        return state.empires().stream().filter(empire -> empire.id().equals(id))
                .mapToDouble(Empire::treasuryCredits).findFirst().orElseThrow();
    }
}
