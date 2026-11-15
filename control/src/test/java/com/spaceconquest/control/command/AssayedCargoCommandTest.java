package com.spaceconquest.control.command;

import com.fasterxml.jackson.databind.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.ship.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AssayedCargoCommandTest {
    @Test void physicalWaterCargoSaleReplenishesTheOrbitalStationMarket() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var control = new com.spaceconquest.engine.macrostructure.StationModule("control", "Control",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_CONTROL, 1, 1000, 0, 0,
                Map.of(), "technician", 0, true);
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Orbital station", "sol",
                "earth", "owner", com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                40, List.of(control), Map.of(), 0, 0, 0, 0, 100, 100,
                "steel", 1, true, List.of(), null, null, OreInventory.empty(), Map.of());
        var hub = new CommercialHub("station_market", station.id(), 0, 10_000, 0, 10,
                Map.of("purified_water", new MarketOrder("purified_water", 0, 120, 2.12, 1)));
        var design = new ShipDesign("design", "Water freighter", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 2000, 100, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("ship", design.id(), "owner", 100, 0, 0,
                Map.of("purified_water", 1000.0));
        var fleet = new Fleet("fleet", "Water freighter", "owner", "sol", "", 0, 0,
                0, false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.docked(station.id())));
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .orbitalStations(List.of(station)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount(hub.id(), 10_000)))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).build();

        var delivery = new SellShipCargoCommand(owner.id(), ship.id(), hub.id(), "purified_water", 1000);
        assertTrue(delivery.validate(state));
        state = delivery.apply(state);

        var received = state.commercialHubs().getFirst();
        assertEquals(1000, received.activeOrders().get("purified_water").supplyKg(), 1e-9);
        assertEquals(1000, received.currentStoredWeightKg(), 1e-9);
        assertEquals(0, state.fleets().getFirst().ships().getFirst().storedCargoKg().getOrDefault("purified_water", 0.0), 1e-9);
    }

    @Test void paidLoadingTransitReloadAndPartialSalesPreserveGradeAndMoney() throws Exception {
        var rich = new OreAssay(Map.of("Cu", 25.0, "Fe", 25.0, "O", 50.0));
        var lot = new OreInventory(List.of(new OreLot("copper_ore", "offworld-vein", 1000, rich)));
        var source = new CommercialHub("source", "earth", 0, 100000, 1000, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 1000, 0, 50, 0, lot)));
        var target = new CommercialHub("target", "mars", 0, 100000, 0, 10,
                Map.of("copper_ore", new MarketOrder("copper_ore", 0, 1000, 2, 0)));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var design = new ShipDesign("design", "Freighter", "owner", ShipRole.CARGO_TRANSPORT, "steel", List.of(),
                "steel", 0, 10000, 1000, 0, 1, 0, 0, true, false);
        var fleet = new Fleet("fleet", "Fleet", "owner", "sol", "", 0, 0, 0, false, "PASSIVE",
                List.of(new ShipInstance("ship", "design", "owner", 100, 0, 0, Map.of())),
                FleetLocation.at(FleetLocation.Site.surface("earth")));
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).commercialHubs(List.of(source, target))
                .marketAccounts(List.of(new MarketAccount("source", 0), new MarketAccount("target", 100000))).build();
        var load = new LoadSurfaceCargoCommand("ship", "earth", "copper_ore", 200);
        assertTrue(load.validate(state));
        state = load.apply(state);
        assertEquals(990000, state.empires().getFirst().treasuryCredits(), 1e-8);
        assertEquals(.25, ship(state).oreInventory().assay("copper_ore", 200).fraction("Cu"), 1e-12);
        var origin = state.commercialHubs().stream().filter(h -> h.id().equals("source")).findFirst().orElseThrow().activeOrders().get("copper_ore");
        assertEquals(800, origin.supplyKg(), 1e-9);
        assertEquals(200, origin.oreInventory().elementsKg("copper_ore", 800).get("Cu"), 1e-9);
        assertFalse(new SellShipCargoCommand("owner", "ship", "target", "copper_ore", 100).validate(state));
        state = state.withFleets(List.of(state.fleets().getFirst().withLocation(FleetLocation.at(FleetLocation.Site.surface("mars")))));
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        state = mapper.readValue(mapper.writeValueAsBytes(state), GameState.class);
        var sell = new SellShipCargoCommand("owner", "ship", "target", "copper_ore", 100);
        assertTrue(sell.validate(state));
        state = sell.apply(state);
        assertEquals(994000, state.empires().getFirst().treasuryCredits(), 1e-8);
        assertEquals(25, ship(state).oreInventory().elementsKg("copper_ore", 100).get("Cu"), 1e-9);
        var received = state.commercialHubs().stream().filter(h -> h.id().equals("target")).findFirst().orElseThrow().activeOrders().get("copper_ore");
        assertEquals(25, received.oreInventory().elementsKg("copper_ore", received.supplyKg()).get("Cu"), 1e-9);
        assertEquals(50, received.pricePerKg(), 1e-9);
        assertEquals(1100000, state.empires().getFirst().treasuryCredits()
                + state.marketAccounts().stream().mapToDouble(MarketAccount::unsettledSalesCredits).sum(), 1e-8);
    }
    private ShipInstance ship(GameState state) { return state.fleets().getFirst().ships().getFirst(); }
}
