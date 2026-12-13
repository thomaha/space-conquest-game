package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.LocalTravel;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalFreightPolicyTest {
    @Test
    void defaultTriggerAndRestockWindowAreLoadedFromData() {
        var policy = OrbitalFreightPolicy.load();

        assertEquals(30, policy.triggerDays(), 1e-9);
        assertEquals(90, policy.targetStockDays(), 1e-9);
        assertEquals(7, policy.arrivalSafetyDays(), 1e-9);
    }

    @Test
    void travelTimeMovesTheTriggerEarlierButDoesNotCauseRepeatRuns() {
        var policy = OrbitalFreightPolicy.load();

        assertEquals(30, policy.effectiveTriggerDays(30, 10), 1e-9);
        assertEquals(47, policy.effectiveTriggerDays(30, 40), 1e-9);
        assertFalse(policy.shouldLaunch(48, 30, 40));
        assertTrue(policy.shouldLaunch(47, 30, 40));
        assertFalse(policy.shouldLaunch(60, 30, 10));
        assertTrue(policy.shouldLaunch(30, 30, 10));
    }

    @Test
    void freightOrderKeepsItsThresholdAndManifestAcrossPhaseChanges() {
        var order = OrbitalFreightOrder.resupply("empire", "shuttle", "station", "hub",
                true, 24, 120, OrbitalFreightOrder.Phase.MONITORING);
        var loaded = order.withManifest(java.util.Map.of("food", 50.0), "waiting for lift");
        var returned = loaded.loaded(loaded.cargoManifestKg()).returned();

        assertEquals(24, returned.triggerDays(), 1e-9);
        assertEquals(120, returned.targetDays(), 1e-9);
        assertTrue(returned.sourceSurfaceLaunch());
        assertEquals(OrbitalFreightOrder.Phase.MONITORING, returned.phase());
        assertTrue(returned.cargoManifestKg().isEmpty());
    }

    @Test
    void saveAndLoadRetainAnInProgressResupplyOrder() {
        var order = OrbitalFreightOrder.resupply("empire", "shuttle", "station", "hub",
                false, 30, 90, OrbitalFreightOrder.Phase.TO_DESTINATION)
                .loaded(java.util.Map.of("food", 80.0));
        var state = com.spaceconquest.engine.GameState.builder()
                .orbitalFreightOrders(java.util.List.of(order)).build();
        var save = com.spaceconquest.engine.SaveGame.fromGameState(state, "now", 1, "day 1");
        var loaded = save.toGameState(1, "ready");

        assertEquals(order, loaded.orbitalFreightOrders().getFirst());
    }

    @Test
    void shuttleFuelBudgetIncludesLoadedOutboundAndReturnLegs() {
        var design = new ShipDesign("design", "Shuttle", "empire", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_hydrolox_rocket"), "steel", 0,
                10_000, 10_000, 120_000, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("shuttle", design.id(), "empire", 100, 0, 0,
                Map.of("food_matrix", 25.0));
        var order = OrbitalFreightOrder.resupply("empire", ship.id(), "station", "hub",
                true, 30, 90, OrbitalFreightOrder.Phase.LOADING);
        var state = GameState.builder().commercialHubs(List.of(
                new CommercialHub("hub", "earth", 0, 10_000, 0, 10, Map.of()))).build();
        var designatedFreight = new HashMap<>(ship.storedCargoKg());
        designatedFreight.put("__planned_freight_mass__", 500.0);
        var loadedShip = ship.withCargo(designatedFreight);
        var origin = FleetLocation.Site.surface("earth");
        var destination = FleetLocation.Site.docked("station");
        double outbound = LocalTravel.requiredPropellantKg(state, design, loadedShip, origin, destination);
        double returning = LocalTravel.requiredPropellantKg(state, design, ship, destination, origin);
        double planned = OrbitalFreightOrderProcessor.roundTripPropellantKg(
                state, order, ship, design, 500.0);

        assertEquals((outbound + returning) * 1.10, planned, 1e-6);
        assertTrue(returning > 0, "The return leg must be included even when the shuttle unloads there.");
        assertTrue(planned > outbound * 1.10, "The shuttle must reserve return propellant as well as outbound fuel.");
        assertTrue(planned > OrbitalFreightOrderProcessor.roundTripPropellantKg(
                state, order, ship, design, 0), "The loaded outbound leg must account for freight mass.");
    }
}
