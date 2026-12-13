package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SaveGame;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TradeRouteCarrierLossTest {
    @Test
    void wreckRecoveryReducesThePaidClaimWithoutRecordingASaleOrRefund() {
        var route = new TradeRoute("route", "Freight", "owner", "source", "destination", "steel", 10,
                0, 100, List.of("destroyed-carrier"), 0, false, TradeRoute.LOST, 10,
                100, 0, 0, false, "lost", Map.of("steel", new TradeCargo(10, 100)));

        TradeRoute partial = route.withWreckRecovery(0.25, 0.8, false);

        assertEquals(TradeRoute.RECOVERING, partial.phase());
        assertFalse(partial.carrierCommitted());
        assertEquals(6, partial.onboardKg(), 1e-9);
        assertEquals(60, partial.onboardCostCredits(), 1e-9);
        assertEquals(0, partial.totalVolumeMovedKg(), 1e-9);
        assertEquals(0, partial.cumulativeOperatingResultCredits(), 1e-9);
        assertTrue(partial.status().contains("No sale or refund"));
    }

    @Test
    void clearingTheWreckClosesUnrecoverableRemainderAsLost() {
        var route = new TradeRoute("route", "Freight", "owner", "source", "destination", "steel", 10,
                0, 100, List.of("destroyed-carrier"), 0, false, TradeRoute.LOST, 10,
                100, 0, 0, false, "lost", Map.of("steel", new TradeCargo(10, 100)));

        TradeRoute settled = route.withWreckRecovery(0.25, 0.8, true);

        assertEquals(TradeRoute.RECOVERED, settled.phase());
        assertFalse(settled.carrierCommitted());
        assertEquals(0, settled.onboardKg(), 1e-9);
        assertTrue(settled.cargoManifest().isEmpty());
        assertTrue(settled.status().contains("unrecovered freight was lost"));
        assertTrue(settled.status().contains("No sale or refund"));
    }

    @Test
    void recoveryPhasesAndRemainingPaidCargoSurviveCurrentFormatSaveReload() throws Exception {
        var route = new TradeRoute("partial", "Partial freight", "owner", "source", "destination", "steel", 10,
                0, 100, List.of("destroyed-carrier"), 0, false, TradeRoute.LOST, 10,
                100, 0, 0, false, "lost", Map.of("steel", new TradeCargo(10, 100)))
                .withWreckRecovery(0.25, 0.8, false);
        var completed = new TradeRoute("complete", "Recovered freight", "owner", "source", "destination", "water", 10,
                0, 100, List.of("destroyed-carrier"), 0, false, TradeRoute.LOST, 20,
                50, 0, 0, false, "lost", Map.of("water", new TradeCargo(20, 50)))
                .withWreckRecovery(0.5, 0.8, true);
        var state = GameState.builder().tradeRoutes(List.of(route, completed)).build();
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var saved = SaveGame.fromGameState(state, "now", 1, "now");

        GameState restored = mapper.readValue(mapper.writeValueAsString(saved), SaveGame.class)
                .toGameState(1, "RUNNING");

        assertEquals(TradeRoute.RECOVERING, restored.tradeRoutes().get(0).phase());
        assertEquals(6, restored.tradeRoutes().get(0).cargoManifest().get("steel").massKg(), 1e-9);
        assertEquals(60, restored.tradeRoutes().get(0).cargoManifest().get("steel").costCredits(), 1e-9);
        assertEquals(TradeRoute.RECOVERED, restored.tradeRoutes().get(1).phase());
        assertTrue(restored.tradeRoutes().get(1).cargoManifest().isEmpty());
    }

    @Test
    void missingCarrierStopsRouteAndRetainsUnresolvedFreightClaim() {
        var route = new TradeRoute("route", "Freight", "owner", "source", "destination", "steel", 10,
                0, 100, List.of("destroyed-carrier"), 0, true, TradeRoute.DELIVERING, 10,
                100, 0, 0, false, "", Map.of("steel", new TradeCargo(10, 100)));
        var state = GameState.builder().tradeRoutes(List.of(route)).build();

        var result = new LogisticsProcessor().processTradeRoutes(state).state();

        var retained = result.tradeRoutes().getFirst();
        assertFalse(retained.isActive());
        assertEquals(TradeRoute.LOST, retained.phase());
        assertEquals(10, retained.onboardKg());
        assertEquals(new TradeCargo(10, 100), retained.cargoManifest().get("steel"));
        assertTrue(retained.status().contains("unresolved shipment"));
    }

    @Test
    void lostCarrierReleasesItsPrepaidReturnSupplyReservation() {
        var reservation = new FacilitySupplyReservation(20, 25, 100, 10);
        var route = new TradeRoute("route", "Freight", "owner", "source", "destination", "steel", 10,
                0, 100, List.of("destroyed-carrier"), 0, true, TradeRoute.DELIVERING, 10,
                100, 0, 0, false, "", Map.of("steel", new TradeCargo(10, 100)))
                .withSupplyReservation(reservation);

        TradeRoute lost = route.withLostCarrier();

        assertEquals(TradeRoute.LOST, lost.phase());
        assertEquals(10, lost.onboardKg(), 1e-9);
        assertNull(lost.supplyReservation());
    }

    @Test
    void returnFuelPlanningIgnoresHistoricalRoutesForTheSameShip() {
        var historical = new TradeRoute("historical", "Old freight", "owner", "source", "destination", "steel", 10,
                0, 100, List.of("carrier"), 0, false, TradeRoute.LOST, 10,
                100, 0, 0, false, "lost", Map.of("steel", new TradeCargo(10, 100)))
                .withWreckRecovery(0.5, 0.8, false);
        var completed = historical.withWreckRecovery(0.5, 0.8, true);
        var current = new TradeRoute("current", "Current freight", "owner", "source", "destination", "water", 10,
                0, 100, List.of("carrier"), 0, false, TradeRoute.LOADING, 0,
                0, 0, 0, false, "", Map.of());
        var state = GameState.builder().tradeRoutes(List.of(historical, completed, current)).build();

        TradeRoute selected = TradeReturnFuel.routeForReturnPlanning(state, "carrier");

        assertEquals("current", selected.id());
    }
}
