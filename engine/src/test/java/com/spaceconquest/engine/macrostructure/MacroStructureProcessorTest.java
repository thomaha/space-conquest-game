package com.spaceconquest.engine.macrostructure;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.ship.ShipyardTechnology;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MacroStructureProcessorTest {

    private MacroStructureProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new MacroStructureProcessor();
    }

    @Test
    void testStationRequiresActiveControlModule() {
        StationModule offlineControl = new StationModule(
                "mod_ctrl_1", "Control Room", StationModule.TYPE_CONTROL,
                6, 12000.0, 50.0, 0.0, Map.of(), "bureaucrat", 5, false
        );
        OrbitalStation station = new OrbitalStation(
                "station_1", "Alpha Station", "sol", "earth",
                "terran_confederation", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 50,
                List.of(offlineControl), Map.of(), 0.0, 0.0,
                500.0, 500.0, 1000.0, 1000.0, "steel", 5.0, true
        );

        MacroStructureProcessor.StationTurnResult result = processor.processOrbitalStation(station, 0.05);
        assertNotNull(result.updatedStation());
        assertFalse(result.updatedStation().isOperational());
    }

    @Test
    void stationConsumesEachConstructionMaterialInItsMaintenanceReserve() {
        var control = new StationModule("control", "Control module", StationModule.TYPE_CONTROL,
                1, 1_000, 0, 0, Map.of(), "technician", 1, false);
        var empty = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 4, List.of(control), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, false);
        var requirements = OrbitalStationMaintenance.dailyMaterialRequirements(empty);
        var cargo = new java.util.HashMap<String, Double>();
        requirements.forEach((material, kg) -> cargo.put(material, kg * 2));
        var station = empty.withCargo(cargo);

        var result = processor.processOrbitalStation(station, 0);

        requirements.forEach((material, kg) -> assertEquals(kg, result.updatedStation().storedCargoKg().get(material), 1e-9));
    }

    @Test
    void testStationPowerDeficitShedsNonEssentialLoads() {
        StationModule control = new StationModule(
                "mod_ctrl_1", "Control Room", StationModule.TYPE_CONTROL,
                6, 12000.0, 50.0, 0.0, Map.of(), "bureaucrat", 5, true
        );
        StationModule lowPower = new StationModule(
                "mod_pwr_1", "Solar Panel", StationModule.TYPE_POWER,
                10, 5000.0, 0.0, 60.0, Map.of(), "technician", 1, true
        );
        StationModule heavyFoundry = new StationModule(
                "mod_foundry_1", "Heavy Foundry", StationModule.TYPE_METALLURGY_FOUNDRY,
                16, 48000.0, 200.0, 0.0, Map.of(), "industrial_worker", 10, true
        );

        OrbitalStation station = new OrbitalStation(
                "station_1", "Alpha Station", "sol", "earth",
                "terran_confederation", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 50,
                List.of(control, lowPower, heavyFoundry), Map.of(), 60.0, 250.0,
                500.0, 500.0, 1000.0, 1000.0, "steel", 5.0, true
        );

        MacroStructureProcessor.StationTurnResult result = processor.processOrbitalStation(station, 0.05);
        assertTrue(result.updatedStation().isOperational());

        // Foundry should be offline due to power deficit
        StationModule updatedFoundry = result.updatedStation().modules().stream()
                .filter(m -> m.id().equals("mod_foundry_1"))
                .findFirst()
                .orElse(null);
        assertNotNull(updatedFoundry);
        assertFalse(updatedFoundry.isOnline());
    }

    @Test
    void legacyFoundryModuleDoesNotCreateFreeMaterialOutput() {
        StationModule control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 0, 0, Map.of(), "technician", 0, true);
        StationModule foundry = new StationModule("foundry", "Unlinked foundry",
                StationModule.TYPE_METALLURGY_FOUNDRY, 2, 100, 10, 0,
                Map.of(), "industrial_worker", 4, true);
        OrbitalStation station = new OrbitalStation("station", "Station", "sol", "orbit", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(control, foundry), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);

        var result = processor.processOrbitalStation(station, 0.05);

        assertTrue(result.producedMaterialsKg().isEmpty());
    }

    @Test
    void chargedStationBatteryKeepsNonessentialModulesOnlineThroughDailyDeficit() {
        StationModule control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100, 50, 0, Map.of(), "technician", 0, true);
        StationModule generator = new StationModule("generator", "Generator", StationModule.TYPE_POWER,
                1, 100, 0, 60, Map.of(), "technician", 0, true);
        StationModule commerce = new StationModule("commerce", "Commerce", StationModule.TYPE_COMMERCE,
                1, 100, 20, 0, Map.of(), "bureaucrat", 1, true);
        StationModule battery = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_power_storage").module();
        OrbitalStation station = new OrbitalStation("station", "Station", "sol", "earth", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20,
                List.of(control, generator, commerce, battery), Map.of(), 60, 72,
                0, 0, 100, 100, "steel", 1, true);

        var withoutCharge = processor.processOrbitalStation(station, 0, List.of(), 0).updatedStation();
        assertFalse(withoutCharge.modules().stream().filter(module -> module.id().equals("commerce"))
                .findFirst().orElseThrow().isOnline());

        var withCharge = processor.processOrbitalStation(station, 0, List.of(), 288).updatedStation();
        assertTrue(withCharge.modules().stream().filter(module -> module.id().equals("commerce"))
                .findFirst().orElseThrow().isOnline());
    }

    @Test
    void orbitalFissionReactorBurnsDeliveredFuelForItsRatedOutput() {
        StationModule control = new StationModule("ctrl", "Control", StationModule.TYPE_CONTROL,
                1, 100, 0, 0, Map.of(), "technician", 0, true);
        StationModule reactor = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_fission_reactor").module().withPayroll(8, 0);
        OrbitalStation station = new OrbitalStation("station", "Station", "sol", "orbit", "empire",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(control, reactor), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 1, true).addFuel(Map.of("refined_uranium", 20.0));

        var result = processor.processOrbitalStation(station, 0.05);

        assertEquals(10_000, result.updatedStation().currentPowerGenerationKw(), 1e-9);
        assertEquals(10, result.updatedStation().storedFuelKg().get("refined_uranium"), 1e-9);
    }

    @Test
    void testCommerceModuleRequiresCivilianHangar() {
        StationModule control = new StationModule(
                "mod_ctrl_1", "Control Room", StationModule.TYPE_CONTROL,
                6, 12000.0, 50.0, 0.0, Map.of(), "bureaucrat", 5, true
        );
        StationModule power = new StationModule(
                "mod_pwr_1", "Fusion Core", StationModule.TYPE_POWER,
                10, 20000.0, 0.0, 500.0, Map.of(), "technician", 4, true
        );
        StationModule commerce = new StationModule(
                "mod_comm_1", "Trade Terminal", StationModule.TYPE_COMMERCE,
                8, 14000.0, 20.0, 0.0, Map.of(), "bureaucrat", 3, true
        );

        // Without civilian hangar -> 0 tariff collected
        OrbitalStation stationNoHangar = new OrbitalStation(
                "station_1", "Alpha Station", "sol", "earth",
                "terran_confederation", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 50,
                List.of(control, power, commerce), Map.of(), 500.0, 70.0,
                500.0, 500.0, 1000.0, 1000.0, "steel", 5.0, true
        );
        MacroStructureProcessor.StationTurnResult res1 = processor.processOrbitalStation(stationNoHangar, 0.05);
        assertEquals(0.0, res1.collectedTariffCredits(), 0.001);

        // With civilian hangar -> tariff collected
        StationModule hangar = new StationModule(
                "mod_hangar_1", "Civilian Berths", StationModule.TYPE_CIVILIAN_HANGAR,
                12, 28000.0, 30.0, 0.0, Map.of(), "technician", 5, true
        );
        OrbitalStation stationWithHangar = new OrbitalStation(
                "station_1", "Alpha Station", "sol", "earth",
                "terran_confederation", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 50,
                List.of(control, power, commerce, hangar), Map.of(), 500.0, 100.0,
                500.0, 500.0, 1000.0, 1000.0, "steel", 5.0, true
        );
        MacroStructureProcessor.StationTurnResult res2 = processor.processOrbitalStation(stationWithHangar, 0.05);
        assertTrue(res2.collectedTariffCredits() > 0.0);
    }

    @Test
    void testSpaceElevatorLaunchCostDiscount() {
        SpaceElevator elevator = new SpaceElevator(
                "elevator_earth", "earth", "terran_confederation",
                100000.0, 0.95, 100.0, true
        );

        double standardGravityCost = 10000.0;
        double discountedCost = processor.calculateDiscountedLaunchCost(elevator, standardGravityCost);

        assertEquals(500.0, discountedCost, 0.001); // 95% discount -> 500 credits
    }

    @Test
    void testConstructionDeploymentProgression() {
        ConstructionDeploymentProject project = new ConstructionDeploymentProject(
                "proj_station_1", "", "sol", "mars",
                ConstructionDeploymentProject.TYPE_ORBITAL_STATION, 1.0, 2.0,
                "terran_confederation", Map.of("mod_orbital_construction_module", 5000.0),
                Map.of("mod_orbital_construction_module", 5000.0), "Test station",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, null, null, 20, "steel", 5.0, 0, false
        );

        MacroStructureProcessor.ConstructionTurnResult result = processor.advanceConstructionProjects(
                List.of(project), "terran_confederation"
        );

        assertEquals(0, result.remainingProjects().size());
        assertEquals(1, result.newlyCompletedStations().size());
        assertEquals("mars", result.newlyCompletedStations().getFirst().planetOrbitId());
    }

    @Test
    void completedStationCapturesOnlyItsDataDefinedFrameAndArmorMaterials() {
        var blueprint = ShipyardTechnology.stationBlueprint("standard_orbital_station");
        var frameBill = blueprint.frameAndArmorMaterialsKg(20, "formed_ship_structure", "steel", 5);
        var totalBill = new java.util.HashMap<>(frameBill);
        ShipyardTechnology.yard(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY)
                .materialsKg().forEach((material, kg) -> totalBill.merge(material, kg, Double::sum));
        var project = new ConstructionDeploymentProject("built-station", "", "sol", "earth",
                ConstructionDeploymentProject.TYPE_ORBITAL_STATION, 0, 1, "emp", totalBill,
                totalBill, "Built station", OrbitalStation.OWNERSHIP_PUBLIC_STATE, null, null,
                20, "steel", 5, 0, false, 500.0, "standard_orbital_station", totalBill,
                "formed_ship_structure").withOrbitalYardMethod(
                ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT);

        var completed = processor.advanceConstructionProjects(GameState.builder()
                .constructionProjects(List.of(project)).build());

        assertEquals(frameBill, completed.orbitalStations().getFirst().constructionMaterialSourcesKg());
        var recovery = completed.constructionProjects().getFirst();
        assertEquals(1_250.0, recovery.stagedMaterialsKg()
                .get("mod_orbital_construction_module"), 1e-9);
        assertEquals(1_250.0, recovery.recyclableMaterialsKg()
                .get("orbital_construction_scrap"), 1e-9);
    }

    @Test
    void firstCommerceModuleCreatesAnEmptyMarketWithExternalStorageCapacity() {
        StationModule control = new StationModule("control", "Control", StationModule.TYPE_CONTROL,
                1, 100.0, 0.0, 0.0, Map.of(), "technician", 0, true);
        StationModule power = new StationModule("power", "Power", StationModule.TYPE_POWER,
                1, 100.0, 0.0, 100.0, Map.of(), "technician", 0, true);
        OrbitalStation first = new OrbitalStation("first", "First base", "sys", "planet",
                "emp", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(control, power),
                Map.of(), 100.0, 0.0, 0.0, 0.0, 100.0, 100.0, "steel", 1.0, true);
        OrbitalStation second = new OrbitalStation("second", "Second base", "sys", "planet",
                "emp", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(control, power),
                Map.of(), 100.0, 0.0, 0.0, 0.0, 100.0, 100.0, "steel", 1.0, true);
        CommercialHub home = new CommercialHub("home", "planet", 0.05, 1000.0,
                100.0, 10.0, Map.of("refined_iron", new MarketOrder("refined_iron",
                100.0, 20.0, 2.0, 0.0)));
        StationModule commerce = new StationModule("commerce", "Commerce", StationModule.TYPE_COMMERCE,
                1, 100.0, 0.0, 0.0, Map.of(), "technician", 0, true);
        ConstructionDeploymentProject moduleProject = new ConstructionDeploymentProject("module",
                "", "sys", "planet", ConstructionDeploymentProject.TYPE_STATION_MODULE,
                0.0, 1.0, "emp", Map.of(), Map.of(), "Commerce", first.ownershipType(),
                first.id(), commerce, 0, "steel", 1.0, 0.0, false);
        GameState state = GameState.builder()
                .solarSystems(List.of(new SolarSystem("sys", "System", "", 0, 0, 0,
                        1, 1, "yellow", List.of(new Planet("planet", "Planet", "", 1,
                        1, 1, 0, 1, "terrestrial", "", false, 0, List.of(), List.of(),
                        List.of())), List.of())))
                .commercialHubs(List.of(home)).orbitalStations(List.of(first, second))
                .constructionProjects(List.of(moduleProject)).build();

        GameState completed = processor.advanceConstructionProjects(state);
        assertEquals(1, completed.commercialHubs().stream()
                .filter(hub -> "first".equals(hub.entityId()) || "second".equals(hub.entityId()))
                .count());
        CommercialHub orbitalHub = completed.commercialHubs().stream()
                .filter(hub -> "first".equals(hub.entityId())).findFirst().orElseThrow();
        assertTrue(orbitalHub.activeOrders().isEmpty());
        assertEquals(0.0, orbitalHub.currentStoredWeightKg(), 0.000001);
        assertEquals(0.0, orbitalHub.storageCapacityKg(), 0.000001);
        ConstructionDeploymentProject duplicateModule = new ConstructionDeploymentProject("module-2",
                "", "sys", "planet", ConstructionDeploymentProject.TYPE_STATION_MODULE,
                0.0, 1.0, "emp", Map.of(), Map.of(), "Commerce", second.ownershipType(),
                second.id(), commerce, 0, "steel", 1.0, 0.0, false);
        GameState withSecondModule = completed.withConstructionProjects(List.of(duplicateModule));
        GameState afterSecond = processor.advanceConstructionProjects(withSecondModule);
        assertEquals(1, afterSecond.commercialHubs().stream()
                .filter(hub -> hub.entityId().equals("first") || hub.entityId().equals("second"))
                .count());

        var storageTemplate = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("external_ware_storage");
        var storageProject = new ConstructionDeploymentProject("storage", "", "sys", "planet",
                ConstructionDeploymentProject.TYPE_STATION_MODULE, 0.0, 1.0, "emp", Map.of(), Map.of(),
                storageTemplate.module().name(), first.ownershipType(), first.id(), storageTemplate.module(),
                0, "steel", 1.0, 0.0, false);
        var withStorage = processor.advanceConstructionProjects(completed.withConstructionProjects(List.of(storageProject)));
        var expandedHub = withStorage.commercialHubs().stream()
                .filter(hub -> "first".equals(hub.entityId())).findFirst().orElseThrow();
        assertEquals(500_000.0, expandedHub.storageCapacityKg(), 0.000001);
        assertEquals(0.0, expandedHub.currentStoredWeightKg(), 0.000001);
    }

    @Test
    void staffedAssemblyModuleDoublesOrbitalStationExpansionWork() {
        var assemblyCapability = com.spaceconquest.engine.ship.ShipyardTechnology
                .yard(StationModule.TYPE_COMPONENT_ASSEMBLY);
        assertNotNull(assemblyCapability);
        var assembly = assemblyCapability.module(StationModule.TYPE_COMPONENT_ASSEMBLY).withPayroll(50, 50);
        var station = new OrbitalStation("station", "Orbital station", "sys", "planet", "emp",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(assembly), Map.of(), 50, 50,
                0, 0, 100, 100, "steel", 1, true);
        var planned = new StationModule("planned", "Planned module", StationModule.TYPE_POWER,
                1, 100, 0, 0, Map.of(), "engineer", 0, true);
        var project = new ConstructionDeploymentProject("expansion", "", "sys", "planet",
                ConstructionDeploymentProject.TYPE_STATION_MODULE, 0, 3, "emp", Map.of(), Map.of(),
                "Planned module", station.ownershipType(), station.id(), planned, 0, "steel", 1, 0, false);
        var state = GameState.builder().orbitalStations(List.of(station)).constructionProjects(List.of(project)).build();

        var progressed = processor.advanceConstructionProjects(state);

        assertEquals(2, progressed.constructionProjects().getFirst().accumulatedProgressTurns(), 1e-9);
    }

    @Test
    void completedFrameExpansionAddsSlotsAndProportionalHullWithoutHealingPriorDamage() {
        var blueprint = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationBlueprint("standard_orbital_station");
        var yard = com.spaceconquest.engine.ship.ShipyardTechnology
                .yard(com.spaceconquest.engine.ship.ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        var frameBill = blueprint.frameAndArmorMaterialsKg(1, "steel", "steel", 5);
        var totalBill = new java.util.HashMap<>(frameBill);
        yard.materialsKg().forEach((material, kg) -> totalBill.merge(material, kg, Double::sum));
        var station = new OrbitalStation("station", "Orbital station", "sys", "planet", "emp",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 30, List.of(), Map.of(), 0, 0,
                0, 0, 50_000, 100_000, "steel", 5, true);
        var project = new ConstructionDeploymentProject("frame-expansion", "", "sys", "planet",
                ConstructionDeploymentProject.TYPE_STATION_FRAME_EXPANSION, 0, 1, "emp",
                totalBill, totalBill, station.name(), station.ownershipType(), station.id(),
                null, 31, station.armorMaterialId(), station.armorThicknessCm(), 0, false,
                500.0, "standard_orbital_station", totalBill, "steel");
        var state = GameState.builder().orbitalStations(List.of(station))
                .constructionProjects(List.of(project)).build();

        var expanded = processor.advanceConstructionProjects(state).orbitalStations().getFirst();

        double addedHull = blueprint.hullHealth() / blueprint.occupiedSlots();
        assertEquals(31, expanded.totalSlots());
        assertEquals(100_000 + addedHull, expanded.maxHullHealth(), 1e-6);
        assertEquals(50_000 + addedHull / 2, expanded.currentHullHealth(), 1e-6);
        assertEquals(frameBill, expanded.constructionMaterialSourcesKg());
    }

    @Test
    void pendingStationBuildRetainsSelectedFrameMaterialWhileWaitingForAssemblyYardStock() {
        var project = new ConstructionDeploymentProject("station-build", "", "sol", "earth",
                ConstructionDeploymentProject.TYPE_ORBITAL_STATION, 0, 10, "emp",
                Map.of("formed_carbon_fiber_structure", 100_000.0), Map.of(), "Station",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, null, null, 40, "steel", 5, 0, false,
                500.0, "standard_orbital_station", Map.of(), "formed_carbon_fiber_structure");
        var state = GameState.builder().constructionProjects(List.of(project)).build();

        var waiting = processor.advanceConstructionProjects(state).constructionProjects().getFirst();

        assertEquals("formed_carbon_fiber_structure", waiting.structuralMaterialId());
    }

    @Test
    void releaseOrderUnloadsCargoAndPreservesFleetState() {
        GameState result = completeConstructorProject(
                ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_RELEASE);

        assertTrue(result.constructionProjects().isEmpty(), result.constructionProjects().toString());
        assertEquals(1, result.fleets().size());
        var ship = result.fleets().getFirst().ships().getFirst();
        assertTrue(ship.storedCargoKg().isEmpty());
        assertEquals("GUARD", result.fleets().getFirst().fleetStance());
        assertEquals(new com.spaceconquest.engine.ship.FleetGuardOrder(
                        com.spaceconquest.engine.ship.FleetGuardOrder.TargetType.BODY, "earth", "sol",
                        FleetLocation.Site.orbit("earth")), result.fleets().getFirst().guardOrder());
        assertEquals(500.0, result.orbitalStations().getFirst().storedCargoKg().get("sawn_timber"), 1e-9);
    }

    @Test
    void releaseOrderKeepsReusableConstructionModuleWithCarrier() {
        GameState result = completeConstructorProject(
                ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_RELEASE,
                "asteroid_mining_station", com.spaceconquest.engine.industry.OreInventory.empty(), true);

        String moduleId = ShipyardTechnology.reusableConstructionModuleId();
        assertEquals(ShipyardTechnology.reusableConstructionModuleMassKg(),
                result.fleets().getFirst().ships().getFirst().storedCargoKg().get(moduleId), 1e-9);
        assertFalse(result.orbitalStations().getFirst().storedCargoKg().containsKey(moduleId));
    }

    @Test
    void consumeOrderRecoversConstructorMaterialsAndRemovesShip() {
        GameState result = completeConstructorProject(
                ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_CONSUME);

        assertTrue(result.fleets().isEmpty());
        assertTrue(result.constructionProjects().isEmpty(), result.constructionProjects().toString());
        assertEquals(500.0, result.orbitalStations().getFirst().storedCargoKg().get("sawn_timber"), 1e-9);
        assertTrue(result.orbitalStations().getFirst().storedCargoKg().get("steel") >= 10_000.0);
    }

    @Test
    void constructorDispositionWaitsUntilCommittedFreightIsDelivered() {
        var yard = ShipyardTechnology.yard(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        var ship = new ShipInstance("constructor", "constructor_design", "emp", 100, 0, 0,
                Map.of("sawn_timber", 500.0, "cannon_round", 9.0));
        var fleet = new Fleet("builder-fleet", "Builder", "emp", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.orbit("earth")));
        var design = new ShipDesign("constructor_design", "Construction carrier", "emp",
                ShipRole.CARGO_TRANSPORT, "steel", List.of(), "steel", 0, 10_000, 250_000,
                0, 1, 0, 0, true, false);
        var project = new ConstructionDeploymentProject("constructor-project", "constructor", "sol", "earth",
                ConstructionDeploymentProject.TYPE_ORBITAL_STATION, 0, 1, "emp", yard.materialsKg(), yard.materialsKg(),
                "Mining base", OrbitalStation.OWNERSHIP_PUBLIC_STATE, null, null, 100, "steel", 5,
                0, false, 500.0, "asteroid_mining_station", Map.of(), "formed_ship_structure")
                .withDeliveryOrder(ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_CONSUME);
        var route = new com.spaceconquest.engine.logistics.TradeRoute("route", "Freight", "emp", "a", "b",
                "cannon_round", 9, 0, 100, List.of(ship.id()), 0, true,
                com.spaceconquest.engine.logistics.TradeRoute.DELIVERING, 9, 0, 0, 0,
                false, "", Map.of("cannon_round", new com.spaceconquest.engine.logistics.TradeCargo(9, 90)));
        var earth = new Planet("earth", "Earth", "", 5.972e24, 9.81, 149_597_870, 0, 12_742,
                "terrestrial", "breathable", true, 1, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.98847e30, 1.3927e6,
                "Yellow", List.of(earth), List.of());
        var state = GameState.builder().solarSystems(List.of(system)).fleets(List.of(fleet))
                .shipDesigns(List.of(design)).constructionProjects(List.of(project)).tradeRoutes(List.of(route)).build();

        var result = processor.advanceConstructionProjects(state);

        assertEquals(1, result.fleets().size());
        assertEquals(9, result.fleets().getFirst().ships().getFirst().storedCargoKg().get("cannon_round"));
        assertEquals(1, result.constructionProjects().size());
        assertTrue(result.orbitalStations().getFirst().storedCargoKg().isEmpty());
    }

    @Test
    void consumeOrderPreservesConstructorOreAssays() {
        var ore = new com.spaceconquest.engine.industry.OreInventory(List.of(
                new com.spaceconquest.engine.industry.OreLot("nickel_ore", "belt-vein", 100,
                        new com.spaceconquest.engine.industry.OreAssay(Map.of("Ni", 75.0, "Fe", 25.0)))));
        GameState result = completeConstructorProject(
                ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_CONSUME,
                "asteroid_mining_station", ore);

        var station = result.orbitalStations().getFirst();
        assertEquals(100.0, station.storedCargoKg().get("nickel_ore"), 1e-9);
        assertEquals(100.0, station.storedOreInventory().massKg("nickel_ore"), 1e-9);
        assertEquals(Map.of("Ni", 75.0, "Fe", 25.0),
                        station.storedOreInventory().assay("nickel_ore", 100).massPercent());
    }

    @Test
    void completedMiningStationStoresRecoveredOreWithoutDoubleCountingIt() {
        var ore = new com.spaceconquest.engine.industry.OreInventory(List.of(
                new com.spaceconquest.engine.industry.OreLot("nickel_ore", "belt-vein", 100,
                        new com.spaceconquest.engine.industry.OreAssay(Map.of("Ni", 75.0, "Fe", 25.0)))));
        GameState result = completeConstructorProject(
                ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_RELEASE,
                "asteroid_mining_station", ore);

        var stored = result.orbitalStations().getFirst();
        assertTrue(result.constructionProjects().isEmpty());
        assertEquals(100.0, stored.storedCargoKg().get("nickel_ore"), 1e-9);
        assertEquals(100.0, stored.storedOreInventory().massKg("nickel_ore"), 1e-9);
        assertEquals(75.0, stored.storedOreInventory().assay("nickel_ore", 100)
                .massPercent().get("Ni"), 1e-9);
    }

    @Test
    void requiredMaterialsOnlyLeavesSurplusAboard() {
        GameState result = completeConstructorProject(
                ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY);

        assertTrue(result.constructionProjects().isEmpty());
        assertEquals(500.0, result.fleets().getFirst().ships().getFirst().storedCargoKg().get("sawn_timber"), 1e-9);
        assertTrue(result.orbitalStations().getFirst().storedCargoKg().isEmpty());
    }

    @Test
    void constructorStockWaitsInCompletedProjectWhenStationHasNoStorage() {
        GameState result = completeConstructorProject(
                ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_RELEASE,
                "standard_orbital_station");

        assertEquals(500.0, result.constructionProjects().getFirst().stagedMaterialsKg()
                .get("sawn_timber"), 1e-9);
        assertTrue(result.orbitalStations().getFirst().storedCargoKg().isEmpty());
        assertTrue(result.fleets().getFirst().ships().getFirst().storedCargoKg().isEmpty());
    }

    @Test
    void completedConstructorMaterialBacklogSurvivesCurrentFormatSaveReload() throws Exception {
        var recoveredOre = new com.spaceconquest.engine.industry.OreInventory(List.of(
                new com.spaceconquest.engine.industry.OreLot("nickel_ore", "belt-vein", 12,
                        new com.spaceconquest.engine.industry.OreAssay(Map.of("Ni", 80.0, "Fe", 20.0)))));
        var project = new ConstructionDeploymentProject("backlog", "", "sol", "belt",
                ConstructionDeploymentProject.TYPE_ORBITAL_STATION, 1, 1, "emp",
                Map.of(), Map.of(), "Mining base", "PRIVATE", null, null, 0,
                "steel", 0, 0, true).withDeliveryOrder(
                ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_CONSUME)
                .withOrbitalYardMethod(ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT)
                .withDeliveryState(true, Map.of("steel", 40.0, "nickel_ore", 12.0),
                        Map.of("steel_scrap", 25.0), recoveredOre);
        var state = GameState.builder().constructionProjects(List.of(project)).build();
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var saved = com.spaceconquest.engine.SaveGame.fromGameState(state, "now", 1, "now");

        GameState restored = mapper.readValue(mapper.writeValueAsString(saved),
                com.spaceconquest.engine.SaveGame.class).toGameState(1, "RUNNING");

        var restoredProject = restored.constructionProjects().getFirst();
        assertEquals(project.constructorDeliveryOrder(), restoredProject.constructorDeliveryOrder());
        assertEquals(project.orbitalYardMethod(), restoredProject.orbitalYardMethod());
        assertEquals(Map.of("steel", 40.0, "nickel_ore", 12.0), restoredProject.stagedMaterialsKg());
        assertEquals(Map.of("steel_scrap", 25.0), restoredProject.recyclableMaterialsKg());
        assertEquals(12.0, restoredProject.recoveredOreInventory().massKg("nickel_ore"), 1e-9);

        var storage = ShipyardTechnology.stationModuleTemplate("external_ware_storage").module();
        var station = new OrbitalStation("station_backlog", "Mining base", "sol", "belt", "emp",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(storage), Map.of(), 0, 0,
                0, 0, 100, 100, "steel", 0, true);
        var withStorage = restored.toBuilder().orbitalStations(List.of(station)).build();
        GameState drained = processor.advanceConstructionProjects(withStorage);

        assertTrue(drained.constructionProjects().isEmpty());
        assertEquals(40.0, drained.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-9);
        assertEquals(12.0, drained.orbitalStations().getFirst().storedCargoKg().get("nickel_ore"), 1e-9);
        assertEquals(25.0, drained.orbitalStations().getFirst().storedCargoKg().get("steel_scrap"), 1e-9);
        assertEquals(80.0, drained.orbitalStations().getFirst().storedOreInventory()
                .assay("nickel_ore", 12).massPercent().get("Ni"), 1e-9);
    }

    private GameState completeConstructorProject(
            ConstructionDeploymentProject.ConstructorDeliveryOrder order) {
        return completeConstructorProject(order, "asteroid_mining_station");
    }

    private GameState completeConstructorProject(
            ConstructionDeploymentProject.ConstructorDeliveryOrder order, String blueprintId) {
        return completeConstructorProject(order, blueprintId,
                com.spaceconquest.engine.industry.OreInventory.empty());
    }

    private GameState completeConstructorProject(ConstructionDeploymentProject.ConstructorDeliveryOrder order,
            String blueprintId, com.spaceconquest.engine.industry.OreInventory oreInventory) {
        return completeConstructorProject(order, blueprintId, oreInventory, false);
    }

    private GameState completeConstructorProject(ConstructionDeploymentProject.ConstructorDeliveryOrder order,
            String blueprintId, com.spaceconquest.engine.industry.OreInventory oreInventory,
            boolean carriesReusableConstructionModule) {
        var yard = ShipyardTechnology.yard(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        var cargo = new java.util.HashMap<String, Double>();
        cargo.put("sawn_timber", 500.0);
        if (carriesReusableConstructionModule)
            cargo.put(ShipyardTechnology.reusableConstructionModuleId(),
                    ShipyardTechnology.reusableConstructionModuleMassKg());
        oreInventory.lots().forEach(lot -> cargo.merge(lot.materialId(), lot.massKg(), Double::sum));
        var ship = new ShipInstance("constructor", "constructor_design", "emp", 100, 0, 0, cargo)
                .withOreInventory(oreInventory);
        var fleet = new Fleet("builder-fleet", "Builder", "emp", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.orbit("earth")));
        if (order == ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_RELEASE)
            fleet = fleet.withGuardOrder(new com.spaceconquest.engine.ship.FleetGuardOrder(
                    com.spaceconquest.engine.ship.FleetGuardOrder.TargetType.BODY, "earth", "sol",
                    FleetLocation.Site.orbit("earth")));
        var design = new ShipDesign("constructor_design", "Construction carrier", "emp",
                ShipRole.CARGO_TRANSPORT, "steel", List.of(), "steel", 0, 10_000, 250_000,
                0, 1, 0, 0, true, false);
        var project = new ConstructionDeploymentProject("constructor-project", "constructor", "sol", "earth",
                ConstructionDeploymentProject.TYPE_ORBITAL_STATION, 0, 1, "emp", yard.materialsKg(), yard.materialsKg(),
                "Mining base", OrbitalStation.OWNERSHIP_PUBLIC_STATE, null, null, 100, "steel", 5,
                0, false, 500.0, blueprintId, Map.of(), "formed_ship_structure")
                .withDeliveryOrder(order);
        var earth = new Planet("earth", "Earth", "", 5.972e24, 9.81, 149_597_870, 0, 12_742,
                "terrestrial", "breathable", true, 1, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.98847e30, 1.3927e6,
                "Yellow", List.of(earth), List.of());
        var state = GameState.builder().solarSystems(List.of(system)).fleets(List.of(fleet))
                .shipDesigns(List.of(design)).constructionProjects(List.of(project)).build();

        return processor.advanceConstructionProjects(state);
    }
}
