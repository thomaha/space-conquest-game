package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.engine.market.MarketStockpilePolicy;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpeningMarketSeederCapitalizationTest {
    @Test
    void transfersConfiguredDefaultFromOwnerTreasury() {
        double seed = MarketStockpilePolicy.initialHubAccountCredits();
        GameState state = state(seed + 17);

        GameState opened = new OpeningMarketSeeder().align(state, List.of());

        assertEquals(seed, opened.marketAccounts().getFirst().unsettledSalesCredits(), 1e-9);
        assertEquals(17, opened.empires().getFirst().treasuryCredits(), 1e-9);
    }

    @Test
    void capsOpeningFundingAtAvailableOwnerTreasury() {
        GameState state = state(25);

        GameState opened = new OpeningMarketSeeder().align(state, List.of());

        assertEquals(25, opened.marketAccounts().getFirst().unsettledSalesCredits(), 1e-9);
        assertEquals(0, opened.empires().getFirst().treasuryCredits(), 1e-9);
    }

    @Test
    void openingFinishedGoodsMarketsStartAtTheirNormalBufferWithoutRefillDemand() {
        var engine = new SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT, 10, 20261213L);
        var state = engine.getGameState();
        var home = state.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow();
        var hub = state.commercialHubs().stream().filter(value -> home.id().equals(value.entityId()))
                .findFirst().orElseThrow();

        for (String material : List.of("consumer_goods", "fine_food", "exclusive_food")) {
            var order = hub.activeOrders().get(material);
            assertNotNull(order, material);
            assertTrue(order.supplyKg() + 10 >= MarketStockpilePolicy.targetStockKg(order),
                    material + " should start buffered at its mature target: supply="
                    + order.supplyKg() + ", demand=" + order.demandKg() + ", target="
                    + MarketStockpilePolicy.targetStockKg(order));
            assertEquals(0, order.shortcomingScore(), 1e-9, material + " should not inherit a startup shortage");
        }
    }

    @Test
    void matureHomeMarketsOpenAtTheirConfiguredRefillTargets() {
        var engine = new SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT, 10, 20261213L);
        var state = engine.getGameState();
        var home = state.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow();
        var hub = state.commercialHubs().stream().filter(value -> home.id().equals(value.entityId()))
                .findFirst().orElseThrow();
        for (var order : hub.activeOrders().values()) {
            assertTrue(order.supplyKg() + 10 >= MarketStockpilePolicy.targetStockKg(order),
                    order.resourceId() + " should open at its mature stock target: stock="
                            + order.supplyKg() + ", target=" + MarketStockpilePolicy.targetStockKg(order));
            assertEquals(0, order.shortcomingScore(), 1e-9,
                    order.resourceId() + " should not inherit an opening shortage");
        }
        for (String material : List.of("crude_steel", "pig_iron", "limestone", "machinery")) {
            var order = hub.activeOrders().get(material);
            assertNotNull(order, material);
            assertEquals(MarketStockpilePolicy.targetStockKg(order), order.supplyKg(), 10.0,
                    material + " should open at its mature stock target without surplus");
        }

        var machinery = hub.activeOrders().get("machinery");
        assertNotNull(machinery, "the machinery market must exist at game start");
        assertTrue(machinery.supplyKg() > 0, "mature industrial demand should not start with empty machinery stock");
    }

    @Test
    void openingPropyleneMarketHasReserveForThePolypropyleneSupplyChain() {
        var engine = new SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT, 10, 20261213L);
        var state = engine.getGameState();
        var home = state.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow();
        var hub = state.commercialHubs().stream().filter(value -> home.id().equals(value.entityId()))
                .findFirst().orElseThrow();
        var propylene = hub.activeOrders().get("propylene");

        assertNotNull(propylene, "propylene must have a local market order at game start");
        assertTrue(propylene.supplyKg() >= propylene.demandKg()
                        * StartingEconomySetup.load().liveChainReserveDays(),
                "propylene should start with the configured live-chain reserve: stock="
                        + propylene.supplyKg() + ", daily use=" + propylene.demandKg());
        assertEquals(0, propylene.shortcomingScore(), 1e-9,
                "propylene should not inherit an opening market shortage");
    }

    @Test
    void steamCrackerProducesPropyleneWithOpeningOperatingCash() {
        var engine = new SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT, 10, 20261213L);
        var initial = engine.getGameState();
        var home = initial.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow();
        var cracker = initial.industrialFacilities().stream().filter(facility -> home.id().equals(facility.planetId())
                && facility.applicationId().equals("petrochemical_steam_cracking")).findFirst().orElseThrow();

        for (int day = 1; day <= 3; day++) {
            engine.stepTurn();
            var state = engine.getGameState();
            var account = state.industryAccounts().stream()
                    .filter(value -> cracker.id().equals(value.facilityId())).findFirst().orElseThrow();

            assertTrue(account.paidWorkers() > 0,
                    "the cracker should staff order-backed work through startup day " + day
                            + "; workers=" + account.paidWorkers() + "/" + cracker.allocatedWorkers()
                            + ", cash=" + account.operatingCashCredits() + ", inputs=" + account.inputStockKg());
            assertTrue(account.producedKg().getOrDefault("propylene", 0.0) > 0,
                    "the cracker should produce propylene on startup day " + day);
            assertTrue(account.operatingCashCredits() > 0,
                    "the cracker should retain operating cash through startup day " + day);
        }
    }

    private GameState state(double treasury) {
        var empire = new Empire("owner", "Owner", "human", "Individualist", treasury, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var station = new OrbitalStation("station", "Station", "sol", "", "owner", "PUBLIC_STATE", 1,
                List.of(), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true);
        var hub = new CommercialHub("hub", "station", 0, 10_000, 0, 1, Map.of());
        return GameState.builder().empires(List.of(empire)).orbitalStations(List.of(station))
                .commercialHubs(List.of(hub)).build();
    }
}
