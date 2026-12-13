package com.spaceconquest.control;

import com.spaceconquest.control.command.SalvageSpaceDebrisCommand;
import com.spaceconquest.control.command.DeliverShipCargoToStationCommand;
import com.spaceconquest.control.command.CommandQueue;
import com.spaceconquest.control.command.StartShipSalvageOrderCommand;
import com.spaceconquest.control.command.MoveFleetLocalCommand;
import com.spaceconquest.control.command.ChangeShipSalvageDeliveryStationCommand;
import com.spaceconquest.control.command.CreateTradeRouteCommand;
import com.spaceconquest.control.command.SellShipCargoCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.SaveGameManager;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import com.spaceconquest.engine.combat.SpaceDebrisField;
import com.spaceconquest.engine.combat.SpaceDebrisSalvageProcessor;
import com.spaceconquest.engine.combat.ShipSalvageOrderProcessor;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.technology.ResearchProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpaceDebrisSalvageCommandTest {
    @Test
    void salvagingStationCargoPreservesItsOreAssay() {
        String oreId = "copper_concentrate";
        var assay = new OreAssay(Map.of("Cu", 32.0, "Fe", 8.0, "Si", 60.0));
        var oreInventory = new OreInventory(List.of(new OreLot(oreId, "foreign-asteroid", 500, assay)));
        var design = new ShipDesign("assayed-salvager-design", "Salvager", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_debris_salvage"), "steel", 0,
                1800, 10_000, 0, 0, 1000, 0, 0, false, false);
        var ship = new ShipInstance("assayed-salvager", design.id(), "terran", 1000, 0, 0, Map.of());
        var fleet = new Fleet("assayed-salvage-fleet", "Salvage fleet", "terran", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(ship))
                .withLocation(FleetLocation.at(FleetLocation.Site.orbit("earth")));
        var wreck = new SpaceDebrisField("wreck:assayed-station", "vulkan", "station:foreign", "sol",
                "ORBIT", "earth", 1_000, Map.of(oreId, 1_000.0), List.of(), 0, 1_000,
                null, oreInventory);
        var battle = new FleetEngagementRecord(1, "sol", "ORBIT", "earth", "a", "terran",
                "b", "vulkan", "terran", List.of(), 1, null, List.of(), List.of(), List.of(),
                List.of(), List.of(wreck));
        var state = GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .fleetEngagements(List.of(battle)).build();

        var salvaged = SpaceDebrisSalvageProcessor.salvage(state, ship.id(), wreck.id());
        var recovered = salvaged.fleets().getFirst().ships().getFirst();
        double cargoKg = recovered.storedCargoKg().get(oreId);

        assertTrue(cargoKg > 0);
        assertEquals(cargoKg * 0.5, recovered.oreInventory().massKg(oreId), 1e-9);
        assertTrue(recovered.oreInventory().assay(oreId, cargoKg * 0.5).sameComposition(assay));
    }

    @Test
    void stationDestructionSeverityReducesMaterialRecoveryAndTechnologyHintsTogether() {
        var factoryDesign = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign
                .create("orbital_copper_smelting");
        var installedSources = new java.util.HashMap<>(factoryDesign.constructionMaterialsKg());
        double toolsKg = installedSources.remove("metalworking_tools_l0");
        installedSources.put("metalworking_tools_l1", toolsKg);
        var module = factoryDesign.module("foreign-smelter").withInstalledMaterialSources(installedSources);
        var station = new OrbitalStation("foreign-foundry", "Foreign foundry", "sol", "earth", "vulkan",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(module), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var cleanWreck = SpaceDebrisField.fromDestroyedStation(station, "sol", "ORBIT", "earth", 0);
        var severeWreck = SpaceDebrisField.fromDestroyedStation(station, "sol", "ORBIT", "earth", 0.8);

        var cleanResult = salvageFactoryWreck(cleanWreck);
        var severeResult = salvageFactoryWreck(severeWreck);
        double cleanRecovered = cleanResult.fleets().getFirst().ships().getFirst().storedCargoKg()
                .get("metalworking_tools_l1");
        double severeRecovered = severeResult.fleets().getFirst().ships().getFirst().storedCargoKg()
                .get("metalworking_tools_l1");
        double cleanInsight = cleanResult.researchProjects().getFirst().accumulatedPoints();
        double severeInsight = severeResult.researchProjects().getFirst().accumulatedPoints();

        assertEquals(cleanRecovered * 0.2, severeRecovered, 1e-8);
        assertEquals(cleanInsight * 0.2, severeInsight, 1e-8);
    }

    @Test
    void foreignOrbitalFactoryWreckSalvagePreservesMaterialGradeAndResearchHints() throws Exception {
        var factoryDesign = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign
                .create("orbital_copper_smelting");
        var installedSources = new java.util.HashMap<>(factoryDesign.constructionMaterialsKg());
        double toolsKg = installedSources.remove("metalworking_tools_l0");
        installedSources.put("metalworking_tools_l1", toolsKg);
        var factoryModule = factoryDesign.module("foreign-smelter").withInstalledMaterialSources(installedSources);
        var station = new OrbitalStation("foreign-foundry", "Foreign foundry", "sol", "earth", "vulkan",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(factoryModule), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var wreck = SpaceDebrisField.fromDestroyedStation(station, "sol", "ORBIT", "earth");
        var design = new ShipDesign("foreign-factory-salvager-design", "Salvager", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_debris_salvage"), "steel", 0,
                1800, 100_000_000, 0, 0, 1000, 0, 0, false, false);
        var ship = new ShipInstance("foreign-factory-salvager", design.id(), "terran", 1000, 0, 0, Map.of());
        var fleet = new Fleet("foreign-factory-salvage-fleet", "Salvage fleet", "terran", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(ship))
                .withLocation(FleetLocation.at(FleetLocation.Site.orbit("earth")));
        var battle = new FleetEngagementRecord(1, "sol", "ORBIT", "earth", "a", "terran",
                "b", "vulkan", "terran", List.of(), 1, null, List.of(), List.of(), List.of(),
                List.of(), List.of(wreck));
        var owner = new Empire("terran", "Terran", "human", "Individualist", 100_000,
                0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var research = new ResearchProject("foreign-smelting-insight", "terran",
                "orbital_copper_smelting", true, 0, 100, 1, 1);
        var state = GameState.builder().solarSystems(com.spaceconquest.engine.DataModelLoader.loadSolarSystems())
                .empires(List.of(owner)).shipDesigns(List.of(design)).fleets(List.of(fleet))
                .fleetEngagements(List.of(battle)).researchProjects(List.of(research)).build();

        var salvaged = SpaceDebrisSalvageProcessor.salvage(state, ship.id(), wreck.id());
        var cargo = salvaged.fleets().getFirst().ships().getFirst().storedCargoKg();

        assertTrue(wreck.foreignApplicationIds().contains("orbital_copper_smelting"));
        assertTrue(cargo.getOrDefault("metalworking_tools_l1", 0.0) > 0);
        assertFalse(cargo.containsKey("metalworking_tools_l0"));
        assertTrue(salvaged.researchProjects().getFirst().accumulatedPoints() > 0);
    }

    private GameState salvageFactoryWreck(SpaceDebrisField wreck) {
        var design = new ShipDesign("factory-wreck-salvager-design", "Salvager", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_debris_salvage"), "steel", 0,
                1800, 100_000_000, 0, 0, 1000, 0, 0, false, false);
        var ship = new ShipInstance("factory-wreck-salvager", design.id(), "terran", 1000, 0, 0, Map.of());
        var fleet = new Fleet("factory-wreck-salvage-fleet", "Salvage fleet", "terran", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(ship))
                .withLocation(FleetLocation.at(FleetLocation.Site.orbit("earth")));
        var battle = new FleetEngagementRecord(1, "sol", "ORBIT", "earth", "a", "terran",
                "b", "vulkan", "terran", List.of(), 1, null, List.of(), List.of(), List.of(),
                List.of(), List.of(wreck));
        var owner = new Empire("terran", "Terran", "human", "Individualist", 100_000,
                0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var research = new ResearchProject("foreign-smelting-insight", "terran",
                "orbital_copper_smelting", true, 0, 100, 1, 1);
        var state = GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .empires(List.of(owner)).fleetEngagements(List.of(battle)).researchProjects(List.of(research)).build();
        return SpaceDebrisSalvageProcessor.salvage(state, ship.id(), wreck.id());
    }

    private StationModule dockingPort() {
        return new StationModule("docking-port", "Docking port", StationModule.TYPE_DOCKING_PORT,
                1, 100, 0, 0, Map.of(), "", 0, true, 0, 0, 0, 0, 0);
    }

    @Test
    void debrisRecoveryAndMarketSaleKeepTheActualMaterialGrade() throws Exception {
        String gradedStock = "formed_ship_structure_l10";
        var design = new ShipDesign("graded-salvager-design", "Graded salvager", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_debris_salvage"), "steel", 0,
                1800, 500, 0, 0, 1000, 0, 0, false, false);
        var ship = new ShipInstance("graded-salvager", design.id(), "terran", 1000, 0, 0, Map.of());
        var station = new OrbitalStation("graded-port", "Graded port", "sol", "earth", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(
                new StationModule("control", "Control", StationModule.TYPE_CONTROL, 1,
                        100, 0, 0, Map.of(), "technician", 0, true),
                new StationModule("cargo", "Cargo", StationModule.TYPE_STORAGE, 1,
                        100, 0, 0, Map.of(), "technician", 0, true, 0, 0, 1000, 0), dockingPort()), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var fleet = new Fleet("graded-fleet", "Graded fleet", "terran", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.docked(station.id())));
        var debris = new SpaceDebrisField("wreck:graded", "vulkan", "foreign-design", "sol", "DOCKED",
                station.id(), 100, Map.of(gradedStock, 100.0), List.of(), .2, 100);
        var battle = new FleetEngagementRecord(1, "sol", "DOCKED", station.id(), "a", "terran",
                "b", "vulkan", "terran", List.of(), 1, null, List.of(), List.of(), List.of(), List.of(), List.of(debris));
        var owner = new Empire("terran", "Terran", "human", "Individualist", 100_000,
                0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var hub = new CommercialHub("graded-market", station.id(), 0, 10_000, 0, 10,
                Map.of(gradedStock, new MarketOrder(gradedStock, 0, 1000, 10, 1)));
        var state = GameState.builder().solarSystems(com.spaceconquest.engine.DataModelLoader.loadSolarSystems())
                .empires(List.of(owner)).shipDesigns(List.of(design)).fleets(List.of(fleet))
                .orbitalStations(List.of(station)).commercialHubs(List.of(hub))
                .marketAccounts(List.of(new MarketAccount(hub.id(), 100_000))).fleetEngagements(List.of(battle)).build();

        state = SpaceDebrisSalvageProcessor.salvage(state, ship.id(), debris.id());
        double recoveredKg = state.fleets().getFirst().ships().getFirst().storedCargoKg().getOrDefault(gradedStock, 0.0);
        assertTrue(recoveredKg > 0);
        assertFalse(state.fleets().getFirst().ships().getFirst().storedCargoKg().containsKey("formed_ship_structure"));

        var sale = new SellShipCargoCommand(owner.id(), ship.id(), hub.id(), gradedStock, recoveredKg);
        assertTrue(sale.validate(state));
        state = sale.apply(state);
        assertEquals(recoveredKg, state.commercialHubs().getFirst().activeOrders().get(gradedStock).supplyKg(), 1e-6);
        assertEquals(0, state.fleets().getFirst().ships().getFirst().storedCargoKg().getOrDefault(gradedStock, 0.0), 1e-6);
        assertEquals(0, state.commercialHubs().getFirst().activeOrders().getOrDefault("formed_ship_structure",
                new MarketOrder("formed_ship_structure", 0, 0, 1, 0)).supplyKg(), 1e-6);
    }

    @Test
    void activeSalvageKeepsWorkingAfterCommandLinkIsLost() {
        var design = new ShipDesign("disconnected-salvager-design", "Disconnected salvager", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_debris_salvage", "mod_uncrewed_control_module"),
                "steel", 0, 1800, 500, 0, 0, 1000, 0, 0, false, false);
        var ship = new ShipInstance("disconnected-salvager", design.id(), "terran", 1000, 0, 0, Map.of());
        var fleet = new Fleet("disconnected-fleet", "Disconnected fleet", "terran", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(
                FleetLocation.at(FleetLocation.Site.orbit("earth")));
        var debris = new SpaceDebrisField("wreck:disconnected", "vulkan", "foreign-design", "sol", "ORBIT",
                "earth", 8000, Map.of("steel", 2000.0), List.of(), .2, 8000);
        var battle = new FleetEngagementRecord(1, "sol", "ORBIT", "earth", "a", "terran",
                "b", "vulkan", "terran", List.of(), 1, null, List.of(), List.of(), List.of(), List.of(), List.of(debris));
        var cargo = new StationModule("cargo", "Cargo storage", StationModule.TYPE_STORAGE, 1,
                100, 0, 0, Map.of(), "", 0, true, 0, 0, 10000, 0, 0, 0, 0, null, null, null);
        var port = new OrbitalStation("disconnected-port", "Cargo port", "sol", "earth", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(cargo, dockingPort()), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var command = new OrbitalStation("command", "Command station", "sol", "earth", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(
                new StationModule("control", "Command core", StationModule.TYPE_CONTROL, 1,
                        100, 1, 0, Map.of(), "bureaucrat", 1, true, 1, 0),
                SensorModuleCatalog.stationModule(SensorModuleCatalog.BASIC)), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true,
                List.of(new Population("human", Map.of(20, 10L))));
        var owner = new Empire("terran", "Terran", "human", "Individualist", 1000, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var earth = new Planet("earth", "Earth", "", 5.97e24, 9.81, 149_600_000,
                0, 12_742, "rock", "", false, 0, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30,
                1_392_700, "yellow", List.of(earth), List.of());
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(owner))
                .shipDesigns(List.of(design)).fleets(List.of(fleet))
                .orbitalStations(List.of(port, command)).fleetEngagements(List.of(battle)).build();
        var start = new StartShipSalvageOrderCommand("terran", ship.id(), debris.id(), port.id());

        assertTrue(CommandLinkCoverage.shipCanReceiveOrders(state, ship.id()));
        assertTrue(start.validate(state));
        state = start.apply(state).toBuilder().orbitalStations(List.of(port)).build();
        assertFalse(CommandLinkCoverage.shipCanReceiveOrders(state, ship.id()));

        state = advanceSalvageDay(state);

        assertEquals(ShipSalvageOrder.Phase.TO_WRECK, state.shipSalvageOrders().getFirst().phase());
        assertTrue(state.fleets().getFirst().ships().getFirst().storedCargoKg().isEmpty());
        assertEquals(500, state.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-6);
    }

    @Test
    void automaticOrderSalvagesDeliversAndReturnsWithoutManualCommands(@TempDir Path directory) throws Exception {
        var design = new ShipDesign("cycle-salvager-design", "Cycle salvager", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_debris_salvage"), "steel", 0,
                1800, 500, 0, 0, 1000, 0, 0, false, false);
        var ship = new ShipInstance("cycle-salvager", design.id(), "terran", 1000, 0, 0, Map.of());
        var fleet = new Fleet("cycle-fleet", "Cycle fleet", "terran", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(FleetLocation.at(FleetLocation.Site.deepSpace()));
        var debris = new SpaceDebrisField("wreck:cycle", "vulkan", "foreign-design", "sol", "DEEP_SPACE",
                "system_space", 8000, Map.of("steel", 2000.0), List.of(), .2, 8000);
        var battle = new FleetEngagementRecord(1, "sol", "DEEP_SPACE", "system_space", "a", "terran",
                "b", "vulkan", "terran", List.of(), 1, null, List.of(), List.of(), List.of(), List.of(), List.of(debris));
        var cargoModule = new StationModule("cargo", "Cargo storage", StationModule.TYPE_STORAGE, 1,
                100, 0, 0, Map.of(), "", 0, true, 0, 0, 10000, 0, 0, 0, 0, null, null, null);
        var station = new OrbitalStation("cycle-port", "Cycle port", "sol", "earth", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(cargoModule, dockingPort()), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var backupStation = new OrbitalStation("cycle-port-backup", "Backup port", "sol", "earth", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(cargoModule, dockingPort()), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var state = GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .orbitalStations(List.of(station, backupStation)).fleetEngagements(List.of(battle)).build();
        var start = new StartShipSalvageOrderCommand("terran", ship.id(), debris.id(), station.id());
        assertTrue(start.validate(state));
        var tradingShip = new ShipInstance("cycle-trader", design.id(), "terran", 1000, 0, 0, Map.of());
        var committedFleet = fleet.withShips(List.of(ship, tradingShip));
        var tradeRoute = new TradeRoute("cycle-route", "Cycle route", "terran", "earth", "mars", "steel",
                100, 0, 1000, List.of(tradingShip.id()), 0, true, TradeRoute.DELIVERING,
                100, 0, 0, 0, false, "Active", Map.of());
        var tradeCommittedState = state.toBuilder().fleets(List.of(committedFleet))
                .tradeRoutes(List.of(tradeRoute)).build();
        assertFalse(start.validate(tradeCommittedState), "Salvage travel must not divert a fleet's active trader");
        state = start.apply(state);
        var secondShip = new ShipInstance("second-cycle-salvager", design.id(), "terran", 1000, 0, 0, Map.of());
        var sharedFleetState = state.withFleets(List.of(fleet.withShips(List.of(ship, secondShip))));
        assertFalse(new StartShipSalvageOrderCommand("terran", secondShip.id(), debris.id(), station.id())
                .validate(sharedFleetState), "One fleet cannot run concurrent automatic salvage trips");
        var reroute = new ChangeShipSalvageDeliveryStationCommand("terran", ship.id(), backupStation.id());
        assertTrue(reroute.validate(state));
        state = reroute.apply(state);
        assertEquals(backupStation.id(), state.shipSalvageOrders().getFirst().deliveryStationId());
        assertFalse(new MoveFleetLocalCommand(fleet.id(), FleetLocation.Kind.DOCKED, station.id()).validate(state),
                "Cancel the automatic order before manually moving its fleet");
        assertFalse(new SalvageSpaceDebrisCommand(ship.id(), debris.id()).validate(state),
                "The automatic order owns salvage work for the assigned ship");
        assertFalse(new CreateTradeRouteCommand("terran", "New route", "origin", "destination", "steel",
                100, 0, 1000, List.of(ship.id())).validate(state),
                "A ship on an automatic salvage order cannot be assigned a new trade route");
        var file = directory.resolve("salvage-cycle.scsave").toFile();
        var saves = new SaveGameManager(directory);
        saves.save(file, state, 1, "now");
        state = saves.load(file).toGameState(state.turn(), state.status());
        assertEquals(ShipSalvageOrder.Phase.SALVAGING, state.shipSalvageOrders().getFirst().phase());

        state = advanceSalvageDay(state);
        assertEquals(ShipSalvageOrder.Phase.TO_WRECK, state.shipSalvageOrders().getFirst().phase());
        assertTrue(state.fleets().getFirst().ships().getFirst().storedCargoKg().isEmpty());
        var receivingStation = state.orbitalStations().stream()
                .filter(item -> item.id().equals(backupStation.id())).findFirst().orElseThrow();
        assertEquals(500, receivingStation.storedCargoKg().get("steel"), 1e-6);

        state = advanceSalvageDay(state);
        assertEquals(ShipSalvageOrder.Phase.SALVAGING, state.shipSalvageOrders().getFirst().phase());
        state = advanceSalvageDay(state);
        assertTrue(state.shipSalvageOrders().isEmpty());
        assertTrue(state.fleetEngagements().getFirst().debrisFields().isEmpty());
        assertEquals(500, state.fleets().getFirst().ships().getFirst().storedCargoKg().get("steel"), 1e-6);
    }

    @Test
    void deliversCargoBeforeStoppingWhenAnotherSalvagerClearsTheWreck() {
        var design = new ShipDesign("returning-salvager-design", "Returning salvager", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_debris_salvage"), "steel", 0,
                1800, 500, 0, 0, 1000, 0, 0, false, false);
        var ship = new ShipInstance("returning-salvager", design.id(), "terran", 1000, 0, 0,
                Map.of("steel", 500.0));
        var stationModule = new StationModule("returning-cargo", "Cargo storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "", 0, true, 0, 0, 10000, 0, 0, 0, 0, null, null, null);
        var station = new OrbitalStation("returning-port", "Port", "sol", "earth", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(stationModule, dockingPort()), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var fleet = new Fleet("returning-fleet", "Returning fleet", "terran", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(
                FleetLocation.at(FleetLocation.Site.docked(station.id())));
        var order = new ShipSalvageOrder("terran", ship.id(), "wreck:already-cleared", station.id(),
                ShipSalvageOrder.Phase.TO_STATION, 0);
        var state = GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .orbitalStations(List.of(station)).shipSalvageOrders(List.of(order)).build();

        state = advanceSalvageDay(state);

        assertTrue(state.shipSalvageOrders().isEmpty());
        assertTrue(state.fleets().getFirst().ships().getFirst().storedCargoKg().isEmpty());
        assertEquals(500, state.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-6);
    }

    @Test
    void automaticSalvageOrderWaitsWhenDeliveryStationLosesDockingService() {
        var design = new ShipDesign("blocked-salvager-design", "Blocked salvager", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_debris_salvage"), "steel", 0,
                1800, 500, 0, 0, 1000, 0, 0, false, false);
        var ship = new ShipInstance("blocked-salvager", design.id(), "terran", 1000, 0, 0,
                Map.of("steel", 500.0));
        var cargoModule = new StationModule("blocked-cargo", "Cargo storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "", 0, true, 0, 0, 10000, 0, 0, 0, 0, null, null, null);
        var station = new OrbitalStation("blocked-port", "Blocked port", "sol", "earth", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(cargoModule, dockingPort()), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var fleet = new Fleet("blocked-fleet", "Blocked fleet", "terran", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(FleetLocation.at(FleetLocation.Site.docked(station.id())));
        var order = new ShipSalvageOrder("terran", ship.id(), "wreck:blocked", station.id(),
                ShipSalvageOrder.Phase.TO_STATION, 0);
        var inaccessible = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), List.of(cargoModule));
        var state = GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .orbitalStations(List.of(inaccessible)).shipSalvageOrders(List.of(order)).build();

        state = advanceSalvageDay(state);

        assertEquals(ShipSalvageOrder.Phase.TO_STATION, state.shipSalvageOrders().getFirst().phase());
        assertEquals(500, state.fleets().getFirst().ships().getFirst().storedCargoKg().get("steel"), 1e-6);
        assertTrue(state.orbitalStations().getFirst().storedCargoKg().isEmpty());
    }

    @Test
    void automaticOrderWaitsForStorageSpaceThenResumesUnloading() {
        var design = new ShipDesign("waiting-salvager-design", "Waiting salvager", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_debris_salvage"), "steel", 0,
                1800, 500, 0, 0, 1000, 0, 0, false, false);
        var ship = new ShipInstance("waiting-salvager", design.id(), "terran", 1000, 0, 0, Map.of());
        var fleet = new Fleet("waiting-fleet", "Waiting fleet", "terran", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(FleetLocation.at(FleetLocation.Site.deepSpace()));
        var debris = new SpaceDebrisField("wreck:waiting", "vulkan", "foreign-design", "sol", "DEEP_SPACE",
                "system_space", 8000, Map.of("steel", 2000.0), List.of(), .2, 8000);
        var battle = new FleetEngagementRecord(1, "sol", "DEEP_SPACE", "system_space", "a", "terran",
                "b", "vulkan", "terran", List.of(), 1, null, List.of(), List.of(), List.of(), List.of(), List.of(debris));
        var cargoModule = new StationModule("waiting-cargo", "Cargo storage", StationModule.TYPE_STORAGE, 1,
                100, 0, 0, Map.of(), "", 0, true, 0, 0, 10000, 0, 0, 0, 0, null, null, null);
        var station = new OrbitalStation("waiting-port", "Waiting port", "sol", "earth", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(cargoModule, dockingPort()), Map.of("iron", 9900.0),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var state = GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .orbitalStations(List.of(station)).fleetEngagements(List.of(battle)).build();
        state = new StartShipSalvageOrderCommand("terran", ship.id(), debris.id(), station.id()).apply(state);

        state = advanceSalvageDay(state);
        assertEquals(ShipSalvageOrder.Phase.TO_STATION, state.shipSalvageOrders().getFirst().phase());
        assertEquals(400, state.fleets().getFirst().ships().getFirst().storedCargoKg().get("steel"), 1e-6);
        assertEquals(100, state.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-6);

        var roomOpened = state.orbitalStations().getFirst().withCargo(Map.of("iron", 9500.0, "steel", 100.0));
        state = state.toBuilder().orbitalStations(List.of(roomOpened)).build();
        state = advanceSalvageDay(state);
        assertEquals(ShipSalvageOrder.Phase.TO_WRECK, state.shipSalvageOrders().getFirst().phase());
        assertTrue(state.fleets().getFirst().ships().getFirst().storedCargoKg().isEmpty());
        assertEquals(500, state.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-6);
    }

    @Test
    void fullShipCanStartOrderAndAutomaticallyDeliverBeforeSalvaging() {
        var design = new ShipDesign("full-salvager-design", "Full salvager", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_debris_salvage"), "steel", 0,
                1800, 500, 0, 0, 1000, 0, 0, false, false);
        var ship = new ShipInstance("full-salvager", design.id(), "terran", 1000, 0, 0,
                Map.of("iron", 500.0));
        var fleet = new Fleet("full-fleet", "Full fleet", "terran", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(FleetLocation.at(FleetLocation.Site.deepSpace()));
        var debris = new SpaceDebrisField("wreck:full", "vulkan", "foreign-design", "sol", "DEEP_SPACE",
                "system_space", 8000, Map.of("steel", 2000.0), List.of(), .2, 8000);
        var battle = new FleetEngagementRecord(1, "sol", "DEEP_SPACE", "system_space", "a", "terran",
                "b", "vulkan", "terran", List.of(), 1, null, List.of(), List.of(), List.of(), List.of(), List.of(debris));
        var cargoModule = new StationModule("full-cargo", "Cargo storage", StationModule.TYPE_STORAGE, 1,
                100, 0, 0, Map.of(), "", 0, true, 0, 0, 10000, 0, 0, 0, 0, null, null, null);
        var station = new OrbitalStation("full-port", "Full port", "sol", "earth", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(cargoModule, dockingPort()), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var state = GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .orbitalStations(List.of(station)).fleetEngagements(List.of(battle)).build();
        var start = new StartShipSalvageOrderCommand("terran", ship.id(), debris.id(), station.id());
        assertTrue(start.validate(state), "A full hold should not prevent assigning an automatic salvage cycle");
        state = advanceSalvageDay(start.apply(state));
        assertEquals(ShipSalvageOrder.Phase.TO_WRECK, state.shipSalvageOrders().getFirst().phase());
        assertTrue(state.fleets().getFirst().ships().getFirst().storedCargoKg().isEmpty());
        assertEquals(500, state.orbitalStations().getFirst().storedCargoKg().get("iron"), 1e-6);

        state = advanceSalvageDay(state);
        assertEquals(ShipSalvageOrder.Phase.SALVAGING, state.shipSalvageOrders().getFirst().phase());
    }

    @Test
    void fleetsWithIndependentSalvageCyclesCannotBeMerged() {
        var firstShip = new ShipInstance("salvage-merge-a", "design-a", "terran", 1000, 0, 0, Map.of());
        var secondShip = new ShipInstance("salvage-merge-b", "design-b", "terran", 1000, 0, 0, Map.of());
        var first = new Fleet("salvage-merge-fleet-a", "Salvage A", "terran", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(firstShip)).withLocation(FleetLocation.at(FleetLocation.Site.deepSpace()));
        var second = new Fleet("salvage-merge-fleet-b", "Salvage B", "terran", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(secondShip)).withLocation(FleetLocation.at(FleetLocation.Site.deepSpace()));
        var firstOrder = new ShipSalvageOrder("terran", firstShip.id(), "wreck:a", "station:a",
                ShipSalvageOrder.Phase.SALVAGING, 0);
        var secondOrder = new ShipSalvageOrder("terran", secondShip.id(), "wreck:b", "station:b",
                ShipSalvageOrder.Phase.SALVAGING, 0);
        var state = GameState.builder().fleets(List.of(first, second))
                .shipSalvageOrders(List.of(firstOrder, secondOrder)).build();

        String problem = FleetOrganization.transferProblem(state, "terran", first.id(), second.id(), List.of(firstShip.id()));

        assertTrue(problem != null && problem.contains("conflicting automated work"));

        var tradeRoute = new TradeRoute("salvage-merge-route", "Trade route", "terran", "earth", "mars", "steel",
                100, 0, 1000, List.of(secondShip.id()), 0, true, TradeRoute.DELIVERING,
                100, 0, 0, 0, false, "Active", Map.of());
        var salvageAndTrade = GameState.builder().fleets(List.of(first, second))
                .shipSalvageOrders(List.of(firstOrder)).tradeRoutes(List.of(tradeRoute)).build();
        problem = FleetOrganization.transferProblem(salvageAndTrade, "terran", first.id(), second.id(), List.of(firstShip.id()));
        assertTrue(problem != null && problem.contains("conflicting automated work"),
                "Merging a salvager into a trading fleet must not divert its freighter");
    }

    private GameState advanceSalvageDay(GameState state) {
        GameState current = ShipSalvageOrderProcessor.beforeFleetMovement(state.withTurn(state.turn() + 1));
        var fleets = new FleetProcessor().processFleetMovements(current.fleets(), current.orbitalStations(),
                current.diplomaticRelations());
        return ShipSalvageOrderProcessor.afterFleetMovement(current.withFleets(fleets));
    }

    @Test
    void salvageUsesOnlyFreeCargoCapacityAndDockedShipCanDeliverRecoveredMaterials() {
        var design = new ShipDesign("salvager-design", "Salvager", "terran", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_debris_salvage"), "steel", 0, 1800, 5000, 0, 0, 1000,
                0, 0, false, false);
        var ship = new ShipInstance("salvager", design.id(), "terran", 1000, 0, 0, Map.of("copper", 4900.0));
        var independent = new IndependentShip(ship, "sol", 0, 0,
                FleetLocation.at(FleetLocation.Site.deepSpace()), "ALL");
        var debris = new SpaceDebrisField("wreck:partial", "vulkan", "foreign-design", "sol", "DEEP_SPACE",
                "system_space", 8000, Map.of("steel", 2000.0), List.of("rocket_engines"), .2, 8000);
        var battle = new FleetEngagementRecord(1, "sol", "DEEP_SPACE", "system_space", "a", "terran",
                "b", "vulkan", "terran", List.of(), 1, null, List.of(), List.of(), List.of(), List.of(), List.of(debris));
        var state = GameState.builder().shipDesigns(List.of(design)).independentShips(List.of(independent))
                .fleetEngagements(List.of(battle)).build();
        var salvage = new SalvageSpaceDebrisCommand(ship.id(), debris.id());

        assertTrue(salvage.validate(state));
        state = salvage.apply(state);
        assertEquals(100, state.independentShips().getFirst().ship().storedCargoKg().get("steel"), 1e-6);
        assertEquals(5000, state.independentShips().getFirst().ship().storedCargoKg().values()
                .stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        assertFalse(salvage.validate(state), "A full hold pauses salvage until cargo is delivered");

        var cargoModule = new StationModule("cargo", "Cargo storage", StationModule.TYPE_STORAGE, 1,
                100, 0, 0, Map.of(), "", 0, true, 0, 0, 10000, 0, 0, 0, 0, null, null, null);
        var station = new OrbitalStation("port", "Orbital port", "sol", "earth", "terran",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 5, List.of(cargoModule, dockingPort()), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var dockedShip = state.independentShips().getFirst().withFleetProxyState(
                state.independentShips().getFirst().asFleetProxy().withLocation(FleetLocation.at(FleetLocation.Site.docked(station.id()))));
        state = state.withIndependentShips(List.of(dockedShip)).toBuilder().orbitalStations(List.of(station)).build();
        var delivery = new DeliverShipCargoToStationCommand(ship.id(), station.id());

        assertTrue(delivery.validate(state));
        state = delivery.apply(state);
        assertTrue(state.independentShips().getFirst().ship().storedCargoKg().isEmpty());
        assertEquals(4900, state.orbitalStations().getFirst().storedCargoKg().get("copper"), 1e-6);
        assertEquals(100, state.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-6);

        var returned = state.independentShips().getFirst().withFleetProxyState(
                state.independentShips().getFirst().asFleetProxy()
                        .withLocation(FleetLocation.at(FleetLocation.Site.deepSpace())));
        state = state.withIndependentShips(List.of(returned));
        assertTrue(salvage.validate(state), "The ship can resume work after delivery and return to the wreck");
    }

    @Test
    void twoShipsWorkingTheSameWreckInOneTickConsumeUpdatedWreckStateSequentially() {
        var design = new ShipDesign("small-salvager-design", "Small salvager", "terran", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_debris_salvage"), "steel", 0, 1800, 500, 0, 0, 1000,
                0, 0, false, false);
        var first = new IndependentShip(new ShipInstance("salvager-a", design.id(), "terran", 1000, 0, 0, Map.of()),
                "sol", 0, 0, FleetLocation.at(FleetLocation.Site.deepSpace()), "ALL");
        var second = new IndependentShip(new ShipInstance("salvager-b", design.id(), "terran", 1000, 0, 0, Map.of()),
                "sol", 0, 0, FleetLocation.at(FleetLocation.Site.deepSpace()), "ALL");
        var debris = new SpaceDebrisField("wreck:shared", "vulkan", "foreign-design", "sol", "DEEP_SPACE",
                "system_space", 8000, Map.of("steel", 2000.0), List.of(), .2, 8000);
        var battle = new FleetEngagementRecord(1, "sol", "DEEP_SPACE", "system_space", "a", "terran",
                "b", "vulkan", "terran", List.of(), 1, null, List.of(), List.of(), List.of(), List.of(), List.of(debris));
        var state = GameState.builder().shipDesigns(List.of(design)).independentShips(List.of(first, second))
                .fleetEngagements(List.of(battle)).build();
        var queue = new CommandQueue();
        queue.submit(new SalvageSpaceDebrisCommand(first.id(), debris.id()));
        queue.submit(new SalvageSpaceDebrisCommand(second.id(), debris.id()));

        var result = queue.drainAndExecute(state);

        assertEquals(500, result.independentShips().get(0).ship().storedCargoKg().get("steel"), 1e-6);
        assertEquals(500, result.independentShips().get(1).ship().storedCargoKg().get("steel"), 1e-6);
        assertTrue(result.fleetEngagements().getFirst().debrisFields().isEmpty());
    }

    @Test
    void salvagesFromAnIndependentShipWithoutFleetMembership() {
        var design = new ShipDesign("independent-salvager-design", "Independent salvager", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_debris_salvage"), "steel", 0,
                1800, 5000, 0, 0, 1000, 0, 0, false, false);
        var ship = new ShipInstance("independent-salvager", design.id(), "terran", 1000, 0, 0, Map.of());
        var independent = new IndependentShip(ship, "sol", 0, 0,
                FleetLocation.at(FleetLocation.Site.deepSpace()), "ALL");
        var debris = new SpaceDebrisField("wreck:independent", "vulkan", "foreign-design", "sol", "DEEP_SPACE",
                "system_space", 8000, Map.of("steel", 2000.0), List.of("rocket_engines"), .2, 8000);
        var battle = new FleetEngagementRecord(1, "sol", "DEEP_SPACE", "system_space", "a", "terran",
                "b", "vulkan", "terran", List.of(), 1, null, List.of(), List.of(), List.of(), List.of(), List.of(debris));
        var project = new ResearchProject("research-rocket", "terran", "rocket_engines", true,
                0, 100, 1, 1);
        var state = GameState.builder().shipDesigns(List.of(design)).independentShips(List.of(independent))
                .fleetEngagements(List.of(battle)).researchProjects(List.of(project)).build();
        var command = new SalvageSpaceDebrisCommand(ship.id(), debris.id());

        assertTrue(command.validate(state));
        var result = command.apply(state);

        assertEquals(1000, result.independentShips().getFirst().ship().storedCargoKg().get("steel"));
        assertEquals(20, result.researchProjects().getFirst().accumulatedPoints());
        assertTrue(result.fleetEngagements().getFirst().debrisFields().isEmpty());
    }

    @Test
    void salvagesDataDefinedMaterialCapacityAndAddsOnlyPartialForeignResearchInsight() {
        var design = new ShipDesign("salvager-design", "Salvager", "terran", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_debris_salvage"), "steel", 0, 1800, 5000, 0, 0, 1000,
                0, 0, false, false);
        var ship = new ShipInstance("salvager", design.id(), "terran", 1000, 0, 0, Map.of());
        var fleet = new Fleet("salvage-fleet", "Salvage fleet", "terran", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(FleetLocation.at(FleetLocation.Site.deepSpace()));
        var debris = new SpaceDebrisField("wreck:foreign", "vulkan", "foreign-design", "sol", "DEEP_SPACE",
                "system_space", 8000, Map.of("steel", 2000.0), List.of("rocket_engines"), .2, 8000);
        var battle = new FleetEngagementRecord(1, "sol", "DEEP_SPACE", "system_space", "a", "terran",
                "b", "vulkan", "terran", List.of(), 1, null, List.of(), List.of(), List.of(), List.of(), List.of(debris));
        var project = new ResearchProject("research-rocket", "terran", "rocket_engines", true,
                0, 100, 1, 1);
        var state = GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .fleetEngagements(List.of(battle)).researchProjects(List.of(project)).build();
        var command = new SalvageSpaceDebrisCommand("salvager", debris.id());
        assertEquals(1, state.fleetEngagements().getFirst().debrisFields().size());
        assertEquals("sol", state.fleets().getFirst().currentSystemId());
        assertEquals("salvager-design", state.fleets().getFirst().ships().getFirst().designId());
        var salvageModule = ShipComponentCatalog.module("mod_debris_salvage");
        assertNotNull(salvageModule);
        assertEquals(10000, salvageModule.operationalStats().get("debrisSalvageCapacityKgPerDay"));

        assertTrue(command.validate(state));
        var result = command.apply(state);

        assertEquals(1000, result.fleets().getFirst().ships().getFirst().storedCargoKg().get("steel"));
        assertEquals(20, result.researchProjects().getFirst().accumulatedPoints());
        assertTrue(result.fleetEngagements().getFirst().debrisFields().isEmpty());
    }
}
