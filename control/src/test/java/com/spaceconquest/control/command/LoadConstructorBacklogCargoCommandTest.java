package com.spaceconquest.control.command;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.ship.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LoadConstructorBacklogCargoCommandTest {
    @Test void movesBackloggedOreToLocalFreighterAndRetainsItsAssay() {
        var assay = new OreAssay(Map.of("Ni", 75.0, "Fe", 25.0));
        var ore = new OreInventory(List.of(new OreLot("nickel_ore", "belt-vein", 50, assay)));
        var project = new ConstructionDeploymentProject("project", "", "sol", "belt",
                ConstructionDeploymentProject.TYPE_ASTEROID_MINING_BASE, 1, 1, "owner", Map.of(), Map.of(),
                "Mining base", "PRIVATE", null, null, 0, "steel", 0, 0, true)
                .withDeliveryState(true, Map.of("nickel_ore", 50.0), Map.of("steel_scrap", 20.0), ore);
        var ship = new ShipInstance("freighter", "design", "owner", 100, 0, 0, Map.of());
        var fleet = new Fleet("fleet", "Freighter", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var design = new ShipDesign("design", "Cargo ship", "owner", ShipRole.CARGO_TRANSPORT, "steel",
                List.of(), "steel", 0, 100, 1000, 0, 0, 1, 0, 0, true, false);
        var belt = new AsteroidBelt("belt", "Outer belt", "", List.of("nickel_ore"), List.of(), 50_000.0);
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt));
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(new Empire("owner",
                        "Owner", "human", "Individualist", 0, 0, List.of("sol"), List.of(), Map.of(), List.of(), List.of())))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).constructionProjects(List.of(project)).build();
        var command = new LoadConstructorBacklogCargoCommand("owner", "project", "freighter", "nickel_ore",
                LoadConstructorBacklogCargoCommand.StockKind.USABLE, 20);

        assertTrue(command.validate(state));
        GameState loaded = command.apply(state);

        var loadedShip = loaded.fleets().getFirst().ships().getFirst();
        var remainingProject = loaded.constructionProjects().getFirst();
        assertEquals(20.0, loadedShip.storedCargoKg().get("nickel_ore"), 1e-9);
        assertEquals(20.0, loadedShip.oreInventory().massKg("nickel_ore"), 1e-9);
        assertEquals(75.0, loadedShip.oreInventory().assay("nickel_ore", 20).massPercent().get("Ni"), 1e-9);
        assertEquals(30.0, remainingProject.stagedMaterialsKg().get("nickel_ore"), 1e-9);
        assertEquals(20.0, remainingProject.recyclableMaterialsKg().get("steel_scrap"), 1e-9);
        assertEquals(30.0, remainingProject.recoveredOreInventory().massKg("nickel_ore"), 1e-9);
    }

    @Test void independentFreighterCanCollectBackloggedMaterials() {
        var project = new ConstructionDeploymentProject("project", "", "sol", "belt",
                ConstructionDeploymentProject.TYPE_ASTEROID_MINING_BASE, 1, 1, "owner", Map.of(), Map.of(),
                "Mining base", "PRIVATE", null, null, 0, "steel", 0, 0, true)
                .withDeliveryState(true, Map.of("steel", 50.0), Map.of(), OreInventory.empty());
        var ship = new ShipInstance("solo", "design", "owner", 100, 0, 0, Map.of());
        var independent = new IndependentShip(ship, "sol", 0, 0,
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")), "ALL");
        var design = new ShipDesign("design", "Independent cargo ship", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 100, 1000, 0, 0, 1, 0, 0, true, false);
        var belt = new AsteroidBelt("belt", "Outer belt", "", List.of(), List.of(), 50_000.0);
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0, List.of("sol"),
                List.of(), Map.of(), List.of(), List.of());
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(owner))
                .shipDesigns(List.of(design)).independentShips(List.of(independent))
                .constructionProjects(List.of(project)).build();
        var command = new LoadConstructorBacklogCargoCommand("owner", "project", "solo", "steel",
                LoadConstructorBacklogCargoCommand.StockKind.USABLE, 15);

        assertTrue(command.validate(state));
        GameState loaded = command.apply(state);

        assertEquals(15.0, loaded.independentShips().getFirst().ship().storedCargoKg().get("steel"), 1e-9);
        assertEquals(35.0, loaded.constructionProjects().getFirst().stagedMaterialsKg().get("steel"), 1e-9);
    }

    @Test void recyclableConstructorStockCanBeDeliveredToMiningBaseStorage() {
        var project = new ConstructionDeploymentProject("project", "", "sol", "belt",
                ConstructionDeploymentProject.TYPE_ASTEROID_MINING_BASE, 1, 1, "owner", Map.of(), Map.of(),
                "Mining base", "PRIVATE", null, null, 0, "steel", 0, 0, true)
                .withDeliveryState(true, Map.of(), Map.of("steel_scrap", 20.0), OreInventory.empty());
        var ship = new ShipInstance("freighter", "design", "owner", 100, 0, 0, Map.of());
        var fleet = new Fleet("fleet", "Freighter", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var design = new ShipDesign("design", "Cargo ship", "owner", ShipRole.CARGO_TRANSPORT, "steel",
                List.of(), "steel", 0, 100, 1000, 0, 0, 1, 0, 0, true, false);
        var belt = new AsteroidBelt("belt", "Outer belt", "", List.of(), List.of(), 50_000.0);
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt));
        var base = new AsteroidMiningBase("base", "Mining base", "belt", "sol", "owner", 500.0,
                OreInventory.empty());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0, List.of("sol"),
                List.of(), Map.of(), List.of(), List.of());
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(owner))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).constructionProjects(List.of(project))
                .asteroidMiningBases(List.of(base)).build();
        var load = new LoadConstructorBacklogCargoCommand("owner", "project", "freighter", "steel_scrap",
                LoadConstructorBacklogCargoCommand.StockKind.RECYCLABLE, 20);

        assertTrue(load.validate(state));
        state = load.apply(state);
        var unload = new UnloadShipToAsteroidMiningBaseCommand("owner", "freighter", "base", "steel_scrap", 20);
        assertTrue(unload.validate(state));
        state = unload.apply(state);

        assertEquals(20.0, state.asteroidMiningBases().getFirst().storedMaterialKg("steel_scrap"), 1e-9);
        assertTrue(state.fleets().getFirst().ships().getFirst().storedCargoKg().isEmpty());
        assertTrue(state.fleets().getFirst().ships().getFirst().oreInventory().lots().isEmpty());
    }
}
