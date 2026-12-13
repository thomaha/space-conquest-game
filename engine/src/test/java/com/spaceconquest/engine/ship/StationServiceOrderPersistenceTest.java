package com.spaceconquest.engine.ship;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SaveGame;
import com.spaceconquest.engine.macrostructure.StationModule;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StationServiceOrderPersistenceTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test void interruptedPartialServiceProgressSurvivesSaveLoadAndResume() throws Exception {
        var order = new StationServiceOrder("service-1", "owner", "station", "station", "ship",
                StationServiceOrder.ServiceType.MARKET_REFUEL, null, 1000, 450,
                Map.of("water", 100.0, "food_matrix", 50.0), Map.of("water", 40.0),
                2.5, 1.25, 0, StationServiceOrder.Phase.TRANSFERRING, true,
                "Station power outage", 17).assignedTo("hangar-2");
        var state = GameState.builder().turn(17).stationServiceOrders(List.of(order)).build();

        var save = MAPPER.readValue(MAPPER.writeValueAsBytes(
                SaveGame.fromGameState(state, "now", 1, "day 17")), SaveGame.class);
        var restored = save.toGameState(state.turn(), state.status());
        var loadedOrder = restored.stationServiceOrders().getFirst();

        assertEquals(order, loadedOrder);
        assertEquals(550, loadedOrder.remainingPropellantKg());
        assertEquals(Map.of("water", 60.0, "food_matrix", 50.0), loadedOrder.remainingMaterialsKg());
        assertTrue(loadedOrder.paused());
        assertEquals("hangar-2", loadedOrder.berthModuleId());
        assertFalse(loadedOrder.resumed().paused());
        assertEquals(450, loadedOrder.resumed().transferredPropellantKg());
        assertEquals(40, loadedOrder.resumed().transferredMaterialsKg().get("water"));
    }

    @Test void stationServiceOrderRejectsTransferredAmountsAboveTheRequest() {
        assertThrows(IllegalArgumentException.class, () -> new StationServiceOrder("service-1", "owner",
                "station", "station", "ship", StationServiceOrder.ServiceType.MARKET_REFUEL, null, 100, 101, Map.of(), Map.of(), 0, 0, 0,
                StationServiceOrder.Phase.TRANSFERRING, false, "", 0));
        assertThrows(IllegalArgumentException.class, () -> new StationServiceOrder("service-2", "owner",
                "station", "station", "ship", StationServiceOrder.ServiceType.SUPPLY_RESTOCK, null, 0, 0, Map.of("water", 1.0), Map.of("water", 2.0), 0, 0, 0,
                StationServiceOrder.Phase.TRANSFERRING, false, "", 0));
    }

    @Test void serviceProgressCannotRegressOrAdvanceWhilePaused() {
        var order = new StationServiceOrder("service-1", "owner", "station", "station", "ship",
                StationServiceOrder.ServiceType.MARKET_REFUEL, null, 100, 40,
                Map.of("water", 10.0), Map.of("water", 5.0), 1, 2, 0,
                StationServiceOrder.Phase.TRANSFERRING, false, "", 0);

        assertThrows(IllegalArgumentException.class, () -> order.withProgress(39,
                Map.of("water", 5.0), 1, 2, 0, StationServiceOrder.Phase.TRANSFERRING));
        assertThrows(IllegalArgumentException.class, () -> order.withProgress(40,
                Map.of("water", 4.0), 1, 2, 0, StationServiceOrder.Phase.TRANSFERRING));
        assertThrows(IllegalStateException.class, () -> order.paused("No berth")
                .withProgress(40, Map.of("water", 5.0), 1, 2, 0,
                        StationServiceOrder.Phase.TRANSFERRING));
    }

    @Test void gameStateRejectsConflictingOrdersForOneShip() {
        var first = new StationServiceOrder("service-1", "owner", "station-1", "station-1", "ship",
                StationServiceOrder.ServiceType.MARKET_REFUEL, null, 1, 0,
                Map.of(), Map.of(), 0, 0, 0, StationServiceOrder.Phase.QUEUED, false, "", 0);
        var second = new StationServiceOrder("service-2", "owner", "station-2", "station-2", "ship",
                StationServiceOrder.ServiceType.MARKET_REFUEL, null, 1, 0,
                Map.of(), Map.of(), 0, 0, 0, StationServiceOrder.Phase.QUEUED, false, "", 0);

        assertThrows(IllegalArgumentException.class, () -> GameState.builder()
                .stationServiceOrders(List.of(first, second)).build());
    }

    @Test void serviceOrderPhaseCannotClaimWorkFromAFuturePhase() {
        assertThrows(IllegalArgumentException.class, () -> new StationServiceOrder("service-1", "owner",
                "station", "station", "ship", StationServiceOrder.ServiceType.MARKET_REFUEL, null, 100, 10, Map.of(), Map.of(), 1, 0, 0,
                StationServiceOrder.Phase.DOCKING, false, "", 0));
        assertThrows(IllegalArgumentException.class, () -> new StationServiceOrder("service-2", "owner",
                "station", "station", "ship", StationServiceOrder.ServiceType.MARKET_REFUEL, null, 1, 0, Map.of(), Map.of(), 1, 0, 1,
                StationServiceOrder.Phase.TRANSFERRING, false, "", 0));
    }

    @Test void stationTransferRatesComeFromTheMatchingModuleTemplate() {
        var port = ShipyardTechnology.stationModuleTemplate("starter_docking_port").module();
        var hangar = ShipyardTechnology.stationModuleTemplate("small_cargo_hangar").module();

        assertEquals(0, ShipyardTechnology.stationServiceRates(port).fuelTransferKgPerHour());
        assertTrue(ShipyardTechnology.stationServiceRates(port).cargoTransferKgPerHour() > 0);
        assertTrue(ShipyardTechnology.stationServiceRates(hangar).fuelTransferKgPerHour() > 0);
        assertTrue(ShipyardTechnology.stationServiceRates(hangar).cargoTransferKgPerHour()
                > ShipyardTechnology.stationServiceRates(port).cargoTransferKgPerHour());
    }

    @Test void installedServiceRatesSurviveModuleUpdatesAndSaveSerialization() throws Exception {
        var template = ShipyardTechnology.stationModuleTemplate("small_cargo_hangar");
        StationModule installed = template.module().withId("installed-hangar");
        var expected = template.serviceRates();
        var changed = installed.withPayroll(2, 12).withShipBerthCapacitySlots(31);
        var restored = MAPPER.readValue(MAPPER.writeValueAsBytes(changed), StationModule.class);

        assertEquals(expected, changed.serviceRates());
        assertEquals(expected, restored.serviceRates());
        assertEquals(expected.fuelTransferKgPerHour(), ShipyardTechnology.stationServiceRates(restored).fuelTransferKgPerHour());
    }
}
