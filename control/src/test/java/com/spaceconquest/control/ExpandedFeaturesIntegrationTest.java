package com.spaceconquest.control;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SaveGame;
import com.spaceconquest.engine.SaveGameManager;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.engine.espionage.PirateBase;
import com.spaceconquest.engine.galaxy.FogOfWarState;
import com.spaceconquest.engine.industry.PowerGridState;
import com.spaceconquest.engine.macrostructure.SpaceElevator;
import com.spaceconquest.engine.industry.refinement.RefinementProcessor;
import com.spaceconquest.engine.industry.refinement.RefinementRecipe;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class ExpandedFeaturesIntegrationTest {

    @Test
    public void testExpandedMaterialsAndRefinementRecipes() throws IOException {
        List<Material> materials = DataModelLoader.loadMaterials();
        assertNotNull(materials);
        assertTrue(materials.size() >= 80, "Material library should feature at least 80 distinct materials");

        assertTrue(materials.stream().anyMatch(m -> m.id().equals("hyperdense_neutronium")));
        assertTrue(materials.stream().anyMatch(m -> m.id().equals("metamaterial_composites")));
        assertTrue(materials.stream().anyMatch(m -> m.id().equals("antimatter_containment_cell")));
        assertTrue(materials.stream().anyMatch(m -> m.id().equals("quantum_spin_glass")));
        assertTrue(materials.stream().anyMatch(m -> m.id().equals("stabilized_metallic_hydrogen")));
        assertTrue(materials.stream().anyMatch(m -> m.id().equals("monomolecular_wire")));
        assertTrue(materials.stream().anyMatch(m -> m.id().equals("crystalline_boron_nitride")));

        RefinementProcessor refinementProcessor = new RefinementProcessor();
        List<RefinementRecipe> recipes = refinementProcessor.getStandardRecipes();
        assertTrue(recipes.stream().anyMatch(r -> r.id().equals("synthesis_metamaterials")));
        assertTrue(recipes.stream().anyMatch(r -> r.id().equals("synthesis_antimatter_cells")));
        assertTrue(recipes.stream().anyMatch(r -> r.id().equals("synthesis_metallic_hydrogen")));
    }

    @Test
    public void testAutomatedTradeRouteSimulationLoop() throws Exception {
        SpaceConquestEngine engine = SpaceConquestEngine.fromSolScenario();
        var physical = new OrbitalRendezvousTest().world();

        CommercialHub originHub = new CommercialHub(
                "hub_earth", "owner-yard", 0.05, 500000.0, 6000.0, 15.0,
                Map.of("refined_iron", new MarketOrder("refined_iron", 5000.0, 2000.0, 10.0, 0.0))
        );

        CommercialHub destHub = new CommercialHub(
                "hub_mars", "enemy-yard", 0.05, 500000.0, 200.0, 15.0,
                Map.of("refined_iron", new MarketOrder("refined_iron", 200.0, 4000.0, 50.0, 0.8),
                        "hydrogen_gas", new MarketOrder("hydrogen_gas", 100000, 0, .01, 0),
                        "refined_uranium", new MarketOrder("refined_uranium", 100, 0, 1, 0))
        );

        Empire terran = new Empire(
                "owner", "Carrier", "human", "Individualist",
                1_000_000_000.0, 0.10, List.of("sol"), List.of(), Map.of(), physical.empires().getFirst().unlockedTechIds(), List.of()
        );

        TradeRoute route = new TradeRoute(
                "route_01", "Earth orbital iron", "owner",
                "hub_earth", "hub_mars", "refined_iron",
                1500.0, 1000.0, 20000.0, List.of("freighter_01"), 0.0, true
        );

        var blueprint = com.spaceconquest.engine.ship.ShipBlueprintFactory.evaluate(physical,
                new com.spaceconquest.engine.ship.ShipDesignSpecification("route_cargo", "Route cargo", "owner",
                        ShipRole.CARGO_TRANSPORT, "steel", physical.shipDesigns().getFirst().equippedModuleIds(), "steel", .5));
        assertTrue(blueprint.valid(), blueprint.errors().toString());
        ShipDesign design = blueprint.design();
        var template = physical.fleets().getFirst().ships().getFirst();
        Fleet freighter = new Fleet("route_fleet", "Route freighter",
                "owner", "sol", "", 0, 0, 0, false, "PASSIVE",
                List.of(new ShipInstance("freighter_01", design.id(),
                        "owner", 100, 0, template.currentFuelKg(), template.storedCargoKg()).withPowerState(template.powerState())),
                FleetLocation.at(FleetLocation.Site.docked("owner-yard")));

        GameState initialState = GameState.builder()
                .status("RUNNING")
                .solarSystems(physical.solarSystems())
                .orbitalStations(physical.orbitalStations().stream().map(station -> new com.spaceconquest.engine.macrostructure.OrbitalStation(
                        station.id(), station.name(), station.systemId(), station.planetOrbitId(), station.ownerEntityId(), station.ownershipType(),
                        station.totalSlots(), List.of(new com.spaceconquest.engine.macrostructure.StationModule(station.id() + "-control", "Control",
                        com.spaceconquest.engine.macrostructure.StationModule.TYPE_CONTROL, 1, 1000, 0, 0, Map.of(), "technician", 0, true)),
                        Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true).withParkingAltitudeKm(
                        station.id().equals("owner-yard") ? 500.0 : 1000.0)).toList())
                .empires(List.of(terran))
                .commercialHubs(List.of(originHub, destHub))
                .marketAccounts(List.of(new MarketAccount(originHub.id(), 0),
                        new MarketAccount(destHub.id(), 100_000)))
                .tradeRoutes(List.of(route))
                .shipDesigns(List.of(design))
                .fleets(List.of(freighter))
                .powerGrids(List.of(new PowerGridState("earth", 100.0, 0.0,
                        100.0, 0.0, 0.0, false)))
                .build();

        engine.applyGameState(initialState);
        engine.stepTurn();

        GameState stateAfterTurn = engine.getGameState();
        assertEquals(1, stateAfterTurn.tradeRoutes().size());
        TradeRoute updatedRoute = stateAfterTurn.tradeRoutes().getFirst();
        assertTrue(updatedRoute.onboardKg() > 0, updatedRoute.status());
        assertEquals(0.0, updatedRoute.totalVolumeMovedKg(), 0.001);
        // The market tick derives 160 kg/day demand from the buyer's current stockpile deficit.
        assertEquals(160.0, stateAfterTurn.fleets().getFirst().ships().getFirst()
                .storedCargoKg().get("refined_iron"), 0.001);

        CommercialHub updatedOrigin = stateAfterTurn.commercialHubs().stream()
                .filter(h -> h.id().equals("hub_earth")).findFirst().orElseThrow();
        assertEquals(4840.0, updatedOrigin.activeOrders().get("refined_iron").supplyKg(), 0.001);

        CommercialHub updatedDest = stateAfterTurn.commercialHubs().stream()
                .filter(h -> h.id().equals("hub_mars")).findFirst().orElseThrow();
        assertEquals(200.0, updatedDest.activeOrders().get("refined_iron").supplyKg(), 0.001);

        Empire updatedEmpire = stateAfterTurn.empires().stream()
                .filter(e -> e.id().equals("owner")).findFirst().orElseThrow();
        assertTrue(updatedEmpire.treasuryCredits() < 1_000_000_000.0);
        engine.applyGameState(stateAfterTurn.withTradeRoutes(List.of(updatedRoute.withActive(false))));
        for (int day = 0; day < 30 && engine.getGameState().tradeRoutes().getFirst().totalVolumeMovedKg() == 0; day++)
            engine.stepTurn();
        GameState delivered = engine.getGameState();
        assertEquals(160.0, delivered.tradeRoutes().getFirst().totalVolumeMovedKg(), 0.001,
                delivered.tradeRoutes().getFirst().status() + " / " + delivered.fleets().getFirst().location());
        assertEquals(360.0, delivered.commercialHubs().stream()
                .filter(hub -> "hub_mars".equals(hub.id())).findFirst().orElseThrow()
                .activeOrders().get("refined_iron").supplyKg(), 0.001);
    }

    @Test
    public void testFogOfWarSensorCoverageAndSaveGameRoundTrip(@TempDir Path tempDir) throws IOException {
        Empire terran = new Empire(
                "terran_confederation", "Terran Confederation", "human", "Individualist",
                100000.0, 0.10, List.of("sol"), List.of(), Map.of(), List.of(), List.of()
        );

        Planet earth = new Planet(
                "earth", "Earth", "Homeworld", 5.97e24, 1.0, 1.496e8, 0.0, 12742.0,
                "terrestrial", "Breathable", true, 0.71, List.of("iron_ore"), List.of(), List.of()
        );

        SolarSystem sol = new SolarSystem(
                "sol", "Sol", "Home System", 0.0, 0.0, 0.0, 1.989e30, 1392700.0, "#FFF500",
                List.of(earth), List.of()
        );

        Planet alphaPrime = new Planet(
                "ac_prime", "Alpha Centauri Prime", "Colony World", 4.0e24, 0.9, 1.2e8, 0.0, 11000.0,
                "terrestrial", "Breathable", true, 0.50, List.of("copper_ore"), List.of(), List.of()
        );

        SolarSystem alphaCentauri = new SolarSystem(
                "alpha_centauri", "Alpha Centauri", "Neighbor System", 4.3, 0.0, 0.0, 2.0e30, 1400000.0, "#FFCC00",
                List.of(alphaPrime), List.of()
        );

        ShipDesign expDesign = new ShipDesign(
                "design_exp", "Explorer", "terran_confederation", ShipRole.EXPLORER,
                "carbon_nanotubes", List.of("scanner_array_01"), "steel", 10.0, 50000.0, 10000.0,
                500.0, 10.0, 1000.0, 10000.0, true, false
        );

        Fleet expFleet = new Fleet(
                "fleet_exp", "Survey Fleet", "terran_confederation", "alpha_centauri", "",
                0.0, 0.0, 0.0, false, "PATROL",
                List.of(new ShipInstance("ship_01", "design_exp", "terran_confederation", 100.0, 100.0, 100.0, Map.of()))
        );

        PirateBase rogueBase = new PirateBase(
                "pirate_01", "shadow_syndicate_sol", "alpha_centauri", "asteroid_01",
                2500.0, 2, true
        );

        TradeRoute route = new TradeRoute(
                "route_01", "Interstellar Supply Line", "terran_confederation",
                "hub_earth", "hub_ac", "refined_iron",
                2000.0, 500.0, 50000.0, List.of("freighter_01"), 5000.0, true
        );

        SpaceConquestEngine engine = SpaceConquestEngine.fromSolScenario();
        GameState state = GameState.builder()
                .turn(5)
                .status("RUNNING")
                .solarSystems(List.of(sol, alphaCentauri))
                .empires(List.of(terran))
                .shipDesigns(List.of(expDesign))
                .fleets(List.of(expFleet))
                .pirateBases(List.of(rogueBase))
                .tradeRoutes(List.of(route))
                .fogOfWarStates(List.of(new FogOfWarState("terran_confederation", List.of("sol"), List.of("earth"), List.of(), List.of(), List.of())))
                .build();

        engine.applyGameState(state);
        engine.stepTurn();

        GameState simulatedState = engine.getGameState();
        assertFalse(simulatedState.fogOfWarStates().isEmpty());
        FogOfWarState terranFOW = simulatedState.fogOfWarStates().getFirst();
        assertTrue(terranFOW.isSystemExplored("sol"));
        assertTrue(terranFOW.isSystemExplored("alpha_centauri"));
        assertTrue(terranFOW.isPlanetScanned("earth"));
        assertTrue(terranFOW.isPlanetScanned("ac_prime"));
        assertTrue(terranFOW.discoveredPirateBaseIds().contains("pirate_01"));

        // Test File Save and Load roundtrip
        SaveGameManager saveMgr = new SaveGameManager(tempDir);
        Path savePath = saveMgr.save("test_save_full", simulatedState, 1, "Day 5 12:00");
        assertTrue(savePath.toFile().exists());

        SaveGame loadedSave = saveMgr.load(savePath.toFile());
        assertNotNull(loadedSave);
        assertEquals(SaveGame.CURRENT_VERSION, loadedSave.version());
        assertEquals(1, loadedSave.tradeRoutes().size());
        assertEquals("route_01", loadedSave.tradeRoutes().getFirst().id());
        assertEquals(1, loadedSave.fogOfWarStates().size());
        assertTrue(loadedSave.fogOfWarStates().getFirst().isSystemExplored("alpha_centauri"));

        // Test QuickSave and Delete
        Path qsPath = saveMgr.quickSave(simulatedState, 1, "Day 5");
        assertTrue(qsPath.toFile().exists());
        boolean deleted = saveMgr.deleteSave("test_save_full");
        assertTrue(deleted);
        assertFalse(savePath.toFile().exists());
    }
}
