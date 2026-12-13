package com.spaceconquest.control.command;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AsteroidMiningBaseCargoTest {
    @Test void baseFuelReservesCanBeDepositedAndLoadedIntoAPropellantTank() {
        var ship = new ShipInstance("ship", "rocket-design", "owner", 100, 0, 0,
                Map.of("rp1_kerosene", 280.0, "liquid_oxygen", 720.0));
        var fleet = new Fleet("fleet", "Fleet", "owner", "belt-system", "", 0, 0, 0, false,
                "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of());
        var system = new SolarSystem("belt-system", "System", "", 0, 0, 0, 1, 1, "yellow", List.of(), List.of(belt));
        var design = new ShipDesign("rocket-design", "Rocket", "owner", ShipRole.MINING_SHIP, "steel",
                List.of("mod_chemical_rocket"), "steel", 0, 5000, 10_000, 2000, 0, 1, 0, 0, true, false);
        var base = new AsteroidMiningBase("base", "Base", "belt", "belt-system", "owner", 5000,
                OreInventory.empty());
        var state = GameState.builder().solarSystems(List.of(system)).shipDesigns(List.of(design)).fleets(List.of(fleet))
                .asteroidMiningBases(List.of(base)).build();

        var kerosene = new StoreAsteroidMiningBaseFuelCommand("owner", "ship", "base", "rp1_kerosene", 280);
        var oxygen = new StoreAsteroidMiningBaseFuelCommand("owner", "ship", "base", "liquid_oxygen", 720);
        assertTrue(kerosene.validate(state));
        state = kerosene.apply(state);
        assertTrue(oxygen.validate(state));
        state = oxygen.apply(state);
        assertEquals(1000, state.asteroidMiningBases().getFirst().storedFuelKg(), 1e-9);

        var refuel = new RefuelShipFromAsteroidMiningBaseCommand("owner", "ship", "base", 1000);
        assertTrue(refuel.validate(state));
        state = refuel.apply(state);
        assertEquals(1000, state.fleets().getFirst().ships().getFirst().currentFuelKg(), 1e-9);
        assertTrue(state.asteroidMiningBases().getFirst().fuelInventoryKg().isEmpty());
    }

    @Test void independentShipCanStoreAndLoadBaseFuelWithoutBecomingAFleet() {
        var ship = new ShipInstance("solo", "rocket-design", "owner", 100, 0, 0,
                Map.of("rp1_kerosene", 280.0, "liquid_oxygen", 720.0));
        var system = new SolarSystem("belt-system", "System", "", 0, 0, 0, 1, 1, "yellow",
                List.of(), List.of(new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of())));
        var design = new ShipDesign("rocket-design", "Rocket", "owner", ShipRole.MINING_SHIP,
                "steel", List.of("mod_chemical_rocket"), "steel", 0, 5000, 10_000, 2000, 0, 1, 0, 0, true, false);
        var base = new AsteroidMiningBase("base", "Base", "belt", "belt-system", "owner", 5000,
                OreInventory.empty());
        var independent = new IndependentShip(ship, "belt-system", 0, 0,
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")), null);
        var state = GameState.builder().solarSystems(List.of(system)).shipDesigns(List.of(design))
                .independentShips(List.of(independent)).asteroidMiningBases(List.of(base)).build();

        state = new StoreAsteroidMiningBaseFuelCommand("owner", "solo", "base", "rp1_kerosene", 280).apply(state);
        state = new StoreAsteroidMiningBaseFuelCommand("owner", "solo", "base", "liquid_oxygen", 720).apply(state);
        assertEquals(1000, state.asteroidMiningBases().getFirst().storedFuelKg(), 1e-9);
        state = new RefuelShipFromAsteroidMiningBaseCommand("owner", "solo", "base", 1000).apply(state);

        assertEquals(1000, state.independentShips().getFirst().ship().currentFuelKg(), 1e-9);
        assertTrue(state.independentShips().getFirst().ship().storedCargoKg().isEmpty());
        assertTrue(state.fleets().isEmpty());
        assertTrue(state.asteroidMiningBases().getFirst().fuelInventoryKg().isEmpty());
    }

    @Test void miningLayoutBuildQueuesAGenericStationProject() {
        var capability = com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog.capability();
        var constructionCargo = new java.util.HashMap<>(capability.constructionMaterialsKg());
        constructionCargo.put(ShipyardTechnology.reusableConstructionModuleId(),
                ShipyardTechnology.reusableConstructionModuleMassKg());
        constructionCargo.put("nickel_ore", 100.0);
        var cargoAssay = new OreAssay(Map.of("Fe", 40.0, "Ni", 60.0));
        var carriedOre = new OreInventory(List.of(new OreLot("nickel_ore", "builder-cargo", 100.0, cargoAssay)));
        var ship = new ShipInstance("solo-builder", "construction-design", "owner", 100, 0, 0,
                constructionCargo, 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null, carriedOre);
        var system = new SolarSystem("belt-system", "System", "", 0, 0, 0, 1, 1, "yellow",
                List.of(), List.of(new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of())));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of("belt-system"), List.of(), Map.of(), List.of("space_mining", "rocketry", "space_stations",
                "asteroid_belt_logistics", "orbital_station_assembly", "robotics",
                "orbital_reusable_construction",
                com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog.APPLICATION_ID), List.of());
        var design = new ShipDesign("construction-design", "Builder", "owner", ShipRole.CONSTRUCTION_SHIP,
                "steel", List.of(), "steel", 0, 5000, 100000, 0, 0, 1, 0, 0, true, false);
        var independent = new IndependentShip(ship, "belt-system", 0, 0,
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")), null);
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(owner))
                .shipDesigns(List.of(design)).independentShips(List.of(independent)).build();
        var command = new BuildAsteroidMiningBaseCommand("owner", "solo-builder", "belt", "Solo depot",
                com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject.ConstructorDeliveryOrder
                        .UNLOAD_ALL_AND_RELEASE);

        assertTrue(command.validate(state));
        var expectedStationBill = command.materialQuote(state);
        var autonomousDesign = new ShipDesign(design.id(), design.name(), design.ownerEntityId(), design.role(),
                design.hullMaterialId(), List.of("mod_uncrewed_control_module"), design.armorMaterialId(),
                design.armorThicknessCm(), design.totalDryMassKg(), design.maxCargoMassKg(), design.fuelCapacityKg(),
                design.powerBalanceKw(), design.calculatedStructuralIntegrity(), design.minLaunchThrustRequiredN(),
                design.totalThrustN(), design.isValidForLaunch(), design.isProprietaryCorporateDesign(),
                design.manufacturingProfile(), design.powerProfile());
        assertFalse(command.validate(state.withShipDesigns(List.of(autonomousDesign))));
        state = command.apply(state);
        assertTrue(state.fleets().isEmpty());
        assertEquals(constructionCargo, state.independentShips().getFirst().ship().storedCargoKg());
        assertTrue(state.constructionProjects().getFirst().consumedMaterialsKg().isEmpty());
        var project = state.constructionProjects().getFirst();
        assertEquals(expectedStationBill, project.requiredMaterialsKg());
        assertEquals(com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject.TYPE_ORBITAL_STATION,
                project.targetStructureType());
        assertEquals("asteroid_mining_station", project.stationBlueprintId());
        assertEquals(com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject
                .ConstructorDeliveryOrder.UNLOAD_ALL_AND_RELEASE, project.constructorDeliveryOrder());
        assertEquals(cargoAssay, state.independentShips().getFirst().ship().oreInventory()
                .assay("nickel_ore", 100));
    }

    @Test void independentFreighterCanTransferAssayedOreThroughMiningBase() {
        var assay = new OreAssay(Map.of("Fe", 40.0, "Ni", 60.0));
        var ore = new OreInventory(List.of(new OreLot("nickel_ore", "vein", 1000, assay)));
        var ship = new ShipInstance("solo-freighter", "design", "owner", 100, 0, 0,
                Map.of("nickel_ore", 1000.0), 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null, ore);
        var independent = new IndependentShip(ship, "belt-system", 0, 0,
                FleetLocation.at(FleetLocation.Site.deepSpace("belt")), null);
        var system = new SolarSystem("belt-system", "System", "", 0, 0, 0, 1, 1, "yellow",
                List.of(), List.of(new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of())));
        var base = new AsteroidMiningBase("base", "Base", "belt", "belt-system", "owner", 800,
                OreInventory.empty());
        var deposit = new GeologicalDeposit("vein", "belt", "nickel_ore", 1000, 1000, 1, true, "owner");
        var design = new ShipDesign("design", "Freighter", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 5000, 10000, 0, 1, 0, 0, true, false);
        var state = GameState.builder().solarSystems(List.of(system)).shipDesigns(List.of(design))
                .independentShips(List.of(independent)).geologicalDeposits(List.of(deposit))
                .asteroidMiningBases(List.of(base)).build();

        state = new UnloadShipToAsteroidMiningBaseCommand("owner", "solo-freighter", "base",
                "nickel_ore", 700).apply(state);
        assertEquals(700, state.asteroidMiningBases().getFirst().storedKg(), 1e-9);
        assertEquals(300, state.independentShips().getFirst().ship().storedCargoKg().get("nickel_ore"), 1e-9);
        state = new LoadShipFromAsteroidMiningBaseCommand("owner", "solo-freighter", "base",
                "nickel_ore", 400).apply(state);
        assertEquals(300, state.asteroidMiningBases().getFirst().storedKg(), 1e-9);
        assertEquals(700, state.independentShips().getFirst().ship().storedCargoKg().get("nickel_ore"), 1e-9);
        assertEquals(0.6, state.independentShips().getFirst().ship().oreInventory()
                .assay("nickel_ore", 700).fraction("Ni"), 1e-9);
        assertTrue(state.fleets().isEmpty());
    }

    @Test void oneShotConstructorPackageIsIncludedInMiningStationBill() {
        var capability = com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog.capability();
        var yard = ShipyardTechnology.yard(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        var cargo = new java.util.HashMap<>(capability.constructionMaterialsKg());
        yard.materialsKg().forEach((material, kg) -> cargo.merge(material, kg, Double::sum));
        var ship = new ShipInstance("one-shot-builder", "construction-design", "owner", 100, 0, 0, cargo);
        var system = new SolarSystem("belt-system", "System", "", 0, 0, 0, 1, 1, "yellow",
                List.of(), List.of(new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of())));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of("belt-system"), List.of(), Map.of(), List.of("space_mining", "rocketry", "space_stations",
                "orbital_station_assembly", "asteroid_belt_logistics",
                com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog.APPLICATION_ID), List.of());
        var design = new ShipDesign("construction-design", "Builder", "owner", ShipRole.CONSTRUCTION_SHIP,
                "steel", List.of(), "steel", 0, 5000, 100000, 0, 0, 1, 0, 0, true, false);
        var fleet = new Fleet("builder-fleet", "Builder", "owner", "belt-system", "", 0, 0, 0, false,
                "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(owner))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).build();
        var command = new BuildAsteroidMiningBaseCommand("owner", "one-shot-builder", "belt", "One-shot depot");

        assertTrue(command.validate(state));
        state = command.apply(state);
        assertTrue(state.constructionProjects().getFirst().requiredMaterialsKg().containsKey(
                yard.materialsKg().keySet().iterator().next()));
        assertEquals(com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject.TYPE_ORBITAL_STATION,
                state.constructionProjects().getFirst().targetStructureType());
        assertEquals("asteroid_mining_station", state.constructionProjects().getFirst().stationBlueprintId());
    }

    @Test void miningStationTemplateConstructionIsResearchGated() {
        var capability = com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog.capability();
        var cargo = new java.util.HashMap<String, Double>();
        cargo.put(ShipyardTechnology.reusableConstructionModuleId(),
                ShipyardTechnology.reusableConstructionModuleMassKg());
        var ship = new ShipInstance("builder", "construction-design", "owner", 100, 0, 0, cargo);
        var fleet = new Fleet("builder-fleet", "Builder", "owner", "belt-system", "", 0, 0, 0, false,
                "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.deepSpace("belt")),
                "", 0, 0, 0, 0, 0, Map.of(), null, Map.of());
        var freighter = new ShipInstance("freighter", "freighter-design", "owner", 100, 0, 0,
                capability.constructionMaterialsKg());
        var freightFleet = new Fleet("freight-fleet", "Freighter", "owner", "belt-system", "", 0, 0,
                0, false, "PASSIVE", List.of(freighter), FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var system = new SolarSystem("belt-system", "Belt system", "", 0, 0, 0, 1, 1, "yellow",
                List.of(), List.of(new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of())));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of("belt-system"), List.of(), Map.of(), List.of("space_mining", "rocketry", "asteroid_belt_logistics"), List.of());
        var design = new ShipDesign("construction-design", "Builder", "owner", ShipRole.CONSTRUCTION_SHIP,
                "steel", List.of(), "steel", 0, 5000, 100000, 0, 0, 1, 0, 0, true, false);
        var freightDesign = new ShipDesign("freighter-design", "Freighter", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 5000, 100000, 0, 0, 1, 0, 0, true, false);
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(owner))
                .shipDesigns(List.of(design, freightDesign)).fleets(List.of(fleet, freightFleet)).build();
        var command = new BuildAsteroidMiningBaseCommand("owner", "builder", "belt", "Outer depot");
        assertFalse(command.validate(state));
        owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of("belt-system"), List.of(), Map.of(), List.of("space_mining", "rocketry",
                "asteroid_belt_logistics", "space_stations", "orbital_station_assembly", "robotics",
                "orbital_reusable_construction",
                com.spaceconquest.engine.technology.AsteroidMiningBaseCatalog.APPLICATION_ID), List.of());
        state = state.withEmpires(List.of(owner));
        assertTrue(command.validate(state));
        state = command.apply(state);
        assertEquals(cargo, state.fleets().getFirst().ships().getFirst().storedCargoKg());
        assertTrue(state.constructionProjects().getFirst().consumedMaterialsKg().isEmpty());
        assertEquals(com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject.TYPE_ORBITAL_STATION,
                state.constructionProjects().getFirst().targetStructureType());
        assertEquals("asteroid_mining_station", state.constructionProjects().getFirst().stationBlueprintId());
    }

    @Test void transfersOnlyBeltAssaysAndEnforcesFiniteBaseCapacity() {
        var assay = new OreAssay(Map.of("Fe", 40.0, "Ni", 60.0));
        var ore = new OreInventory(List.of(new OreLot("nickel_ore", "vein-1", 1000, assay)));
        var ship = new ShipInstance("ship", "design", "owner", 100, 0, 0,
                Map.of("nickel_ore", 1000.0), 0, "", ShipInstance.MODE_CONSCIOUS,
                null, null, null, ore);
        var fleet = new Fleet("fleet", "Fleet", "owner", "belt-system", "", 0, 0, 0, false,
                "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.deepSpace("belt")),
                "", 0, 0, 0, 0, 0, Map.of(), null, Map.of());
        var system = new SolarSystem("belt-system", "Belt system", "", 0, 0, 0, 1, 1, "yellow",
                List.of(), List.of(new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of())));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of("belt-system"), List.of(), Map.of(), List.of(), List.of());
        var deposit = new GeologicalDeposit("vein-1", "belt", "nickel_ore", 1000, 1000, 1, true, "owner");
        var base = new AsteroidMiningBase("base", "Belt base", "belt", "belt-system", "owner", 800,
                OreInventory.empty());
        GameState state = GameState.builder().solarSystems(List.of(system)).empires(List.of(owner))
                .shipDesigns(List.of(new ShipDesign("design", "Freighter", "owner", ShipRole.CARGO_TRANSPORT,
                        "steel", List.of(), "steel", 0, 5000, 10000, 0, 1, 0, 0, true, false)))
                .fleets(List.of(fleet)).geologicalDeposits(List.of(deposit)).asteroidMiningBases(List.of(base)).build();
        var committedFreight = new com.spaceconquest.engine.logistics.TradeRoute("route", "Ore freight", "owner",
                "origin", "destination", "nickel_ore", 100, 0, 1000, List.of("ship"), 0, true)
                .withLoadedManifest(Map.of("nickel_ore", new com.spaceconquest.engine.logistics.TradeCargo(300, 0)));
        state = state.withTradeRoutes(List.of(committedFreight));

        var unload = new UnloadShipToAsteroidMiningBaseCommand("owner", "ship", "base", "nickel_ore", 900);
        assertFalse(unload.validate(state));
        unload = new UnloadShipToAsteroidMiningBaseCommand("owner", "ship", "base", "nickel_ore", 700);
        assertTrue(unload.validate(state));
        state = unload.apply(state);
        assertEquals(700, state.asteroidMiningBases().getFirst().storedKg(), 1e-9);
        assertEquals(300, state.fleets().getFirst().ships().getFirst().storedCargoKg().get("nickel_ore"), 1e-9);
        assertEquals(300, state.tradeRoutes().getFirst().onboardKg(), 1e-9);
        assertEquals(assay, state.asteroidMiningBases().getFirst().oreInventory().lots().getFirst().assay());

        var load = new LoadShipFromAsteroidMiningBaseCommand("owner", "ship", "base", "nickel_ore", 400);
        assertTrue(load.validate(state));
        state = load.apply(state);
        assertEquals(300, state.asteroidMiningBases().getFirst().storedKg(), 1e-9);
        assertEquals(700, state.fleets().getFirst().ships().getFirst().storedCargoKg().get("nickel_ore"), 1e-9);
        assertEquals(0.6, state.fleets().getFirst().ships().getFirst().oreInventory()
                .assay("nickel_ore", 700).fraction("Ni"), 1e-9);
    }

    @Test void miningStationStoresAndLoadsLocalAssaysThroughItsModules() throws Exception {
        var assay = new OreAssay(Map.of("Fe", 40.0, "Ni", 60.0));
        var ore = new OreInventory(List.of(new OreLot("nickel_ore", "vein-1", 1000, assay)));
        var belt = new AsteroidBelt("belt", "Belt", "", List.of("nickel_ore"), List.of());
        var system = new SolarSystem("belt-system", "Belt system", "", 0, 0, 0, 1, 1, "yellow",
                List.of(), List.of(belt));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 0, 0,
                List.of("belt-system"), List.of(), Map.of(), List.of(), List.of());
        var blueprint = com.spaceconquest.engine.ship.ShipyardTechnology.stationBlueprint("asteroid_mining_station");
        var modules = blueprint.modules().stream().map(module -> new StationModule("mod-" + module.id(),
                module.name(), module.type(), module.slotSize(), module.dryMassKg(), module.powerDrawKw(),
                module.powerOutputKw(), module.materialInputs(), module.workforceProfessionId(),
                module.requiredWorkers(), true, 0, 0, module.cargoCapacityKg(), module.fuelStorageCapacityKg())).toList();
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Mining station",
                "belt-system", "earth", "owner", "PUBLIC_STATE", 44, modules, Map.of(), 250, 90,
                500, 500, 1800, 1800, "steel", 1, true, List.of(), 500.0, null,
                OreInventory.empty());
        var ship = new ShipInstance("ship", "design", "owner", 100, 0, 0,
                Map.of("nickel_ore", 1000.0, "steel", 200.0), 0, "", ShipInstance.MODE_CONSCIOUS,
                null, null, null, ore);
        var fleet = new Fleet("fleet", "Fleet", "owner", "belt-system", "", 0, 0, 0, false,
                "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.docked("station")));
        var design = new ShipDesign("design", "Freighter", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 5000, 5000, 0, 1, 0, 0, true, false);
        var deposit = new GeologicalDeposit("vein-1", "belt", "nickel_ore", 1000, 1000, 1,
                true, "owner", null, new AsteroidBeltPosition(10, 0, 0));
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(owner))
                .shipDesigns(List.of(design)).fleets(List.of(fleet)).geologicalDeposits(List.of(deposit))
                .orbitalStations(List.of(station)).build();

        var committedFreight = new com.spaceconquest.engine.logistics.TradeRoute("route", "Ore freight", "owner",
                "origin", "destination", "nickel_ore", 100, 0, 1000, List.of("ship"), 0, true)
                .withLoadedManifest(Map.of("nickel_ore", new com.spaceconquest.engine.logistics.TradeCargo(300, 0)));
        state = state.withTradeRoutes(List.of(committedFreight));

        var unload = new UnloadShipToOrbitalStationCommand("owner", "ship", "station", "nickel_ore", 700);
        assertTrue(unload.validate(state));
        assertFalse(new UnloadShipToOrbitalStationCommand("owner", "ship", "station", "nickel_ore", 701)
                .validate(state));
        state = unload.apply(state);
        var stored = state.orbitalStations().getFirst();
        assertEquals(700, stored.storedCargoKg().get("nickel_ore"), 1e-9);
        assertEquals(1_249_300, stored.remainingCargoCapacityKg(), 1e-9);
        assertEquals(assay, stored.storedOreInventory().assay("nickel_ore", 700));
        assertEquals(300, state.tradeRoutes().getFirst().onboardKg(), 1e-9);
        stored = new com.spaceconquest.engine.macrostructure.MacroStructureProcessor()
                .processOrbitalStation(stored, 0, List.of(system)).updatedStation();
        assertEquals(700, stored.storedOreInventory().massKg("nickel_ore"), 1e-9);
        state = state.toBuilder().orbitalStations(List.of(stored)).build();

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var save = mapper.readValue(mapper.writeValueAsBytes(com.spaceconquest.engine.SaveGame.fromGameState(
                state, "now", 1, "now")), com.spaceconquest.engine.SaveGame.class);
        state = save.toGameState(0, "RUNNING");
        assertEquals(700, state.orbitalStations().getFirst().storedOreInventory().massKg("nickel_ore"), 1e-9);

        var independent = new IndependentShip(ship, "belt-system", 0, 0,
                FleetLocation.at(FleetLocation.Site.docked(station.id())), null);
        var independentState = state.toBuilder().fleets(List.of()).independentShips(List.of(independent)).build();
        var soloLoad = new LoadShipFromOrbitalStationCommand("owner", "ship", "station", "nickel_ore", 400);
        assertTrue(soloLoad.validate(independentState));
        independentState = soloLoad.apply(independentState);
        assertEquals(1400, independentState.independentShips().getFirst().ship().oreInventory().massKg("nickel_ore"), 1e-9);
        assertEquals(300, independentState.orbitalStations().getFirst().storedOreInventory().massKg("nickel_ore"), 1e-9);
        assertTrue(independentState.fleets().isEmpty());

        var load = new LoadShipFromOrbitalStationCommand("owner", "ship", "station", "nickel_ore", 400);
        assertTrue(load.validate(state));
        state = load.apply(state);
        assertEquals(300, state.orbitalStations().getFirst().storedOreInventory().massKg("nickel_ore"), 1e-9);
        assertEquals(700, state.fleets().getFirst().ships().getFirst().storedCargoKg().get("nickel_ore"), 1e-9);
        assertEquals(0.6, state.fleets().getFirst().ships().getFirst().oreInventory()
                .assay("nickel_ore", 700).fraction("Ni"), 1e-9);

        var steelUnload = new UnloadShipToOrbitalStationCommand("owner", "ship", "station", "steel", 100);
        assertTrue(steelUnload.validate(state));
        state = steelUnload.apply(state);
        assertEquals(100, state.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-9);
        assertEquals(100, state.fleets().getFirst().ships().getFirst().storedCargoKg().get("steel"), 1e-9);
        assertEquals(0, state.orbitalStations().getFirst().storedOreInventory().massKg("steel"), 1e-9);
        var steelLoad = new LoadShipFromOrbitalStationCommand("owner", "ship", "station", "steel", 60);
        assertTrue(steelLoad.validate(state));
        state = steelLoad.apply(state);
        assertEquals(40, state.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-9);
        assertEquals(160, state.fleets().getFirst().ships().getFirst().storedCargoKg().get("steel"), 1e-9);
    }
}
