package com.spaceconquest.control;

import com.spaceconquest.control.command.RefuelShipFromStationCommand;
import com.spaceconquest.control.command.StoreShipFuelAtStationCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameClock;
import com.spaceconquest.engine.SaveGameManager;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.io.TempDir;

class OrbitalStationFuelingTest {
    @TempDir Path saveDirectory;

    @Test void starterDockingPortAllowsOneShipAtATime() throws Exception {
        var state = new com.spaceconquest.engine.GalaxyGenerator().generateGameState(
                1, 1, com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT);
        var station = state.orbitalStations().getFirst();
        var occupyingFleet = state.fleets().stream().filter(item ->
                item.location().isAt(FleetLocation.Site.docked(station.id()))).findFirst().orElseThrow();
        assertEquals(1L, station.modules().stream().filter(module ->
                StationModule.TYPE_DOCKING_PORT.equalsIgnoreCase(module.type())).count());
        var incoming = new Fleet("incoming", "Incoming shuttle", occupyingFleet.ownerEntityId(),
                occupyingFleet.currentSystemId(), "", 0, 0, 0, false, "PASSIVE",
                List.of(copyShip(occupyingFleet.ships().getFirst(), "incoming-ship")),
                FleetLocation.at(FleetLocation.Site.orbit(station.planetOrbitId())));

        assertFalse(com.spaceconquest.engine.ship.StationDockingCapacity.hasBerth(state, station, incoming));
        var reservedApproach = incoming.withLocation(incoming.location().depart(
                FleetLocation.Site.docked(station.id()), 1));
        var inboundState = state.withFleets(List.of(reservedApproach));
        assertFalse(com.spaceconquest.engine.ship.StationDockingCapacity.hasBerth(
                inboundState, station, occupyingFleet));
        var departed = state.withFleets(state.fleets().stream().filter(item ->
                !item.id().equals(occupyingFleet.id())).toList());
        assertTrue(com.spaceconquest.engine.ship.StationDockingCapacity.hasBerth(departed, station, incoming));
    }

    @Test void eachOnlineDockingPortAddsOneShipBerth() throws Exception {
        var state = new com.spaceconquest.engine.GalaxyGenerator().generateGameState(
                1, 1, com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT);
        var station = state.orbitalStations().getFirst();
        var occupyingFleet = state.fleets().stream().filter(item ->
                item.location().isAt(FleetLocation.Site.docked(station.id()))).findFirst().orElseThrow();
        var firstShip = occupyingFleet.ships().getFirst();
        var secondShip = copyShip(firstShip, "second-ship");
        var thirdShip = copyShip(firstShip, "third-ship");
        var incoming = new Fleet("incoming-two-port", "Incoming ship", occupyingFleet.ownerEntityId(),
                occupyingFleet.currentSystemId(), "", 0, 0, 0, false, "PASSIVE", List.of(secondShip),
                FleetLocation.at(FleetLocation.Site.orbit(station.planetOrbitId())));
        var twoPortStation = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), List.of(dockingPort("port-one"), dockingPort("port-two")));

        assertTrue(com.spaceconquest.engine.ship.StationDockingCapacity.hasBerth(
                state, twoPortStation, incoming));
        assertFalse(com.spaceconquest.engine.ship.StationDockingCapacity.hasBerth(
                state, twoPortStation, incoming.withShips(List.of(secondShip, thirdShip))));
    }

    @Test void stationServiceRatesScaleWithAvailablePowerAndStaffing() throws Exception {
        var state = new SensorModuleTest().world(List.of("rocketry", "rocket_engines", "space_stations", "orbital_station_assembly"));
        var initial = state.orbitalStations().getFirst();
        var module = ShipyardTechnology.stationModuleTemplate("small_cargo_hangar").module()
                .withId("power-limited-hangar").withPayroll(2, 0);
        var station = initial.withCombatState(initial.currentHullHealth(), initial.currentShieldHealth(),
                initial.storedCargoKg(), List.of(module));
        state = state.withOrbitalStations(List.of(station)).withPowerGrids(List.of(
                new com.spaceconquest.engine.industry.PowerGridState(station.id(), 25, 100, -75,
                        0, 0, true, 0)));

        var rates = com.spaceconquest.engine.ship.StationServiceOrderProcessor
                .effectiveServiceRates(state, station, module);

        assertEquals(5_000, rates.fuelTransferKgPerHour(), 1e-9);
        assertEquals(6_250, rates.cargoTransferKgPerHour(), 1e-9);
        assertEquals(.4, rates.dockingHoursPerShipSlot(), 1e-9);

        var fullPowerState = state.withPowerGrids(List.of(new com.spaceconquest.engine.industry.PowerGridState(
                station.id(), 100, 100, 0, 0, 0, false, 0)));
        assertEquals(module.serviceRates(), com.spaceconquest.engine.ship.StationServiceOrderProcessor
                .effectiveServiceRates(fullPowerState, station, module));
        var zeroPowerState = state.withPowerGrids(List.of(new com.spaceconquest.engine.industry.PowerGridState(
                station.id(), 0, 100, -100, 0, 0, true, 0)));
        assertEquals(com.spaceconquest.engine.macrostructure.StationServiceRates.none(),
                com.spaceconquest.engine.ship.StationServiceOrderProcessor
                        .effectiveServiceRates(zeroPowerState, station, module));
        var combatIndustrySuspended = state.withPowerGrids(List.of(new com.spaceconquest.engine.industry.PowerGridState(
                station.id(), 100, 100, 0, 0, 0, false, 0, true)));
        assertEquals(com.spaceconquest.engine.macrostructure.StationServiceRates.none(),
                com.spaceconquest.engine.ship.StationServiceOrderProcessor
                        .effectiveServiceRates(combatIndustrySuspended, station, module));

        var battery = ShipyardTechnology.stationModuleTemplate("orbital_power_storage").module()
                .withId("service-battery");
        var batteryStation = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), List.of(module, battery));
        var batteryState = state.withOrbitalStations(List.of(batteryStation)).withPowerGrids(List.of(
                new com.spaceconquest.engine.industry.PowerGridState(station.id(), 25, 100, -75,
                        1000, 1000, true, 0)));
        var batterySupported = com.spaceconquest.engine.ship.StationServiceOrderProcessor
                .effectiveServiceRates(batteryState, batteryStation, module);
        assertEquals(module.serviceRates().fuelTransferKgPerHour() * (2.0 / 3.0),
                batterySupported.fuelTransferKgPerHour(), 1e-6);

        var halfStaffedModule = module.withPayroll(1, 0);
        var halfStaffedStation = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), List.of(halfStaffedModule));
        var halfStaffedRates = com.spaceconquest.engine.ship.StationServiceOrderProcessor
                .effectiveServiceRates(fullPowerState.withOrbitalStations(List.of(halfStaffedStation)),
                        halfStaffedStation, halfStaffedModule);
        assertEquals(module.serviceRates().fuelTransferKgPerHour() / 2,
                halfStaffedRates.fuelTransferKgPerHour(), 1e-9);
        assertEquals(module.serviceRates().dockingHoursPerShipSlot() * 2,
                halfStaffedRates.dockingHoursPerShipSlot(), 1e-9);

        var unstaffedModule = module.withPayroll(0, 0);
        assertEquals(com.spaceconquest.engine.macrostructure.StationServiceRates.none(),
                com.spaceconquest.engine.ship.StationServiceOrderProcessor.effectiveServiceRates(
                        state, station, unstaffedModule));
    }

    @Test void projectedIndependentShipOccupiesOnlyOneDockingPort() throws Exception {
        var state = new com.spaceconquest.engine.GalaxyGenerator().generateGameState(
                1, 1, com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT);
        var station = state.orbitalStations().getFirst();
        var occupyingFleet = state.fleets().stream().filter(item ->
                item.location().isAt(FleetLocation.Site.docked(station.id()))).findFirst().orElseThrow();
        var dockedShip = occupyingFleet.ships().getFirst();
        var independent = new IndependentShip(dockedShip, station.systemId(), 0, 0,
                FleetLocation.at(FleetLocation.Site.docked(station.id())), null);
        var projected = state.withFleets(state.fleets().stream()
                        .filter(item -> !item.id().equals(occupyingFleet.id())).toList())
                .withIndependentShips(List.of(independent));
        projected = IndependentFleetProjection.addProxies(projected);
        var incoming = new Fleet("incoming-independent-port", "Incoming ship", occupyingFleet.ownerEntityId(),
                occupyingFleet.currentSystemId(), "", 0, 0, 0, false, "PASSIVE",
                List.of(copyShip(dockedShip, "incoming-independent-ship")),
                FleetLocation.at(FleetLocation.Site.orbit(station.planetOrbitId())));
        var twoPortStation = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), List.of(dockingPort("independent-port-one"),
                        dockingPort("independent-port-two")));

        assertTrue(com.spaceconquest.engine.ship.StationDockingCapacity.hasBerth(
                projected, twoPortStation, incoming));
    }

    @Test void hangarBerthsRequirePhysicalShipFitAndCanHoldSeveralSmallShips() throws Exception {
        var state = new com.spaceconquest.engine.GalaxyGenerator().generateGameState(
                1, 1, com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT);
        var station = state.orbitalStations().getFirst();
        var occupied = state.fleets().stream().filter(item ->
                item.location().isAt(FleetLocation.Site.docked(station.id()))).findFirst().orElseThrow();
        var originalShip = occupied.ships().getFirst();
        var design = state.shipDesigns().stream().filter(item -> item.id().equals(originalShip.designId())).findFirst().orElseThrow();
        int shipSize = design.hullFrame() == null ? Math.max(1, design.equippedModuleIds().size()) : design.hullFrame().totalSlots();
        var incoming = new Fleet("hangar-arrival", "Hangar arrival", occupied.ownerEntityId(), occupied.currentSystemId(),
                "", 0, 0, 0, false, "PASSIVE", List.of(originalShip),
                FleetLocation.at(FleetLocation.Site.orbit(station.planetOrbitId())));
        state = state.withFleets(state.fleets().stream().filter(item -> !item.id().equals(occupied.id())).toList());

        var tooSmall = hangar(station, shipSize - 1);
        var tooSmallState = state.withOrbitalStations(List.of(tooSmall));
        assertFalse(com.spaceconquest.engine.ship.StationDockingCapacity.hasBerth(tooSmallState, tooSmall, incoming));

        var exactFit = hangar(station, shipSize);
        var exactFitState = state.withOrbitalStations(List.of(exactFit));
        assertTrue(com.spaceconquest.engine.ship.StationDockingCapacity.hasBerth(exactFitState, exactFit, incoming));

        var secondShip = new ShipInstance("hangar-second", originalShip.designId(), originalShip.ownerEntityId(),
                originalShip.currentHullHealth(), originalShip.currentShieldHealth(), originalShip.currentFuelKg(),
                originalShip.storedCargoKg()).withPowerState(originalShip.powerState());
        var twoShips = incoming.withShips(List.of(originalShip, secondShip));
        var doubleHangar = hangar(station, shipSize * 2);
        assertTrue(com.spaceconquest.engine.ship.StationDockingCapacity.hasBerth(
                state.withOrbitalStations(List.of(doubleHangar)), doubleHangar, twoShips));
    }

    @Test void shipCannotSplitAcrossMultipleHangars() throws Exception {
        var state = new com.spaceconquest.engine.GalaxyGenerator().generateGameState(
                1, 1, com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT);
        var station = state.orbitalStations().getFirst();
        var occupied = state.fleets().stream().filter(item ->
                item.location().isAt(FleetLocation.Site.docked(station.id()))).findFirst().orElseThrow();
        var ship = occupied.ships().getFirst();
        var design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId())).findFirst().orElseThrow();
        int shipSize = design.hullFrame() == null ? Math.max(1, design.equippedModuleIds().size())
                : design.hullFrame().totalSlots();
        int partialCapacity = Math.max(1, (shipSize + 1) / 2);
        var incoming = new Fleet("split-hangar-arrival", "Split hangar arrival", occupied.ownerEntityId(),
                occupied.currentSystemId(), "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.orbit(station.planetOrbitId())));
        var first = hangarModule("first-hangar", partialCapacity);
        var second = hangarModule("second-hangar", partialCapacity);
        var twoHangars = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), List.of(first, second));
        var unoccupiedState = state.withFleets(state.fleets().stream()
                .filter(item -> !item.id().equals(occupied.id())).toList())
                .withOrbitalStations(List.of(twoHangars));

        assertTrue(partialCapacity * 2 >= shipSize);
        assertFalse(com.spaceconquest.engine.ship.StationDockingCapacity.hasBerth(
                unoccupiedState, twoHangars, incoming));
    }

    @Test void refuelingUsesTheShipAssignedToAHangarRatherThanAnyShipAtTheStation() throws Exception {
        var state = new com.spaceconquest.engine.GalaxyGenerator().generateGameState(
                1, 1, com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT);
        var station = state.orbitalStations().getFirst();
        var fleet = state.fleets().stream().filter(item ->
                item.location().isAt(FleetLocation.Site.docked(station.id()))).findFirst().orElseThrow();
        var original = fleet.ships().getFirst();
        int shipSize = state.shipDesigns().stream().filter(item -> item.id().equals(original.designId()))
                .findFirst().orElseThrow().hullFrame().totalSlots();
        var hangarShip = copyShip(original, "a-hangar-ship");
        var portShip = copyShip(original, "z-port-ship");
        var twoShipFleet = fleet.withShips(List.of(hangarShip, portShip));
        var mixedBerths = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), List.of(dockingPort("service-port"), hangarModule("service-hangar", shipSize)));
        var mixedState = state.withFleets(state.fleets().stream().map(item ->
                        item.id().equals(fleet.id()) ? twoShipFleet : item).toList())
                .withOrbitalStations(List.of(mixedBerths));

        assertTrue(StationDockingCapacity.shipAtHangarStation(mixedState, station.id(), hangarShip.id()));
        assertFalse(StationDockingCapacity.shipAtHangarStation(mixedState, station.id(), portShip.id()));
    }

      @Test void hangarTemplatesSeparateStationFootprintFromShipFitCapacity() {
          var small = com.spaceconquest.engine.ship.ShipyardTechnology.stationModuleTemplate("small_cargo_hangar").module();
          var medium = com.spaceconquest.engine.ship.ShipyardTechnology.stationModuleTemplate("medium_cargo_hangar").module();
          var large = com.spaceconquest.engine.ship.ShipyardTechnology.stationModuleTemplate("large_cargo_hangar").module();
          var military = com.spaceconquest.engine.ship.ShipyardTechnology.stationModuleTemplate("military_hangar").module();
          assertEquals(4, small.slotSize());
          assertEquals(30, small.shipBerthCapacitySlots());
          assertEquals(8, medium.slotSize());
          assertEquals(60, medium.shipBerthCapacitySlots());
          assertEquals(16, large.slotSize());
          assertEquals(120, large.shipBerthCapacitySlots());
          assertEquals(8, military.slotSize());
          assertEquals(30, military.shipBerthCapacitySlots());
          com.spaceconquest.engine.ship.ShipyardTechnology.allStationModuleTemplates().values().stream()
                  .map(template -> template.module())
                  .filter(module -> StationModule.TYPE_CIVILIAN_HANGAR.equalsIgnoreCase(module.type())
                          || StationModule.TYPE_MILITARY_HANGAR.equalsIgnoreCase(module.type()))
                  .forEach(module -> assertTrue(module.shipBerthCapacitySlots() > 0,
                          module.name() + " must define ship-fit capacity"));
      }

    @Test void shipFitCapacitySurvivesCurrentFormatSaveLoad() throws Exception {
        var state = new com.spaceconquest.engine.GalaxyGenerator().generateGameState(
                1, 1, com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT);
        var station = state.orbitalStations().getFirst();
        var hangar = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("small_cargo_hangar").module();
        var modules = new java.util.ArrayList<>(station.modules());
        modules.add(hangar);
        state = state.withOrbitalStations(List.of(station.withCombatState(station.currentHullHealth(),
                station.currentShieldHealth(), station.storedCargoKg(), modules)));
        var file = saveDirectory.resolve("hangar-capacity.scsave").toFile();
        var saves = new SaveGameManager(saveDirectory);
        saves.save(file, state, 1, GameClock.START_TIME.toString());

        var loaded = saves.load(file).toGameState(state.turn(), state.status());
        var restored = loaded.orbitalStations().getFirst().modules().stream()
                .filter(module -> module.id().equals(hangar.id())).findFirst().orElseThrow();
        assertEquals(30, restored.shipBerthCapacitySlots());
    }

    private OrbitalStation hangar(OrbitalStation station, int slotSize) {
        var module = hangarModule("test-hangar", slotSize);
        return station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), List.of(module));
    }

    private StationModule hangarModule(String id, int capacity) {
        return new StationModule(id, "Test hangar", StationModule.TYPE_CIVILIAN_HANGAR,
                1, 1000, 0, 0, Map.of(), "", 0, true).withShipBerthCapacitySlots(capacity);
    }

    private StationModule dockingPort(String id) {
        return new StationModule(id, "Test docking port", StationModule.TYPE_DOCKING_PORT,
                1, 1000, 0, 0, Map.of(), "", 0, true);
    }

    private ShipInstance copyShip(ShipInstance original, String id) {
        return new ShipInstance(id, original.designId(), original.ownerEntityId(), original.currentHullHealth(),
                original.currentShieldHealth(), original.currentFuelKg(), original.storedCargoKg())
                .withPowerState(original.powerState());
    }

    @Test void offlineDockingPortDoesNotProvideShipAccess() throws Exception {
        var state = new com.spaceconquest.engine.GalaxyGenerator().generateGameState(
                1, 1, com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT);
        var station = state.orbitalStations().getFirst();
        var offline = new StationModule("offline-dock", "Docking port", StationModule.TYPE_DOCKING_PORT,
                1, 100, 0, 0, Map.of(), "", 0, false, 0, 0, 0, 0, 0);
        var disabledStation = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), List.of(offline));
        assertFalse(com.spaceconquest.engine.ship.StationDockingCapacity.hasDockingService(disabledStation));
    }

    @Test void contemporaryDockingOnlyOrbitalCanTransferCargoButDoesNotProvideHangarRefueling() throws Exception {
        var opening = new com.spaceconquest.engine.GalaxyGenerator().generateGameState(
                1, 1, com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT);
        var station = opening.orbitalStations().getFirst();
        assertFalse(station.hasModuleType(StationModule.TYPE_CIVILIAN_HANGAR));
        assertTrue(station.cargoCapacityKg() > 0);
        var fleet = opening.fleets().stream().filter(item -> item.ownerEntityId().equals(station.ownerEntityId())
                && item.location().stationaryAt(FleetLocation.Site.docked(station.id())))
                .findFirst().orElseThrow();
        var original = fleet.ships().getFirst();
        var ship = new ShipInstance(original.id(), original.designId(), original.ownerEntityId(),
                original.currentHullHealth(), original.currentShieldHealth(), 0, original.storedCargoKg(),
                original.passengerCount(), original.passengerRaceId(), original.transitMode(),
                original.powerState(), original.supplyState(), original.moduleDamage());
        var state = opening.withFleets(opening.fleets().stream().map(item -> item.id().equals(fleet.id())
                ? item.withShips(List.of(ship)) : item).toList());

        var cargo = new com.spaceconquest.control.command.DeliverShipCargoToStationCommand(ship.id(), station.id());
        var refuel = new RefuelShipFromStationCommand(station.ownerEntityId(), ship.id(), station.id(), 100);

        assertTrue(cargo.validate(state));
        assertFalse(refuel.validate(state));
        var modulesWithoutDocking = station.modules().stream().filter(module ->
                !StationModule.TYPE_DOCKING_PORT.equalsIgnoreCase(module.type())).toList();
        var inaccessibleStation = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), modulesWithoutDocking);
        var inaccessibleState = state.withOrbitalStations(List.of(inaccessibleStation));
        assertFalse(com.spaceconquest.engine.ship.StationDockingCapacity.hasDockingService(inaccessibleStation));
        assertFalse(com.spaceconquest.engine.ship.StationDockingCapacity.hasBerth(
                inaccessibleState, inaccessibleStation, fleet));
        assertFalse(cargo.validate(inaccessibleState));

        double shuttleCargoKg = ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum();
        double stationCargoBeforeKg = station.storedCargoMassKg();
        var resupplied = cargo.apply(state);
        var resuppliedStation = resupplied.orbitalStations().getFirst();
        var resuppliedShip = resupplied.fleets().getFirst().ships().getFirst();
        double shuttleCargoAfterKg = resuppliedShip.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum();
        double stationCargoAfterKg = resuppliedStation.storedCargoMassKg();
        assertTrue(stationCargoAfterKg > stationCargoBeforeKg);
        assertEquals(shuttleCargoKg - shuttleCargoAfterKg, stationCargoAfterKg - stationCargoBeforeKg, 1e-6);
    }

    @Test void docksideReactorRefuelingRespectsOccupiedSharedPayload() throws Exception {
        var state = new SensorModuleTest().world(List.of("rocketry", "rocket_engines", "space_stations", "orbital_station_assembly"));
        var initial = state.orbitalStations().getFirst();
        var hangar = ShipyardTechnology.stationModuleTemplate("small_cargo_hangar").module();
        var station = new OrbitalStation(initial.id(), initial.name(), initial.systemId(), initial.planetOrbitId(),
                initial.ownerEntityId(), initial.ownershipType(), initial.totalSlots(), List.of(initial.modules().getFirst(), hangar),
                Map.of(), initial.currentPowerGenerationKw(), hangar.powerDrawKw(), initial.currentShieldHealth(),
                initial.maxShieldHealth(), initial.currentHullHealth(), initial.maxHullHealth(), initial.armorMaterialId(),
                initial.armorThicknessCm(), true, initial.populations(), initial.parkingAltitudeKm(), initial.orbitalPhaseRadians(),
                initial.storedOreInventory(), Map.of("rp1_kerosene", 1000.0, "liquid_oxygen", 1000.0, "refined_thorium", 100.0));
        var drive = PropulsionCatalog.module("mod_fission_thruster");
        var power = ShipPowerProfile.capture(List.of(drive));
        var design = new ShipDesign("fission-test", "Fission test", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_fission_thruster"), "steel", 0, 1000, 1200, 1000,
                0, 1, 0, 2000, true, false, ShipManufacturingProfile.baseline(), power);
        var ship = new ShipInstance("loaded", design.id(), "owner", 100, 0, 0, Map.of("water", 620.0),
                1, "human", ShipInstance.MODE_CONSCIOUS, null,
                new ShipSupplyState(Map.of("food_matrix", 500.0), null, ""));
        var fleet = new Fleet("loaded-fleet", "Loaded ship", "owner", initial.systemId(), "", 0, 0, 0, false,
                "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.docked(station.id())));
        var loaded = state.toBuilder().shipDesigns(List.of(design)).fleets(List.of(fleet)).orbitalStations(List.of(station)).build();

        var refuel = new RefuelShipFromStationCommand("owner", ship.id(), station.id(), 500, "refined_thorium");
        assertFalse(refuel.validate(loaded));
        assertSame(loaded, refuel.apply(loaded));
    }

    @Test void hangarHoldsAndTransfersFuelWithoutUsingFreightCapacity() throws Exception {
        var state = new SensorModuleTest().world(List.of("rocketry", "rocket_engines", "space_stations", "orbital_station_assembly"));
        var initial = state.orbitalStations().getFirst();
        var hangar = ShipyardTechnology.stationModuleTemplate("small_cargo_hangar").module()
                .withPayroll(2, 0)
                .withServiceRates(new com.spaceconquest.engine.macrostructure.StationServiceRates(10, 25_000, .1));
        var modules = List.of(initial.modules().getFirst(), hangar);
        var station = new OrbitalStation(initial.id(), initial.name(), initial.systemId(), initial.planetOrbitId(),
                initial.ownerEntityId(), initial.ownershipType(), initial.totalSlots(), modules, Map.of(),
                initial.currentPowerGenerationKw(), hangar.powerDrawKw(), initial.currentShieldHealth(),
                initial.maxShieldHealth(), initial.currentHullHealth(), initial.maxHullHealth(),
                initial.armorMaterialId(), initial.armorThicknessCm(), true, initial.populations(),
                initial.parkingAltitudeKm(), initial.orbitalPhaseRadians(), initial.storedOreInventory(),
                Map.of("rp1_kerosene", 200.0, "liquid_oxygen", 1000.0));
        var design = new ShipDesign("fuel-test", "Fuel test", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_chemical_rocket"), "steel", 0, 1000, 1000, 1000,
                0, 1, 0, 1000, true, false);
        var ship = new ShipInstance("ship", design.id(), "owner", 100, 0, 0,
                Map.of("liquid_oxygen", 300.0), 0, "", ShipInstance.MODE_CONSCIOUS, null, null, null);
        var fleet = new Fleet("fleet", "Fleet", "owner", "sol", "", 0, 0, 0, false,
                "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.docked(station.id())));
        state = state.toBuilder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .orbitalStations(List.of(station)).build();

        var route = new com.spaceconquest.engine.logistics.TradeRoute("route", "Oxygen freight", "owner",
                "origin", "destination", "liquid_oxygen", 100, 0, 1000, List.of("ship"), 0, true)
                .withLoadedManifest(Map.of("liquid_oxygen", new com.spaceconquest.engine.logistics.TradeCargo(100, 0)));
        state = state.withTradeRoutes(List.of(route));

        var store = new StoreShipFuelAtStationCommand("owner", "ship", station.id(), "liquid_oxygen", 300);
        var autonomousDesign = new ShipDesign(design.id(), design.name(), design.ownerEntityId(), design.role(),
                design.hullMaterialId(), List.of("mod_uncrewed_control_module"), design.armorMaterialId(),
                design.armorThicknessCm(), design.totalDryMassKg(), design.maxCargoMassKg(), design.fuelCapacityKg(),
                design.powerBalanceKw(), design.calculatedStructuralIntegrity(), design.minLaunchThrustRequiredN(),
                design.totalThrustN(), design.isValidForLaunch(), design.isProprietaryCorporateDesign(),
                design.manufacturingProfile(), design.powerProfile());
        assertFalse(store.validate(state.withShipDesigns(List.of(autonomousDesign))));
        assertFalse(store.validate(state));
        store = new StoreShipFuelAtStationCommand("owner", "ship", station.id(), "liquid_oxygen", 200);
        assertTrue(store.validate(state));
        state = store.apply(state);
        assertEquals(1200, state.orbitalStations().getFirst().storedFuelKg().get("liquid_oxygen"), 1e-9);
        assertEquals(100, state.fleets().getFirst().ships().getFirst().storedCargoKg().get("liquid_oxygen"), 1e-9);
        assertEquals(0, state.orbitalStations().getFirst().storedCargoMassKg(), 1e-9);
        assertEquals(250_000, state.orbitalStations().getFirst().cargoCapacityKg(), 1e-9);
        assertEquals(100_000, state.orbitalStations().getFirst().fuelStorageCapacityKg(), 1e-9);

        var refuel = new RefuelShipFromStationCommand("owner", "ship", station.id(), 500);
        assertTrue(refuel.validate(state));
        state = refuel.apply(state);
        assertEquals(0, state.fleets().getFirst().ships().getFirst().currentFuelKg(), 1e-9,
                "Hangar service should be queued before a simulation day processes it");
        assertEquals(1, state.stationServiceOrders().size());
        state = com.spaceconquest.engine.ship.StationServiceOrderProcessor.processDay(state, null);
        assertEquals(239, state.fleets().getFirst().ships().getFirst().currentFuelKg(), 1e-6);
        assertEquals(239, state.stationServiceOrders().getFirst().transferredPropellantKg(), 1e-6);
        assertEquals(.1, state.stationServiceOrders().getFirst().dockingHoursCompleted(), 1e-6);
        assertEquals(StationServiceOrder.Phase.TRANSFERRING, state.stationServiceOrders().getFirst().phase());
        state = com.spaceconquest.engine.ship.StationServiceOrderProcessor.processDay(state.withTurn(1), null);
        assertEquals(479, state.fleets().getFirst().ships().getFirst().currentFuelKg(), 1e-6);
        assertEquals(1, state.stationServiceOrders().size(), "Unfinished refueling should remain queued");
        state = com.spaceconquest.engine.ship.StationServiceOrderProcessor.processDay(state.withTurn(2), null);
        assertEquals(500, state.fleets().getFirst().ships().getFirst().currentFuelKg(), 1e-9);
        assertTrue(state.stationServiceOrders().isEmpty());
        assertEquals(60, state.orbitalStations().getFirst().storedFuelKg().get("rp1_kerosene"), 1e-9);
        assertEquals(840, state.orbitalStations().getFirst().storedFuelKg().get("liquid_oxygen"), 1e-9);

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var loaded = mapper.readValue(
                mapper.writeValueAsBytes(
                        com.spaceconquest.engine.SaveGame.fromGameState(state, "now", 1, "now")),
                com.spaceconquest.engine.SaveGame.class).toGameState(0, "RUNNING");
        assertEquals(state.orbitalStations().getFirst().storedFuelKg(), loaded.orbitalStations().getFirst().storedFuelKg());

        var independent = new IndependentShip(ship, "sol", 0, 0,
                FleetLocation.at(FleetLocation.Site.docked(station.id())), null);
        var independentState = state.toBuilder().fleets(List.of()).independentShips(List.of(independent))
                .orbitalStations(List.of(station)).build();
        independentState = store.apply(independentState);
        assertEquals(1200, independentState.orbitalStations().getFirst().storedFuelKg().get("liquid_oxygen"), 1e-9);
        var soloRefuel = new RefuelShipFromStationCommand("owner", "ship", station.id(), 500);
        assertTrue(soloRefuel.validate(independentState));
        independentState = soloRefuel.apply(independentState);
        for (int day = 0; day < 3; day++)
            independentState = com.spaceconquest.engine.ship.StationServiceOrderProcessor.processDay(
                    independentState.withTurn(day), null);
        assertEquals(500, independentState.independentShips().getFirst().ship().currentFuelKg(), 1e-9);
        assertTrue(independentState.fleets().isEmpty());
    }

    @Test void oversizedFleetRefuelsShipsSequentiallyThroughOneHangarBerth() throws Exception {
        var state = new SensorModuleTest().world(List.of("rocketry", "rocket_engines", "space_stations", "orbital_station_assembly"));
        var initial = state.orbitalStations().getFirst();
        var hangar = ShipyardTechnology.stationModuleTemplate("small_cargo_hangar").module()
                .withPayroll(2, 0).withShipBerthCapacitySlots(1);
        var station = new OrbitalStation(initial.id(), initial.name(), initial.systemId(), initial.planetOrbitId(),
                initial.ownerEntityId(), initial.ownershipType(), initial.totalSlots(), List.of(hangar),
                Map.of(), initial.currentPowerGenerationKw(), hangar.powerDrawKw(), initial.currentShieldHealth(),
                initial.maxShieldHealth(), initial.currentHullHealth(), initial.maxHullHealth(), initial.armorMaterialId(),
                initial.armorThicknessCm(), true, initial.populations(), initial.parkingAltitudeKm(), initial.orbitalPhaseRadians(),
                initial.storedOreInventory(), Map.of("rp1_kerosene", 1000.0, "liquid_oxygen", 1500.0));
        var design = new ShipDesign("fuel-turn-test", "Fuel turn test", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_chemical_rocket"), "steel", 0, 1000, 1000, 1000,
                0, 1, 0, 1000, true, false);
        var first = new ShipInstance("a-ship", design.id(), "owner", 100, 0, 0, Map.of());
        var second = new ShipInstance("z-ship", design.id(), "owner", 100, 0, 0, Map.of());
        var fleet = new Fleet("fuel-turn-fleet", "Fuel turn fleet", "owner", initial.systemId(), "", 0, 0, 0, false,
                "PASSIVE", List.of(first, second), FleetLocation.at(FleetLocation.Site.docked(station.id())));
        var crowded = state.withTurn(0).toBuilder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .independentShips(List.of()).orbitalStations(List.of(station)).build();
        var refuelFirst = new RefuelShipFromStationCommand("owner", first.id(), station.id(), 300);
        var refuelSecond = new RefuelShipFromStationCommand("owner", second.id(), station.id(), 300);

        assertTrue(refuelFirst.validate(crowded));
        assertTrue(refuelSecond.validate(crowded));
        var firstTurn = refuelFirst.apply(crowded);
        var secondTurn = refuelSecond.apply(firstTurn);
        assertEquals(2, secondTurn.stationServiceOrders().size());
        secondTurn = com.spaceconquest.engine.ship.StationServiceOrderProcessor.processDay(secondTurn, null);
        assertEquals(300, secondTurn.fleets().getFirst().ships().getFirst().currentFuelKg());
        assertEquals(300, secondTurn.fleets().getFirst().ships().getLast().currentFuelKg());
        assertTrue(secondTurn.stationServiceOrders().isEmpty());
    }

    @Test void independentHangarsServiceShipsInParallelWorkBudgets() throws Exception {
        var state = new SensorModuleTest().world(List.of("rocketry", "rocket_engines", "space_stations", "orbital_station_assembly"));
        var initial = state.orbitalStations().getFirst();
        var template = ShipyardTechnology.stationModuleTemplate("small_cargo_hangar").module()
                .withPayroll(2, 0)
                .withServiceRates(new com.spaceconquest.engine.macrostructure.StationServiceRates(10, 25_000, 1));
        var firstHangar = template.withId("hangar-a");
        var secondHangar = template.withId("hangar-b");
        var station = new OrbitalStation(initial.id(), initial.name(), initial.systemId(), initial.planetOrbitId(),
                initial.ownerEntityId(), initial.ownershipType(), initial.totalSlots(),
                List.of(firstHangar, secondHangar), initial.storedCargoKg(), initial.currentPowerGenerationKw(),
                initial.currentPowerDemandKw(), initial.currentShieldHealth(), initial.maxShieldHealth(),
                initial.currentHullHealth(), initial.maxHullHealth(), initial.armorMaterialId(),
                initial.armorThicknessCm(), initial.isOperational(), initial.populations(),
                initial.parkingAltitudeKm(), initial.orbitalPhaseRadians(), initial.storedOreInventory(),
                Map.of("rp1_kerosene", 2_000.0, "liquid_oxygen", 2_000.0),
                initial.fuelPreservation(), initial.structuralMaterialId(),
                initial.constructionMaterialSourcesKg(), initial.cabinAtmosphereByProfile());
        var design = new ShipDesign("parallel-service", "Parallel service", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_chemical_rocket"), "steel", 0, 1000, 1000, 1000,
                0, 1, 0, 1000, true, false);
        var firstShip = new ShipInstance("parallel-a", design.id(), "owner", 0, 0, 0, Map.of());
        var secondShip = new ShipInstance("parallel-b", design.id(), "owner", 0, 0, 0, Map.of());
        var fleet = new Fleet("parallel-fleet", "Parallel fleet", "owner", initial.systemId(), "", 0, 0, 0,
                false, "PASSIVE", List.of(firstShip, secondShip),
                FleetLocation.at(FleetLocation.Site.docked(station.id())));
        var prepared = state.withTurn(0).toBuilder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .independentShips(List.of()).orbitalStations(List.of(station)).build();
        prepared = com.spaceconquest.engine.ship.StationServiceOrderProcessor
                .queueStationFuel(prepared, firstShip.id(), 500);
        prepared = com.spaceconquest.engine.ship.StationServiceOrderProcessor
                .queueStationFuel(prepared, secondShip.id(), 500);

        var progressed = com.spaceconquest.engine.ship.StationServiceOrderProcessor.processDay(prepared, null);

        assertEquals(2, progressed.stationServiceOrders().size());
        assertEquals(2, progressed.stationServiceOrders().stream()
                .map(StationServiceOrder::berthModuleId).distinct().count());
        assertTrue(progressed.stationServiceOrders().stream().allMatch(order ->
                Math.abs(order.transferredPropellantKg() - 230) < 1e-6));
    }
}
