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
