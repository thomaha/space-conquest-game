package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.galaxy.SensorPosition;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.LocalSiteGeometry;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.ship.ShipSensorProfile;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpaceDebrisHazardProcessorTest {
    private static final FleetLocation.Site DEBRIS_SITE = FleetLocation.Site.deepSpace();

    @Test
    void debrisImpactRequiresTheMovementPathToCrossTheWreckOrigin() {
        var wreck = new LocalSiteGeometry.Point(0, 0, 0);
        assertTrue(SpaceDebrisHazardProcessor.crossedWreck(
                new LocalSiteGeometry.Point(-2_000, 0, 0),
                new LocalSiteGeometry.Point(2_000, 0, 0), wreck, 1_000));
        assertFalse(SpaceDebrisHazardProcessor.crossedWreck(
                new LocalSiteGeometry.Point(-2_000, 2_000, 0),
                new LocalSiteGeometry.Point(2_000, 2_000, 0), wreck, 1_000));
    }

    @Test
    void destroyedStationWreckUsesInstalledMaterialGradesInsteadOfItsBlueprintBill() {
        var module = new StationModule("module", "Module", StationModule.TYPE_CONTROL,
                1, 100, 0, 0, Map.of("formed_ship_structure", 100.0), "technician", 0, true)
                .withInstalledMaterialSources(Map.of("formed_ship_structure_l10", 100.0));
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 1, List.of(module), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);

        var wreck = SpaceDebrisField.fromDestroyedStation(station, "sol", "ORBITAL", "earth");

        assertEquals(Map.of("formed_ship_structure_l10", 100.0), wreck.recoverableMaterialsKg());
    }

    @Test
    void destroyedStationWreckCarriesBlueprintAndModuleConstructionApplications() throws IOException {
        String blueprintApplication = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationBlueprintApplication("standard_orbital_station");
        String moduleApplication = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleApplication("small_cargo_hangar");
        var module = new StationModule("module", "Cargo hangar", StationModule.TYPE_CIVILIAN_HANGAR,
                1, 100, 0, 0, Map.of(), "technician", 1, true)
                .withConstructionApplicationIds(List.of(blueprintApplication, moduleApplication));
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 1, List.of(module), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);

        var wreck = SpaceDebrisField.fromDestroyedStation(station, "sol", "ORBIT", "earth");

        assertTrue(wreck.foreignApplicationIds().contains(blueprintApplication));
        assertTrue(wreck.foreignApplicationIds().contains(moduleApplication));
        var knownApplications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .map(com.spaceconquest.engine.TechnicalApplication::id).collect(java.util.stream.Collectors.toSet());
        assertTrue(knownApplications.containsAll(wreck.foreignApplicationIds()));
    }

    @Test
    void destroyedStationWreckIncludesStoredCargoFuelAndAssayedOre() {
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 200, 0, 0, Map.of(), "technician", 0, true,
                0, 0, 2_000, 1_000, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(storage),
                Map.of("copper_concentrate", 1_000.0), 0, 0, 0, 0, 100, 100,
                "steel", 0, true, List.of(), null, null,
                new OreInventory(List.of(new OreLot("copper_concentrate", "asteroid-7", 500,
                        new OreAssay(Map.of("Cu", 32.0, "Fe", 8.0, "Si", 60.0))))),
                Map.of("liquid_methane", 200.0));

        var wreck = SpaceDebrisField.fromDestroyedStation(station, "sol", "ORBIT", "earth", 0.25);

        assertEquals(750, wreck.recoverableMaterialsKg().get("copper_concentrate"), 1e-9);
        assertEquals(150, wreck.recoverableMaterialsKg().get("liquid_methane"), 1e-9);
        assertEquals(375, wreck.recoverableOreInventory().massKg("copper_concentrate"), 1e-9);
        assertEquals(32, wreck.recoverableOreInventory().assay("copper_concentrate", 375).massPercent().get("Cu"), 1e-9);
        assertEquals(1_400, wreck.debrisMassKg(), 1e-9);
    }

    @Test
    void destroyedShipWreckIncludesCargoAndPreservesItsAssayedOre() {
        var cargo = Map.of("copper_concentrate", 1_000.0, "formed_ship_structure_l10", 100.0);
        var assay = new OreAssay(Map.of("Cu", 32.0, "Fe", 8.0, "Si", 60.0));
        var inventory = new OreInventory(List.of(new OreLot("copper_concentrate", "asteroid-7", 500, assay)));
        String driveId = com.spaceconquest.engine.ship.PropulsionCatalog.availableMainDriveIds().getFirst();
        var design = new ShipDesign("cargo-ship", "Cargo ship", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(driveId), "steel", 0, 1_800, 2_000, 2_000, 0, 1_000, 0, 0, false, false);
        var ship = new ShipInstance("cargo-ship-1", design.id(), "owner", 1_000, 0, 400, cargo)
                .withOreInventory(inventory);

        var wreck = SpaceDebrisField.fromDestroyedShip(ship, design, "sol", "ORBIT", "earth", 0.25);

        assertEquals(750, wreck.recoverableMaterialsKg().get("copper_concentrate"), 1e-9);
        assertEquals(75, wreck.recoverableMaterialsKg().get("formed_ship_structure_l10"), 1e-9);
        assertEquals(375, wreck.recoverableOreInventory().massKg("copper_concentrate"), 1e-9);
        assertTrue(wreck.recoverableOreInventory().assay("copper_concentrate", 375)
                .sameComposition(assay));
        var propellant = com.spaceconquest.engine.ship.PropulsionCatalog.mainDrive(List.of(driveId))
                .propellantMaterials(400);
        propellant.forEach((materialId, kg) ->
                assertEquals(kg * 0.75, wreck.recoverableMaterialsKg().get(materialId), 1e-9));
        assertEquals(3_300, wreck.debrisMassKg(), 1e-9);
    }

    @Test
    void destroyedShipWreckIncludesTheApplicationThatProducedItsInstalledArmorGrade() {
        String driveId = com.spaceconquest.engine.ship.PropulsionCatalog.availableMainDriveIds().getFirst();
        String driveApplication = com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(driveId);
        var design = new ShipDesign("armored-ship", "Armored ship", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(driveId), "steel_armor_plate", 1, 1_800, 2_000, 2_000,
                0, 1_000, 0, 0, false, false);
        var frameStock = Map.of("formed_ship_structure_l10", 200.0);
        var armorStock = Map.of("steel_armor_plate_l10", 100.0);
        var installedStock = new java.util.HashMap<String, Double>(frameStock);
        installedStock.putAll(armorStock);
        var receipt = new com.spaceconquest.engine.ship.ShipyardMaterialReceipt(frameStock, armorStock,
                Map.of(), Map.of(), installedStock);
        var ship = new ShipInstance("armored-ship-1", design.id(), "owner", 1_000, 0, 0, Map.of());

        var wreck = SpaceDebrisField.fromDestroyedShip(ship, design, "sol", "ORBIT", "earth", 0, null,
                receipt.allMaterialsKg(), receipt);

        assertTrue(wreck.foreignApplicationIds().contains(driveApplication));
        assertTrue(wreck.foreignApplicationIds().contains("steel_armor_plate_forming"));
        assertTrue(wreck.foreignApplicationIds().contains("ship_structure_forming"));
        assertEquals(List.of("steel_armor_plate_forming"),
                com.spaceconquest.engine.ship.ShipApplicationProduction
                        .applicationsProducingMaterials(List.of("steel_armor_plate_l10")));
        assertEquals(List.of("ship_structure_forming"),
                com.spaceconquest.engine.ship.ShipApplicationProduction
                        .applicationsProducingMaterials(List.of("formed_ship_structure_l10")));
    }

    @Test
    void stationaryShipsDoNotTakeDamageFromDebris() throws IOException {
        GameState state = stateFor("ship", List.of(), DEBRIS_SITE, DEBRIS_SITE);
        var fleet = state.fleets().getFirst();

        var result = SpaceDebrisHazardProcessor.applyCollisions(state, state).getFirst();

        assertEquals(fleet.ships().getFirst().currentHullHealth(), result.ships().getFirst().currentHullHealth());
    }

    @Test
    void unsensoredShipTakesDamageOnceWhenItCrashesIntoDebris() throws IOException {
        GameState before = stateFor("ship", List.of(), FleetLocation.Site.orbit("earth"), DEBRIS_SITE);
        GameState after = before.withFleets(List.of(before.fleets().getFirst().withLocation(FleetLocation.at(DEBRIS_SITE))));
        double initialHealth = after.fleets().getFirst().ships().getFirst().currentHullHealth();

        var crashed = SpaceDebrisHazardProcessor.applyCollisions(before, after).getFirst();
        GameState stationary = after.withFleets(List.of(crashed));
        var later = SpaceDebrisHazardProcessor.applyCollisions(stationary, stationary).getFirst();

        assertTrue(crashed.ships().getFirst().currentHullHealth() < initialHealth);
        assertEquals(crashed.ships().getFirst().currentHullHealth(), later.ships().getFirst().currentHullHealth());
    }

    @Test
    void sensorsAvoidImpactAndSalvageEquipmentSecuresTheDebris() throws IOException {
        var sensorProfile = new ShipSensorProfile(2_000_000, 10);
        GameState sensorArrival = stateFor("sensor-ship", List.of("mod_basic_sensors"),
                FleetLocation.Site.orbit("earth"), DEBRIS_SITE, sensorProfile);
        var sensorFleet = sensorArrival.fleets().getFirst();
        var sensorResult = SpaceDebrisHazardProcessor.applyCollisions(sensorArrival,
                sensorArrival.withFleets(List.of(sensorFleet.withLocation(FleetLocation.at(DEBRIS_SITE))))).getFirst();
        assertEquals(sensorFleet.ships().getFirst().currentHullHealth(), sensorResult.ships().getFirst().currentHullHealth());

        GameState salvagerArrival = stateFor("salvager", List.of("mod_debris_salvage"),
                FleetLocation.Site.orbit("earth"), DEBRIS_SITE);
        var salvageFleet = salvagerArrival.fleets().getFirst();
        var salvageResult = SpaceDebrisHazardProcessor.applyCollisions(salvagerArrival,
                salvagerArrival.withFleets(List.of(salvageFleet.withLocation(FleetLocation.at(DEBRIS_SITE))))).getFirst();
        assertEquals(salvageFleet.ships().getFirst().currentHullHealth(), salvageResult.ships().getFirst().currentHullHealth());
    }

    @Test
    void movementAcrossSavedWreckOriginCausesCollisionDamage() throws IOException {
        var system = DataModelLoader.loadSolarSystems().stream().filter(item -> item.id().equals("sol")).findFirst().orElseThrow();
        GameState geometry = GameState.builder().solarSystems(List.of(system)).build();
        var startSite = FleetLocation.Site.orbit("earth");
        var endSite = DEBRIS_SITE;
        var start = SensorPosition.at(geometry, "sol", FleetLocation.at(startSite));
        var end = SensorPosition.at(geometry, "sol", FleetLocation.at(endSite));
        var origin = new LocalSiteGeometry.Point((start.xMeters() + end.xMeters()) / 2,
                (start.yMeters() + end.yMeters()) / 2, (start.zMeters() + end.zMeters()) / 2);
        GameState before = stateFor("crossing-ship", List.of(), startSite, startSite, null, origin);
        Fleet moved = before.fleets().getFirst().withLocation(FleetLocation.at(endSite));
        double initialHealth = moved.ships().getFirst().currentHullHealth();

        var collided = SpaceDebrisHazardProcessor.applyCollisions(before,
                before.withFleets(List.of(moved))).getFirst();

        assertTrue(collided.ships().getFirst().currentHullHealth() < initialHealth);

        GameState shortRangeBefore = stateFor("short-range-sensor", List.of("mod_basic_sensors"), startSite, startSite,
                new ShipSensorProfile(0.5, 1), origin);
        Fleet shortRangeMoved = shortRangeBefore.fleets().getFirst().withLocation(FleetLocation.at(endSite));
        var shortRangeCollision = SpaceDebrisHazardProcessor.applyCollisions(shortRangeBefore,
                shortRangeBefore.withFleets(List.of(shortRangeMoved))).getFirst();
        assertTrue(shortRangeCollision.ships().getFirst().currentHullHealth()
                < shortRangeMoved.ships().getFirst().currentHullHealth());

        GameState capableSensorBefore = stateFor("capable-sensor", List.of("mod_basic_sensors"), startSite, startSite,
                new ShipSensorProfile(2_000, 1), origin);
        Fleet capableSensorMoved = capableSensorBefore.fleets().getFirst().withLocation(FleetLocation.at(endSite));
        var avoided = SpaceDebrisHazardProcessor.applyCollisions(capableSensorBefore,
                capableSensorBefore.withFleets(List.of(capableSensorMoved))).getFirst();
        assertTrue(avoided.ships().getFirst().currentHullHealth()
                < capableSensorMoved.ships().getFirst().currentHullHealth());
    }

    private GameState stateFor(String shipId, List<String> modules, FleetLocation.Site origin,
                               FleetLocation.Site destination) throws IOException {
        return stateFor(shipId, modules, origin, destination, null);
    }

    private GameState stateFor(String shipId, List<String> modules, FleetLocation.Site origin,
                               FleetLocation.Site destination, ShipSensorProfile sensorProfile) throws IOException {
        return stateFor(shipId, modules, origin, destination, sensorProfile, null);
    }

    private GameState stateFor(String shipId, List<String> modules, FleetLocation.Site origin,
                               FleetLocation.Site destination, ShipSensorProfile sensorProfile,
                               LocalSiteGeometry.Point wreckOrigin) throws IOException {
        var design = new ShipDesign(shipId + "-design", "Test ship", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", modules, "steel", 0, 1000, 1000, 0, 0, 1000, 0, 0, false, false,
                com.spaceconquest.engine.ship.ShipManufacturingProfile.baseline(), null, sensorProfile);
        var ship = new ShipInstance(shipId, design.id(), "owner", 1000, 0, 0, Map.of());
        var fleet = new Fleet(shipId + "-fleet", "Test fleet", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(origin.equals(destination)
                ? FleetLocation.at(origin) : new FleetLocation(origin, destination, 0.5, 2));
        var debris = new SpaceDebrisField("wreck:test", "enemy", "enemy-design", "sol", "DEEP_SPACE",
                "system_space", 1000, Map.of(), List.of(), 0, 100_000, wreckOrigin);
        var engagement = new FleetEngagementRecord(1, "sol", "DEEP_SPACE", "system_space", "a", "owner",
                "b", "enemy", "owner", List.of(), 1, null, List.of(), List.of(), List.of(), List.of(), List.of(debris));
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).shipDesigns(List.of(design)).fleets(List.of(fleet))
                .fleetEngagements(List.of(engagement)).build();
    }
}
