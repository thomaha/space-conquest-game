package com.spaceconquest.engine.combat;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.DiplomaticRelation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SaveGame;
import com.spaceconquest.engine.galaxy.SensorPosition;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.FleetLocation;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
class TacticalFleetEncounterResolverTest {
    private ShipDesign design(String owner) {
        return new ShipDesign("combat_design_" + owner, "Combat ship", owner, ShipRole.COMBAT_SHIP, "steel",
                List.of("mod_ship_gun", "mod_ship_shield", com.spaceconquest.engine.ship.SensorModuleCatalog.BASIC), "steel",
                2.0, 20_000.0, 1_000.0, 200.0, 1.5, 100_000.0, 500_000.0, true, false);
    }
    private com.spaceconquest.engine.Empire empire(String owner) {
        return new com.spaceconquest.engine.Empire(owner, owner, "human", "Individualist", 0, 0, List.of(), List.of(), Map.of(), List.of(), List.of());
    }
    @Test
    void resolvesWarEncounterAtSharedSiteAndRecordsOutcome() throws Exception {
        Fleet attacker = fleet("attacker", "terran", List.of(
                ship("a1", "terran", 1_000.0), ship("a2", "terran", 1_000.0)));
        Fleet defender = fleet("defender", "vulkan", List.of(ship("d1", "vulkan", 300.0)));
        GameState state = GameState.builder().turn(18).solarSystems(DataModelLoader.loadSolarSystems())
                .shipDesigns(List.of(design("terran"), design("vulkan")))
                .empires(List.of(empire("terran"), empire("vulkan")))
                .fleets(List.of(attacker, defender))
                .diplomaticRelations(List.of(new DiplomaticRelation("terran", "vulkan", "TOTAL_WAR", 0.0)))
                .build();
        GameState resolved = resolver().resolveEncounters(state);
        assertEquals(1, resolved.fleetEngagements().size());
        FleetEngagementRecord battle = resolved.fleetEngagements().getFirst();
        assertEquals(18, battle.turn());
        assertEquals("sol", battle.systemId());
        assertEquals("attacker", battle.attackerFleetId());
        assertEquals("defender", battle.defenderFleetId());
        assertEquals("terran", battle.winnerEmpireId());
        assertEquals(List.of("d1"), battle.destroyedShipIds());
        assertEquals(1, battle.debrisFields().size());
        assertEquals("wreck:d1", battle.debrisFields().getFirst().id());
        assertEquals("vulkan", battle.debrisFields().getFirst().ownerEntityId());
        assertTrue(battle.debrisFields().getFirst().hazardMassKg() > 0);
        assertEquals(SensorPosition.at(state, "sol", defender.location()), battle.debrisFields().getFirst().origin());
        assertFalse(battle.debrisFields().getFirst().foreignApplicationIds().isEmpty());
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var saved = SaveGame.fromGameState(resolved, "now", 1, "now");
        var loaded = mapper.readValue(mapper.writeValueAsString(saved), SaveGame.class)
                .toGameState(resolved.turn(), "RUNNING");
        assertEquals(battle.debrisFields(), loaded.fleetEngagements().getFirst().debrisFields());
        assertEquals(1, resolved.fleets().size());
        assertEquals(List.of("a1", "a2"), resolved.fleets().getFirst().ships().stream()
                .map(ShipInstance::id).toList());
        assertTrue(state.fleets().get(1).ships().getFirst().currentHullHealth() == 300.0);
    }
    @Test
    void resolvesTwoIndependentBattlesInTheSameSystemOnOneTick() {
        Fleet terranFleet = fleet("terran-fleet", "terran", List.of(ship("terran-ship", "terran", 1_000.0)));
        Fleet vulkanFleet = fleet("vulkan-fleet", "vulkan", List.of(ship("vulkan-ship", "vulkan", 1_000.0)));
        Fleet martianFleet = fleet("martian-fleet", "martian", List.of(ship("martian-ship", "martian", 1_000.0)));
        Fleet belterFleet = fleet("belter-fleet", "belter", List.of(ship("belter-ship", "belter", 1_000.0)));
        GameState state = GameState.builder().turn(19)
                .shipDesigns(List.of(design("terran"), design("vulkan"), design("martian"), design("belter")))
                .empires(List.of(empire("terran"), empire("vulkan"), empire("martian"), empire("belter")))
                .fleets(List.of(terranFleet, vulkanFleet, martianFleet, belterFleet))
                .diplomaticRelations(List.of(
                        new DiplomaticRelation("terran", "vulkan", "TOTAL_WAR", 0.0),
                        new DiplomaticRelation("martian", "belter", "TOTAL_WAR", 0.0)))
                .build();
        GameState resolved = new TacticalFleetEncounterResolver(new TacticalCombatProcessor(new Random(42)), List::of, 1)
                .resolveEncounters(state);
        assertEquals(2, resolved.fleetEngagements().size());
        assertTrue(resolved.fleetEngagements().stream().allMatch(battle -> battle.turn() == 19));
        assertTrue(resolved.fleetEngagements().stream().anyMatch(battle ->
                Set.of(battle.attackerFleetId(), battle.defenderFleetId()).equals(Set.of("terran-fleet", "vulkan-fleet"))));
        assertTrue(resolved.fleetEngagements().stream().anyMatch(battle ->
                Set.of(battle.attackerFleetId(), battle.defenderFleetId()).equals(Set.of("martian-fleet", "belter-fleet"))));
    }
    @Test
    void advancesEachSimultaneousBattleWithItsOwnProjectilesAfterSaveLoad() throws Exception {
        Fleet terranFleet = fleet("terran-fleet", "terran", List.of(ship("terran-ship", "terran", 1_000.0)));
        Fleet vulkanFleet = fleet("vulkan-fleet", "vulkan", List.of(ship("vulkan-ship", "vulkan", 1_000.0)));
        Fleet martianFleet = fleet("martian-fleet", "martian", List.of(ship("martian-ship", "martian", 1_000.0)), "alpha");
        Fleet belterFleet = fleet("belter-fleet", "belter", List.of(ship("belter-ship", "belter", 1_000.0)), "alpha");
        var missile = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.MISSILE);
        var terranMissile = projectile("10000000-0000-0000-0000-000000000001", "terran-fleet", "vulkan-fleet", "terran-ship", missile);
        var martianMissile = projectile("20000000-0000-0000-0000-000000000002", "martian-fleet", "belter-fleet", "martian-ship", missile);
        List<FleetEngagementRecord> previousBattles = List.of(
                new FleetEngagementRecord(19, "sol", "DEEP_SPACE", "system_space", "terran-fleet", "terran",
                        "vulkan-fleet", "vulkan", "", List.of(), 1, null, List.of(), List.of(), List.of(terranMissile), List.of()),
                new FleetEngagementRecord(19, "alpha", "DEEP_SPACE", "system_space", "martian-fleet", "martian",
                        "belter-fleet", "belter", "", List.of(), 1, null, List.of(), List.of(), List.of(martianMissile), List.of()));
        GameState state = GameState.builder().turn(20)
                .shipDesigns(List.of(design("terran"), design("vulkan"), design("martian"), design("belter")))
                .empires(List.of(empire("terran"), empire("vulkan"), empire("martian"), empire("belter")))
                .fleets(List.of(terranFleet, vulkanFleet, martianFleet, belterFleet))
                .diplomaticRelations(List.of(
                        new DiplomaticRelation("terran", "vulkan", "TOTAL_WAR", 0.0),
                        new DiplomaticRelation("martian", "belter", "TOTAL_WAR", 0.0)))
                .fleetEngagements(previousBattles).build();
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var save = SaveGame.fromGameState(state, "now", 1, "now");
        state = mapper.readValue(mapper.writeValueAsString(save), SaveGame.class).toGameState(20, "RUNNING");
        GameState resolved = new TacticalFleetEncounterResolver(new TacticalCombatProcessor(new Random(42)), List::of, 1)
                .resolveEncounters(state);
        FleetEngagementRecord terranBattle = resolved.fleetEngagements().stream()
                .filter(battle -> battle.turn() == 20 && battle.attackerFleetId().contains("terran")
                        || battle.turn() == 20 && battle.defenderFleetId().contains("terran"))
                .findFirst().orElseThrow();
        FleetEngagementRecord martianBattle = resolved.fleetEngagements().stream()
                .filter(battle -> battle.turn() == 20 && battle.attackerFleetId().contains("martian")
                        || battle.turn() == 20 && battle.defenderFleetId().contains("martian"))
                .findFirst().orElseThrow();
        assertEquals(List.of(terranMissile.id()), terranBattle.activeProjectiles().stream().map(InFlightCombatProjectile::id).toList());
        assertEquals(List.of(martianMissile.id()), martianBattle.activeProjectiles().stream().map(InFlightCombatProjectile::id).toList());
        assertEquals("terran-fleet", terranBattle.activeProjectiles().getFirst().sourceFleetId());
        assertEquals("vulkan-fleet", terranBattle.activeProjectiles().getFirst().targetFleetId());
        assertEquals("martian-fleet", martianBattle.activeProjectiles().getFirst().sourceFleetId());
        assertEquals("belter-fleet", martianBattle.activeProjectiles().getFirst().targetFleetId());
        assertEquals("sol", terranBattle.systemId());
        assertEquals("alpha", martianBattle.systemId());
    }
    private InFlightCombatProjectile projectile(String id, String source, String target, String sourceShip,
            com.spaceconquest.engine.ship.ShipModule weapon) {
        return new InFlightCombatProjectile(id, source, target, sourceShip, weapon, 1.0,
                100_000.0, 1_000.0, 120.0, 120.0, false);
    }
    @Test
    void doesNotEngageInNeutralRelationsOrDuringTransit() {
        Fleet attacker = fleet("attacker", "terran", List.of(ship("a1", "terran", 1_000.0)));
        Fleet defender = fleet("defender", "vulkan", List.of(ship("d1", "vulkan", 1_000.0)));
        GameState peaceful = GameState.builder().shipDesigns(List.of(design("terran"), design("vulkan")))
                .empires(List.of(empire("terran"), empire("vulkan")))
                .fleets(List.of(attacker, defender))
                .diplomaticRelations(List.of(new DiplomaticRelation("terran", "vulkan", "NEUTRAL", 0.0)))
                .build();
        GameState unchanged = resolver().resolveEncounters(peaceful);
        assertTrue(unchanged.fleetEngagements().isEmpty());
        assertEquals(peaceful.fleets(), unchanged.fleets());
        assertFalse(unchanged.fleets().isEmpty());
    }
    @Test
    void independentCivilianShipCanBeAttackedBySingleShipCombatant() {
        Fleet attacker = fleet("attacker", "terran", List.of(ship("a1", "terran", 1_000.0)));
        ShipDesign cargoDesign = new ShipDesign("civilian_cargo", "Civilian freighter", "vulkan",
                ShipRole.CARGO_TRANSPORT, "steel", List.of("mod_cargo_vault", "mod_ship_shield",
                com.spaceconquest.engine.ship.SensorModuleCatalog.BASIC), "steel",
                2.0, 20_000.0, 1_000.0, 200.0, 1.5, 100_000.0, 500_000.0, true, false);
        ShipInstance freighter = new ShipInstance("freighter_1", cargoDesign.id(), "vulkan",
                300.0, 0.0, 0.0, Map.of());
        IndependentShip independent = new IndependentShip(freighter, "sol", 0, 0,
                FleetLocation.at(FleetLocation.Site.deepSpace()), TacticalCombatProcessor.TARGET_SUBSYSTEM_ALL);
        GameState state = GameState.builder().shipDesigns(List.of(design("terran"), cargoDesign))
                .empires(List.of(empire("terran"), empire("vulkan"))).fleets(List.of(attacker))
                .independentShips(List.of(independent))
                .diplomaticRelations(List.of(new DiplomaticRelation("terran", "vulkan", "TOTAL_WAR", 0.0)))
                .build();
        GameState resolved = resolver().resolveEncounters(state);
        assertEquals(1, resolved.fleetEngagements().size());
        assertTrue(resolved.fleetEngagements().getFirst().destroyedShipIds().contains("freighter_1"));
        assertTrue(resolved.independentShips().isEmpty());
        assertEquals("freighter_1", resolved.fleetEngagements().getFirst().defenderFleetId());
    }
    @Test
    void orbitalStationFightsThroughTheSharedFleetEncounterFlowAndPersistsDamage() {
        var gun = com.spaceconquest.engine.ship.CombatModuleCatalog.module(com.spaceconquest.engine.ship.CombatModuleCatalog.GUN);
        var stationGun = new com.spaceconquest.engine.macrostructure.StationModule("station-gun", "Station gun",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_DEFENSIVE_PLATFORM, 1, gun.dryMassKg(),
                gun.powerDrawKw(), 0, Map.of(), "industrial_worker", 1, true).withCombatModule(gun);
        var sensor = com.spaceconquest.engine.ship.SensorModuleCatalog.module(com.spaceconquest.engine.ship.SensorModuleCatalog.BASIC);
        var stationSensor = new com.spaceconquest.engine.macrostructure.StationModule("station-sensor", "Station sensor",
                sensor.id(), 1, sensor.dryMassKg(), sensor.powerDrawKw(), 0, Map.of(), "industrial_worker", 1, true);
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Defense station", "sol", "earth",
                "vulkan", "PUBLIC_STATE", 10, List.of(stationGun, stationSensor), Map.of(gun.ammunitionId(), 1000.0),
                1000, 0, 0, 0, 10_000, 10_000, "steel", 2, true);
        var attacker = new Fleet("attacker", "Attacker", "terran", "sol", "", 0, 0, 0, false,
                "AGGRESSIVE", List.of(ship("a1", "terran", 1000)),
                FleetLocation.at(FleetLocation.Site.docked("station")));
        var state = GameState.builder().turn(18).shipDesigns(List.of(design("terran")))
                .empires(List.of(empire("terran"), empire("vulkan"))).fleets(List.of(attacker))
                .orbitalStations(List.of(station))
                .diplomaticRelations(List.of(new DiplomaticRelation("terran", "vulkan", "TOTAL_WAR", 0.0))).build();
        var schedule = new CombatEncounterSchedule(new TacticalCombatProcessor(new Random(42)), List::of);
        schedule.setMinuteMode(true);
        GameState resolved = schedule.resolveMinute(state);
        assertEquals(1, resolved.fleetEngagements().size());
        assertEquals("station", resolved.fleetEngagements().getFirst().attackerFleetId());
        assertEquals("station", resolved.fleetEngagements().getFirst().siteEntityId());
        assertTrue(resolved.orbitalStations().getFirst().storedCargoKg().get(gun.ammunitionId()) < 1000);
        assertTrue(resolved.orbitalStations().getFirst().currentHullHealth() < 10_000);
        assertTrue(resolved.fleets().stream().noneMatch(fleet -> fleet.id().startsWith(StationCombatParticipant.PREFIX)));
    }

    @Test
    void combatDamageSetsOrbitalFactoryWreckSeverityAndScalesItsInstalledStock() {
        var factoryDesign = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign
                .create("orbital_copper_smelting");
        var installedSources = new java.util.HashMap<>(factoryDesign.constructionMaterialsKg());
        double toolsKg = installedSources.remove("metalworking_tools_l0");
        installedSources.put("metalworking_tools_l1", toolsKg);
        var factory = factoryDesign.module("factory").withInstalledMaterialSources(installedSources);
        var gun = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.GUN);
        var stationGun = new com.spaceconquest.engine.macrostructure.StationModule("gun", "Station gun",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_DEFENSIVE_PLATFORM, 1,
                gun.dryMassKg(), gun.powerDrawKw(), 0, Map.of(), "industrial_worker", 1, true)
                .withCombatModule(gun);
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Foundry station",
                "sol", "earth", "vulkan", "PUBLIC_STATE", 40, List.of(factory, stationGun),
                Map.of(gun.ammunitionId(), 0.0), 0, 0, 0, 0, 1, 100, "steel", 0, true)
                .withConstructionMaterialSources(Map.of("formed_ship_structure_l4", 12_000.0,
                        "steel_armor_plate_l3", 1_500.0));
        var attacker = fleet("attacker", "terran", List.of(ship("attacker-ship", "terran", 1_000_000)))
                .withLocation(FleetLocation.at(FleetLocation.Site.docked(station.id())));
        var state = GameState.builder().turn(25).shipDesigns(List.of(design("terran")))
                .empires(List.of(empire("terran"), empire("vulkan"))).fleets(List.of(attacker))
                .orbitalStations(List.of(station))
                .diplomaticRelations(List.of(new DiplomaticRelation("terran", "vulkan", "TOTAL_WAR", 0)))
                .build();

        var resolved = new TacticalFleetEncounterResolver(new TacticalCombatProcessor(new Random(42)), List::of, 1)
                .resolveEncounters(state);
        var wreck = resolved.fleetEngagements().getFirst().debrisFields().stream()
                .filter(field -> field.id().equals("wreck:station:station")).findFirst().orElseThrow();

        assertTrue(wreck.destructionSeverity() > 0);
        assertTrue(wreck.destructionSeverity() < 1);
        assertEquals(toolsKg * (1 - wreck.destructionSeverity()),
                wreck.recoverableMaterialsKg().get("metalworking_tools_l1"), 1e-6);
        assertEquals(12_000.0 * (1 - wreck.destructionSeverity()),
                wreck.recoverableMaterialsKg().get("formed_ship_structure_l4"), 1e-6);
        assertEquals(1_500.0 * (1 - wreck.destructionSeverity()),
                wreck.recoverableMaterialsKg().get("steel_armor_plate_l3"), 1e-6);
        assertTrue(wreck.foreignApplicationIds().contains("orbital_copper_smelting"));
    }

    @Test
    void orbitalStationShedsIndustryWhenCombatWeaponLoadExceedsGeneration() {
        var resolved = resolveStationPowerCombat(60);
        var station = resolved.orbitalStations().getFirst();
        assertFalse(station.modules().stream().filter(module -> module.id().equals("industry"))
                .findFirst().orElseThrow().isOnline());
        assertTrue(station.modules().stream().filter(module -> module.id().equals("life-support"))
                .findFirst().orElseThrow().isOnline());
        assertTrue(station.modules().stream().filter(module -> module.id().equals("station-gun"))
                .findFirst().orElseThrow().isOnline());
        assertEquals(10, station.currentPowerDemandKw(), 1e-6);
    }
    @Test
    void stationDoesNotResumeAnOfflineWeaponUnlessItsCombatLoadFitsGeneration() {
        var scenario = stationPowerCombatScenario(60, 1);
        var station = scenario.state().orbitalStations().getFirst();
        var modules = station.modules().stream().map(module -> module.id().equals("station-gun")
                || module.id().equals("industry") ? withModuleOnline(module, false) : module).toList();
        var brownout = new com.spaceconquest.engine.macrostructure.OrbitalStation(station.id(), station.name(),
                station.systemId(), station.planetOrbitId(), station.ownerEntityId(), station.ownershipType(),
                station.totalSlots(), modules, station.storedCargoKg(), 60, 10,
                station.currentShieldHealth(), station.maxShieldHealth(), station.currentHullHealth(),
                station.maxHullHealth(), station.armorMaterialId(), station.armorThicknessCm(), station.isOperational(),
                station.populations(), station.parkingAltitudeKm(), station.orbitalPhaseRadians(),
                station.storedOreInventory(), station.storedFuelKg(), station.fuelPreservation());
        var grid = new com.spaceconquest.engine.industry.PowerGridState(station.id(), 60, 10, 50,
                500, 500, true);
        GameState state = scenario.state().toBuilder().orbitalStations(List.of(brownout))
                .powerGrids(List.of(grid)).build();
        GameState prepared = StationCombatParticipant.prepareForCombat(state, station.id());
        assertFalse(online(prepared, "station-gun"),
                "the gun's combat firing load exceeds the 50 kW left after life support");
        assertTrue(online(prepared, "industry"),
                "industry can use the generation left when the weapon remains offline");
        assertEquals(60, prepared.orbitalStations().getFirst().currentPowerDemandKw(), 1e-9);
    }
    @Test
    void stationResumesCombatSystemsBeforeIndustryRegardlessOfModuleOrder() {
        var scenario = stationPowerCombatScenario(100, 1);
        var station = scenario.state().orbitalStations().getFirst();
        var byId = station.modules().stream().collect(java.util.stream.Collectors.toMap(
                com.spaceconquest.engine.macrostructure.StationModule::id, module -> module));
        var modules = List.of(withModuleOnline(byId.get("industry"), false),
                withModuleOnline(byId.get("station-gun"), false), byId.get("life-support"), byId.get("generator"));
        var brownout = new com.spaceconquest.engine.macrostructure.OrbitalStation(station.id(), station.name(),
                station.systemId(), station.planetOrbitId(), station.ownerEntityId(), station.ownershipType(),
                station.totalSlots(), modules, station.storedCargoKg(), 100, 10,
                station.currentShieldHealth(), station.maxShieldHealth(), station.currentHullHealth(),
                station.maxHullHealth(), station.armorMaterialId(), station.armorThicknessCm(), station.isOperational(),
                station.populations(), station.parkingAltitudeKm(), station.orbitalPhaseRadians(),
                station.storedOreInventory(), station.storedFuelKg(), station.fuelPreservation());
        var grid = new com.spaceconquest.engine.industry.PowerGridState(station.id(), 100, 10, 90,
                500, 500, true);
        GameState state = scenario.state().toBuilder().orbitalStations(List.of(brownout))
                .powerGrids(List.of(grid)).build();
        GameState prepared = StationCombatParticipant.prepareForCombat(state, station.id());
        assertTrue(online(prepared, "station-gun"), "the available combat generation should resume the weapon");
        assertFalse(online(prepared, "industry"),
                "the weapon's rated combat load takes priority over an industry restart");
    }
    @Test
    void stationShedsRunningIndustryToResumeAnOfflineWeaponForCombat() {
        var scenario = stationPowerCombatScenario(100, 1);
        var station = scenario.state().orbitalStations().getFirst();
        var byId = station.modules().stream().collect(java.util.stream.Collectors.toMap(
                com.spaceconquest.engine.macrostructure.StationModule::id, module -> module));
        var modules = List.of(byId.get("industry"), withModuleOnline(byId.get("station-gun"), false),
                byId.get("life-support"), byId.get("generator"));
        var brownout = new com.spaceconquest.engine.macrostructure.OrbitalStation(station.id(), station.name(),
                station.systemId(), station.planetOrbitId(), station.ownerEntityId(), station.ownershipType(),
                station.totalSlots(), modules, station.storedCargoKg(), 100, 60,
                station.currentShieldHealth(), station.maxShieldHealth(), station.currentHullHealth(),
                station.maxHullHealth(), station.armorMaterialId(), station.armorThicknessCm(), station.isOperational(),
                station.populations(), station.parkingAltitudeKm(), station.orbitalPhaseRadians(),
                station.storedOreInventory(), station.storedFuelKg(), station.fuelPreservation());
        var grid = new com.spaceconquest.engine.industry.PowerGridState(station.id(), 100, 60, 40,
                500, 500, false);
        GameState state = scenario.state().toBuilder().orbitalStations(List.of(brownout))
                .powerGrids(List.of(grid)).build();
        GameState prepared = StationCombatParticipant.prepareForCombat(state, station.id());
        assertTrue(online(prepared, "station-gun"));
        assertFalse(online(prepared, "industry"),
                "combat weapons should displace an already-running factory when combined demand exceeds generation");
        assertTrue(online(prepared, "life-support"));
    }
    @Test
    void orbitalStationUsesBatteryForLifeSupportAndWeaponsDuringPowerLoss() {
        var resolved = resolveStationPowerCombat(0);
        var station = resolved.orbitalStations().getFirst();
        assertFalse(station.modules().stream().filter(module -> module.id().equals("industry"))
                .findFirst().orElseThrow().isOnline());
        assertTrue(station.modules().stream().filter(module -> module.id().equals("life-support"))
                .findFirst().orElseThrow().isOnline());
        assertTrue(station.modules().stream().filter(module -> module.id().equals("station-gun"))
                .findFirst().orElseThrow().isOnline());
        var grid = resolved.powerGrids().stream().filter(item -> item.entityId().equals("station-power-test"))
                .findFirst().orElseThrow();
        assertTrue(grid.currentStoredKwh() < 500, "combat load should draw from the station battery");
        var poweredAgain = new com.spaceconquest.engine.macrostructure.OrbitalStation(station.id(), station.name(),
                station.systemId(), station.planetOrbitId(), station.ownerEntityId(), station.ownershipType(),
                station.totalSlots(), station.modules(), station.storedCargoKg(), 60, station.currentPowerDemandKw(),
                station.currentShieldHealth(), station.maxShieldHealth(), station.currentHullHealth(),
                station.maxHullHealth(), station.armorMaterialId(), station.armorThicknessCm(), station.isOperational(),
                station.populations(), station.parkingAltitudeKm(), station.orbitalPhaseRadians(),
                station.storedOreInventory(), station.storedFuelKg(), station.fuelPreservation());
        var noEnemy = resolved.toBuilder().fleets(List.of()).orbitalStations(List.of(poweredAgain)).build();
        GameState resumed = new TacticalFleetEncounterResolver(new TacticalCombatProcessor(new Random(42)), List::of, 1)
                .resolveEncounters(noEnemy);
        assertTrue(resumed.orbitalStations().getFirst().modules().stream()
                .filter(module -> module.id().equals("industry")).findFirst().orElseThrow().isOnline(),
                "industry should resume after combat when generation can carry the normal load");
    }
    @Test
    void stationKeepsIndustryOfflineAcrossOverlappingMinuteBattlesAndResumesAfterLastThreat() throws Exception {
        var scenario = stationPowerCombatScenario(0, 2);
        var schedule = scenario.schedule();
        var original = scenario.state().orbitalStations().getFirst();
        var modules = new java.util.ArrayList<>(original.modules());
        modules.add(com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_fission_reactor").module().withPayroll(8, 0));
        var fueled = original.withCombatState(original.currentHullHealth(), original.currentShieldHealth(),
                original.storedCargoKg(), modules).addFuel(Map.of("refined_uranium", 1.0));
        GameState initial = scenario.state().toBuilder().orbitalStations(List.of(fueled)).build();
        GameState inCombat = schedule.resolveMinute(initial);
        assertTrue(schedule.stationCombatActive("station-power-test"));
        assertFalse(online(inCombat, "industry"));
        double drawBeforeSave = inCombat.powerGrids().getFirst().lastCombatBatteryDrawKwh();
        assertTrue(drawBeforeSave > 0, "combat update should record battery energy actually consumed");
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var saved = SaveGame.fromGameState(inCombat, "now", 1, "now");
        GameState loaded = mapper.readValue(mapper.writeValueAsString(saved), SaveGame.class)
                .toGameState(inCombat.turn(), "RUNNING");
        assertEquals(drawBeforeSave, loaded.powerGrids().getFirst().lastCombatBatteryDrawKwh(), 1e-9,
                "save/load should preserve the latest combat battery draw");
        assertTrue(loaded.powerGrids().getFirst().combatIndustrySuspended(),
                "the combat industry suspension must survive save/load");
        assertEquals(400, loaded.orbitalStations().getFirst().modules().stream()
                .filter(module -> module.id().equals("station-battery")).findFirst().orElseThrow()
                .powerStorageDischargeKw(), 1e-9, "save/load should preserve battery discharge capability");
        schedule = new CombatEncounterSchedule(new TacticalCombatProcessor(new Random(42)), List::of);
        schedule.setMinuteMode(true);
        inCombat = schedule.resolveMinute(loaded);
        assertTrue(schedule.stationCombatActive("station-power-test"),
                "the encounter scheduler should reconstruct active station combat after loading");
        assertFalse(online(inCombat, "industry"), "loading must preserve the station's combat load shedding");
        double firstCharge = inCombat.powerGrids().getFirst().currentStoredKwh();
        double multiBattleDraw = inCombat.powerGrids().getFirst().lastCombatBatteryDrawKwh();
        var singleBattle = stationPowerCombatScenario(0, 1);
        var singleBattleResult = singleBattle.schedule().resolveMinute(singleBattle.state());
        double singleBattleCharge = singleBattleResult.powerGrids().getFirst().currentStoredKwh();
        assertTrue(firstCharge < singleBattleCharge,
                "a station's battery must pay for each enemy engagement in the same combat interval");
        assertTrue(multiBattleDraw > singleBattleResult.powerGrids().getFirst().lastCombatBatteryDrawKwh(),
                "combat telemetry must accumulate battery draw across those engagements");
        var dailyPower = new com.spaceconquest.engine.macrostructure.OrbitalStationPowerProcessor().process(
                inCombat.orbitalStations(), inCombat.powerGrids(), List.of(),
                new com.spaceconquest.engine.macrostructure.MacroStructureProcessor(),
                schedule::stationCombatActive);
        assertFalse(dailyPower.stations().getFirst().modules().stream()
                .filter(module -> module.id().equals("industry")).findFirst().orElseThrow().isOnline(),
                "daily station dispatch must not restart industry during an active battle");
        assertTrue(dailyPower.powerGrids().getFirst().isDeficitBrownoutActive(),
                "daily dispatch must retain combat brownout while weapon systems rely on emergency power");
        assertEquals(firstCharge, dailyPower.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "the day boundary must not apply another full day of battery discharge during combat");
        assertEquals(1000, dailyPower.stations().getFirst().currentPowerGenerationKw(), 1e-9);
        assertTrue(dailyPower.powerGrids().getFirst().combatIndustrySuspended());
        assertEquals(0, dailyPower.stations().getFirst().storedFuelKg().getOrDefault("refined_uranium", 0.0), 1e-9);
        GameState afterDay = inCombat.toBuilder().orbitalStations(dailyPower.stations())
                .powerGrids(dailyPower.powerGrids()).build();
        GameState nextMinute = schedule.resolveMinute(afterDay);
        assertTrue(schedule.stationCombatActive("station-power-test"));
        assertFalse(online(nextMinute, "industry"));
        assertTrue(nextMinute.powerGrids().getFirst().combatIndustrySuspended(),
                "industry remains suspended even after generation recovers during battle");
        assertTrue(nextMinute.powerGrids().getFirst().currentStoredKwh() <= 500,
                "combat charge remains bounded by installed battery capacity");
        assertEquals(0, nextMinute.orbitalStations().getFirst().storedFuelKg()
                .getOrDefault("refined_uranium", 0.0), 1e-9);
        List<Fleet> survivingThreats = nextMinute.fleets().stream()
                .filter(fleet -> fleet.id().startsWith("power-attacker-")).toList();
        assertTrue(survivingThreats.size() >= 2, "both hostile fleets should remain for the overlapping-threat check");
        GameState oneThreatLeft = schedule.resolveMinute(nextMinute.withFleets(List.of(survivingThreats.getFirst())));
        assertTrue(schedule.stationCombatActive("station-power-test"),
                "one remaining hostile fleet must keep the station in combat dispatch");
        assertFalse(online(oneThreatLeft, "industry"));
        checkFuelExhaustionAndRecovery(oneThreatLeft, schedule);
    }
    private void checkFuelExhaustionAndRecovery(GameState oneThreatLeft, CombatEncounterSchedule schedule) {
        double chargeBeforeSecondDay = oneThreatLeft.powerGrids().getFirst().currentStoredKwh();
        var exhaustedPower = new com.spaceconquest.engine.macrostructure.OrbitalStationPowerProcessor().process(
                oneThreatLeft.orbitalStations(), oneThreatLeft.powerGrids(), List.of(),
                new com.spaceconquest.engine.macrostructure.MacroStructureProcessor(), schedule::stationCombatActive);
        assertEquals(0, exhaustedPower.stations().getFirst().currentPowerGenerationKw(), 1e-9);
        assertEquals(chargeBeforeSecondDay, exhaustedPower.powerGrids().getFirst().currentStoredKwh(), 1e-9);
        GameState exhausted = oneThreatLeft.toBuilder().orbitalStations(exhaustedPower.stations())
                .powerGrids(exhaustedPower.powerGrids()).build();
        GameState emergency = schedule.resolveMinute(exhausted);
        assertTrue(schedule.stationCombatActive("station-power-test"));
        assertFalse(online(emergency, "industry"));
        assertTrue(emergency.powerGrids().getFirst().currentStoredKwh() < chargeBeforeSecondDay,
                "the battery supplies combat loads after reactor fuel is exhausted");
        GameState recovered = schedule.resolveMinute(emergency.withFleets(List.of()));
        assertFalse(schedule.stationCombatActive("station-power-test"));
        assertFalse(recovered.powerGrids().getFirst().combatIndustrySuspended());
        assertFalse(online(recovered, "industry"), "industry awaits sufficient generation after combat");
        var refueled = recovered.orbitalStations().getFirst().addFuel(Map.of("refined_uranium", 10.0));
        var restored = new com.spaceconquest.engine.macrostructure.OrbitalStationPowerProcessor().process(
                List.of(refueled), recovered.powerGrids(), List.of(),
                new com.spaceconquest.engine.macrostructure.MacroStructureProcessor(), ignored -> false);
        assertTrue(restored.stations().getFirst().modules().stream()
                .filter(module -> module.id().equals("industry")).findFirst().orElseThrow().isOnline());
        assertEquals(10_000, restored.stations().getFirst().currentPowerGenerationKw(), 1e-9);
    }
    @Test
    void stationRecordsCombatBrownoutWhenNoIndustryModuleCanBeShed() {
        var scenario = stationPowerCombatScenario(0, 1);
        var station = scenario.state().orbitalStations().getFirst();
        var modules = station.modules().stream().filter(module -> !module.id().equals("industry")).toList();
        var stationWithoutIndustry = station.withCombatState(station.currentHullHealth(),
                station.currentShieldHealth(), station.storedCargoKg(), modules);
        var state = scenario.state().toBuilder().orbitalStations(List.of(stationWithoutIndustry)).build();
        var prepared = StationCombatParticipant.prepareForCombat(state, station.id());
        assertTrue(prepared.powerGrids().getFirst().isDeficitBrownoutActive(),
                "combat power deficit should be recorded even when all remaining modules stay online");
        GameState powered = withStationGeneration(prepared, 60);
        GameState recovered = StationCombatParticipant.resumeAfterCombat(powered, station.id());
        assertFalse(recovered.powerGrids().getFirst().isDeficitBrownoutActive(),
                "brownout should clear when generation covers the station after combat, even if no module resumes");
    }
    @Test
    void stationWithEmptyEmergencyBatteryKeepsCombatContactButCannotFireUntilPowerReturns() {
        var scenario = stationPowerCombatScenario(0, 1, 0);
        GameState depleted = scenario.schedule().resolveMinute(scenario.state());
        assertTrue(scenario.schedule().stationCombatActive("station-power-test"),
                "a station remains in combat even after its powered weapon shuts down");
        assertFalse(online(depleted, "station-gun"));
        assertFalse(online(depleted, "life-support"));
        assertFalse(online(depleted, "industry"));
        assertTrue(depleted.powerGrids().getFirst().isDeficitBrownoutActive());
        assertEquals(1000, depleted.orbitalStations().getFirst().storedCargoKg()
                .get(com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                        com.spaceconquest.engine.ship.CombatModuleCatalog.GUN).ammunitionId()), 1e-9,
                "an empty battery must prevent station weapon fire");
        GameState powered = withStationGeneration(depleted.withFleets(List.of()), 60);
        GameState resumed = scenario.schedule().resolveMinute(powered);
        assertFalse(scenario.schedule().stationCombatActive("station-power-test"));
        assertTrue(online(resumed, "life-support"));
        assertTrue(online(resumed, "station-gun"));
        assertTrue(online(resumed, "industry"));
    }
    @Test
    void stationSurvivesBatteryExhaustionDuringAnOngoingBattle() throws Exception {
        var scenario = stationPowerCombatScenario(0, 1, 2);
        var initialStation = scenario.state().orbitalStations().getFirst();
        var reactor = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_fission_reactor").module().withPayroll(8, 0);
        var poweredControl = new com.spaceconquest.engine.macrostructure.StationModule("station-control", "Control",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_CONTROL, 1, 100, 10, 0,
                Map.of(), "technician", 1, true);
        var initialModules = initialStation.modules().stream().map(module -> module.id().equals("station-control")
                ? poweredControl : module).toList();
        var equipped = initialStation.withCombatState(initialStation.currentHullHealth(),
                initialStation.currentShieldHealth(), initialStation.storedCargoKg(),
                java.util.stream.Stream.concat(initialModules.stream(), java.util.stream.Stream.of(reactor))
                        .toList());
        equipped = new com.spaceconquest.engine.macrostructure.OrbitalStation(equipped.id(), equipped.name(),
                equipped.systemId(), equipped.planetOrbitId(), equipped.ownerEntityId(), equipped.ownershipType(),
                equipped.totalSlots(), equipped.modules(), equipped.storedCargoKg(), equipped.currentPowerGenerationKw(),
                equipped.currentPowerDemandKw() + 10, equipped.currentShieldHealth(), equipped.maxShieldHealth(),
                equipped.currentHullHealth(), equipped.maxHullHealth(), equipped.armorMaterialId(),
                equipped.armorThicknessCm(), equipped.isOperational(), equipped.populations(), equipped.parkingAltitudeKm(),
                equipped.orbitalPhaseRadians(), equipped.storedOreInventory(), equipped.storedFuelKg(), equipped.fuelPreservation());
        GameState initial = scenario.state().toBuilder().orbitalStations(List.of(equipped)).build();
        GameState state = scenario.schedule().resolveMinute(initial);
        assertTrue(state.powerGrids().getFirst().currentStoredKwh() < 2);
        for (int minute = 0; minute < 10 && state.powerGrids().getFirst().currentStoredKwh() > 1e-9; minute++) state = scenario.schedule().resolveMinute(state);
        state = scenario.schedule().resolveMinute(state);
        assertEquals(0, state.powerGrids().getFirst().currentStoredKwh(), 1e-9);
        assertTrue(scenario.schedule().stationCombatActive("station-power-test"));
        assertFalse(online(state, "station-gun"));
        assertFalse(online(state, "life-support"));
        assertFalse(online(state, "industry"));
        var daily = new com.spaceconquest.engine.macrostructure.OrbitalStationPowerProcessor().process(
                state.orbitalStations(), state.powerGrids(), List.of(),
                new com.spaceconquest.engine.macrostructure.MacroStructureProcessor(), scenario.schedule()::stationCombatActive);
        state = state.toBuilder().orbitalStations(daily.stations()).powerGrids(daily.powerGrids()).build();
        assertFalse(state.orbitalStations().getFirst().isOperational());
        state = scenario.schedule().resolveMinute(state);
        assertTrue(scenario.schedule().stationCombatActive("station-power-test"),
                "an unpowered station remains a combat target after the daily update");
        var disabled = state.orbitalStations().getFirst();
        var refuelStore = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("external_propellant_storage").module();
        var withStorage = disabled.withCombatState(disabled.currentHullHealth(), disabled.currentShieldHealth(),
                disabled.storedCargoKg(), java.util.stream.Stream.concat(disabled.modules().stream(),
                        java.util.stream.Stream.of(refuelStore)).toList());
        var refueled = withStorage.addFuel(Map.of("refined_uranium", 1.0));
        var restart = new com.spaceconquest.engine.macrostructure.OrbitalStationPowerProcessor().process(
                List.of(refueled), state.powerGrids(), List.of(),
                new com.spaceconquest.engine.macrostructure.MacroStructureProcessor(), scenario.schedule()::stationCombatActive);
        state = state.toBuilder().orbitalStations(restart.stations()).powerGrids(restart.powerGrids()).build();
        assertEquals(1000, state.orbitalStations().getFirst().currentPowerGenerationKw(), 1e-9);
        assertTrue(online(state, "station-control"));
        assertTrue(state.orbitalStations().getFirst().isOperational());
        assertTrue(state.powerGrids().getFirst().combatIndustrySuspended());
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var saved = SaveGame.fromGameState(state, "now", 1, "now");
        GameState loaded = mapper.readValue(mapper.writeValueAsString(saved), SaveGame.class).toGameState(state.turn(), "RUNNING");
        var restartedSchedule = new CombatEncounterSchedule(new TacticalCombatProcessor(new Random(42)), List::of); restartedSchedule.setMinuteMode(true);
        GameState resumed = restartedSchedule.resolveMinute(loaded);
        assertTrue(restartedSchedule.stationCombatActive("station-power-test"));
        assertTrue(online(resumed, "life-support"));
        assertTrue(online(resumed, "station-gun"));
        assertTrue(resumed.orbitalStations().getFirst().isOperational());
        assertFalse(online(resumed, "industry"));
        assertTrue(resumed.powerGrids().getFirst().combatIndustrySuspended());
        GameState recovered = restartedSchedule.resolveMinute(resumed.withFleets(List.of()));
        assertTrue(online(recovered, "industry"));
    }
    @Test
    void stationCombatCannotExceedInstalledBatteryDischargeRate() {
        var scenario = stationPowerCombatScenario(0, 1, 500);
        var station = scenario.state().orbitalStations().getFirst();
        var modules = station.modules().stream().map(module -> module.id().equals("station-battery")
                ? new com.spaceconquest.engine.macrostructure.StationModule(module.id(), module.name(), module.type(),
                module.slotSize(), module.dryMassKg(), module.powerDrawKw(), module.powerOutputKw(),
                module.powerStorageCapacityKwh(), module.materialInputs(), module.workforceProfessionId(),
                module.requiredWorkers(), module.isOnline(), module.paidWorkers(), module.dailyWageCostsCredits(),
                module.cargoCapacityKg(), module.fuelStorageCapacityKg(), module.habitationSupportCapacity(),
                module.foodProductionCapacityKgPerDay(), module.cultivationFacilityCapacitySlots(),
                module.resourceRecovery(), module.combatModule(), module.combatDamage(), module.powerFuelMaterialId(),
                module.powerFuelKgPerDay(), module.productionApplicationId(), module.powerStorageChargeKw(), 1)
                : module).toList();
        var limitedStation = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), modules);
        GameState state = scenario.state().toBuilder().orbitalStations(List.of(limitedStation)).build();
        GameState resolved = scenario.schedule().resolveMinute(state);
        String ammunition = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.GUN).ammunitionId();
        assertEquals(1000, resolved.orbitalStations().getFirst().storedCargoKg().get(ammunition), 1e-9,
                "stored energy must not let the station fire beyond its installed discharge rating");
    }
    @Test
    void stationBatteryPaysActualUpkeepAndFiredSalvoEnergy() {
        var scenario = stationPowerCombatScenario(0, 1, 500);
        var prepared = StationCombatParticipant.prepareParticipant(scenario.state(), "station-power-test");
        var ship = prepared.fleet().ships().getFirst();
        double stationLoadKw = prepared.design().powerProfile().hotelKw();
        var result = com.spaceconquest.engine.ship.ShipCombatPower.roundThreats(ship, prepared.design(),
                1.0 / 60, true, false, 0, List.of());
        assertEquals(12, stationLoadKw, 1e-9,
                "combat upkeep must combine station loads and weapon overhead not already included there");
        assertEquals(1, result.paidWeaponKwh(), 1e-9);
        assertEquals(500 - stationLoadKw / 60 - result.paidWeaponKwh(),
                result.ship().powerState().batteryChargeKwh(), 1e-9,
                "battery energy must decrease by actual upkeep and paid weapon energy");
    }
    @Test
    void stationBatteryChargesFromActualCombatSurplusWithinItsRatedLimit() {
        var scenario = stationPowerCombatScenario(500, 1, 400);
        var prepared = StationCombatParticipant.prepareParticipant(scenario.state(), "station-power-test");
        var result = com.spaceconquest.engine.ship.ShipCombatPower.roundThreats(
                prepared.fleet().ships().getFirst(), prepared.design(), 1.0 / 60,
                true, false, 0, List.of(), 500);
        assertEquals(403, result.ship().powerState().batteryChargeKwh(), 1e-9,
                "a minute at the 200 kW input limit stores 3 kWh after 90% charging efficiency");
    }
    @Test
    void stationCombatPowerProfileAddsCapacityAndRatesFromEveryInstalledBattery() {
        var scenario = stationPowerCombatScenario(0, 1, 500);
        var station = scenario.state().orbitalStations().getFirst();
        var template = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_power_storage").module();
        var modules = new java.util.ArrayList<>(station.modules().stream()
                .filter(module -> !module.id().equals("station-battery")).toList());
        modules.add(batteryWithId(template, "battery-one"));
        modules.add(batteryWithId(template, "battery-two"));
        var expanded = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), modules);
        var state = scenario.state().toBuilder().orbitalStations(List.of(expanded)).build();
        var profile = StationCombatParticipant.prepareParticipant(state, station.id()).design().powerProfile();
        assertEquals(2000, profile.batteryKwh(), 1e-9);
        assertEquals(400, profile.chargeKw(), 1e-9);
        assertEquals(800, profile.dischargeKw(), 1e-9);
    }
    @Test
    void removedStationBatteryCannotUseCachedCapacityOrChargeInCombat() {
        var scenario = stationPowerCombatScenario(0, 1, 500);
        var station = scenario.state().orbitalStations().getFirst();
        var modules = station.modules().stream()
                .filter(module -> !module.id().equals("station-battery")).toList();
        var withoutBattery = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), modules);
        var state = scenario.state().toBuilder().orbitalStations(List.of(withoutBattery)).build();
        var prepared = StationCombatParticipant.prepareParticipant(state, station.id());
        assertEquals(0, prepared.design().powerProfile().batteryKwh(), 1e-9);
        assertEquals(0, prepared.design().powerProfile().chargeKw(), 1e-9);
        assertEquals(0, prepared.design().powerProfile().dischargeKw(), 1e-9);
        assertEquals(0, prepared.fleet().ships().getFirst().powerState().batteryChargeKwh(), 1e-9);
        assertEquals(0, prepared.state().powerGrids().getFirst().batteryCapacityKwh(), 1e-9);
        assertEquals(0, prepared.state().powerGrids().getFirst().currentStoredKwh(), 1e-9);
    }
    @Test
    void combatStartupClampsStaleBatteryGridWhenGenerationCoversLoads() {
        var scenario = stationPowerCombatScenario(1000, 1, 500);
        var station = scenario.state().orbitalStations().getFirst();
        var modules = station.modules().stream()
                .filter(module -> !module.id().equals("station-battery")).toList();
        var withoutBattery = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), modules);
        var state = scenario.state().toBuilder().orbitalStations(List.of(withoutBattery)).build();
        var prepared = StationCombatParticipant.prepareForCombat(state, station.id());
        assertEquals(0, prepared.powerGrids().getFirst().batteryCapacityKwh(), 1e-9);
        assertEquals(0, prepared.powerGrids().getFirst().currentStoredKwh(), 1e-9,
                "cached grid charge cannot survive removal of the physical battery on the no-brownout path");
        assertFalse(prepared.powerGrids().getFirst().isDeficitBrownoutActive());
    }
    @Test
    void offlineStationBatteryRetainsChargeButCannotPowerCombatSystems() {
        var scenario = stationPowerCombatScenario(0, 1, 500);
        var station = scenario.state().orbitalStations().getFirst();
        var modules = station.modules().stream().map(module -> module.id().equals("station-battery")
                ? withModuleOnline(module, false) : module).toList();
        var offlineBatteryStation = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), modules);
        var state = scenario.state().toBuilder().orbitalStations(List.of(offlineBatteryStation)).build();
        var prepared = StationCombatParticipant.prepareParticipant(state, station.id());
        var result = com.spaceconquest.engine.ship.ShipCombatPower.roundThreats(
                prepared.fleet().ships().getFirst(), prepared.design(), 1.0 / 60, true, false, 0, List.of());
        assertEquals(500, prepared.design().powerProfile().batteryKwh(), 1e-9,
                "installed battery capacity remains physical even when its module is offline");
        assertEquals(0, prepared.design().powerProfile().dischargeKw(), 1e-9);
        assertEquals(500, prepared.fleet().ships().getFirst().powerState().batteryChargeKwh(), 1e-9);
        assertEquals(0, result.paidWeaponKwh(), 1e-9,
                "stored energy cannot fund weapon operation while the battery module is offline");
        assertEquals(500, result.ship().powerState().batteryChargeKwh(), 1e-9,
                "unavailable battery energy remains stored rather than being discharged");
    }
    private com.spaceconquest.engine.macrostructure.StationModule batteryWithId(
            com.spaceconquest.engine.macrostructure.StationModule module, String id) {
        return new com.spaceconquest.engine.macrostructure.StationModule(id, module.name(), module.type(),
                module.slotSize(), module.dryMassKg(), module.powerDrawKw(), module.powerOutputKw(),
                module.powerStorageCapacityKwh(), module.materialInputs(), module.workforceProfessionId(),
                module.requiredWorkers(), module.isOnline(), module.paidWorkers(), module.dailyWageCostsCredits(),
                module.cargoCapacityKg(), module.fuelStorageCapacityKg(), module.habitationSupportCapacity(),
                module.foodProductionCapacityKgPerDay(), module.cultivationFacilityCapacitySlots(),
                module.resourceRecovery(), module.combatModule(), module.combatDamage(), module.powerFuelMaterialId(),
                module.powerFuelKgPerDay(), module.productionApplicationId(), module.powerStorageChargeKw(),
                module.powerStorageDischargeKw());
    }
    @Test
    void stationPreservesLifeSupportBeforeSpendingItsLastChargeOnWeapons() {
        var scenario = stationPowerCombatScenario(0, 1, 0.17);
        GameState resolved = scenario.schedule().resolveMinute(scenario.state());
        String ammunitionId = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.GUN).ammunitionId();
        assertFalse(online(resolved, "life-support"), "life support shuts down after its final energy is spent");
        assertFalse(online(resolved, "industry"));
        assertEquals(1000, resolved.orbitalStations().getFirst().storedCargoKg().get(ammunitionId), 1e-9,
                "insufficient energy after essential loads must not fund a weapon salvo");
        assertEquals(0, resolved.powerGrids().getFirst().currentStoredKwh(), 1e-9);
    }
    @Test
    void stationPointDefenseUsesBatteryAfterLifeSupportAndStopsWhenEmpty() {
        var pointDefense = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.LASER_POINT_DEFENSE);
        var chargedScenario = stationPowerCombatScenario(0, 1, 2);
        GameState chargedState = withStationCombatModule(chargedScenario.state(), pointDefense);
        var chargedStation = StationCombatParticipant.prepareParticipant(chargedState, "station-power-test");
        var chargedMissile = incomingMissile("station-power-test");
        var chargedFlight = new GuidedMissileFlight("power-attacker-0", StationCombatParticipant.PREFIX
                + "station-power-test", List.of(chargedMissile));
        var chargedThreats = chargedFlight.incomingThreats(Double.POSITIVE_INFINITY, true);
        var chargedRound = com.spaceconquest.engine.ship.ShipCombatPower.roundThreats(
                chargedStation.fleet().ships().getFirst(), chargedStation.design(), 1.0 / 60, false, true,
                0, chargedThreats);
        var logs = new java.util.ArrayList<String>();
        var actions = new java.util.ArrayList<TacticalCombatProcessor.CombatActionReport>();
        chargedFlight.intercept(chargedRound.pointDefenseShots(), StationCombatParticipant.PREFIX
                + "station-power-test", logs, actions);
        assertEquals(1, chargedRound.pointDefenseInterceptions());
        assertEquals(pointDefense.operationalStats().get("pointDefenseShotKwh"), chargedRound.paidPointDefenseKwh(), 1e-9);
        assertTrue(chargedRound.ship().powerState().batteryChargeKwh() < 2);
        assertTrue(chargedFlight.snapshots().isEmpty());
        assertTrue(actions.stream().anyMatch(action -> action.phase().equals("POINT_DEFENSE")));
        var emptyScenario = stationPowerCombatScenario(0, 1, 0);
        var emptyStation = StationCombatParticipant.prepareParticipant(
                withStationCombatModule(emptyScenario.state(), pointDefense), "station-power-test");
        var emptyFlight = new GuidedMissileFlight("power-attacker-0", StationCombatParticipant.PREFIX
                + "station-power-test", List.of(incomingMissile("station-power-test")));
        var emptyRound = com.spaceconquest.engine.ship.ShipCombatPower.roundThreats(
                emptyStation.fleet().ships().getFirst(), emptyStation.design(), 1.0 / 60, false, true,
                0, emptyFlight.incomingThreats(Double.POSITIVE_INFINITY, true));
        emptyFlight.intercept(emptyRound.pointDefenseShots(), StationCombatParticipant.PREFIX
                + "station-power-test", logs, actions);
        assertEquals(0, emptyRound.pointDefenseInterceptions());
        assertEquals(0, emptyRound.paidPointDefenseKwh(), 1e-9);
        assertEquals(1, emptyFlight.snapshots().size(), "unpowered point defense leaves the missile in flight");
    }
    @Test
    void campaignStationPointDefenseInterceptsPersistedMissileAndSpendsBatteryAfterReload() throws Exception {
        var pointDefense = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.LASER_POINT_DEFENSE);
        var scenario = stationPowerCombatScenario(0, 1, 2);
        GameState state = withStationCombatModule(scenario.state(), pointDefense);
        state = withIncomingStationMissile(state, incomingMissile("station-power-test"));
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var saved = SaveGame.fromGameState(state, "now", 1, "now");
        state = mapper.readValue(mapper.writeValueAsString(saved), SaveGame.class).toGameState(state.turn(), "RUNNING");
        assertEquals(1, state.fleetEngagements().getFirst().activeProjectiles().size());
        var schedule = new CombatEncounterSchedule(new TacticalCombatProcessor(new Random(42)), List::of);
        schedule.setMinuteMode(true);
        GameState result = schedule.resolveMinute(state);
        var engagement = result.fleetEngagements().getLast();
        assertTrue(engagement.projectileEvents().stream().anyMatch(event ->
                event.status() == CombatProjectileEvent.Status.INTERCEPTED
                        && event.projectileId().equals("40000000-0000-0000-0000-000000000004")),
                () -> "events=" + engagement.projectileEvents() + "; logs=" + engagement.combatEvents()
                        + "; active=" + engagement.activeProjectiles());
        assertTrue(engagement.activeProjectiles().isEmpty());
        assertTrue(result.powerGrids().getFirst().currentStoredKwh() < 2,
                "station point defense should spend its battery charge");
        assertTrue(online(result, "life-support"));
        assertFalse(online(result, "industry"));
        assertTrue(schedule.stationCombatActive("station-power-test"));
        var dailyPower = new com.spaceconquest.engine.macrostructure.OrbitalStationPowerProcessor().process(
                result.orbitalStations(), result.powerGrids(), List.of(),
                new com.spaceconquest.engine.macrostructure.MacroStructureProcessor(),
                schedule::stationCombatActive);
        assertTrue(dailyPower.stations().getFirst().modules().stream()
                .filter(module -> module.id().equals("station-gun")).findFirst().orElseThrow().isOnline(),
                "daily brownout handling must keep active station defenses installed and online");
        assertTrue(dailyPower.stations().getFirst().modules().stream()
                .anyMatch(module -> module.id().equals(com.spaceconquest.engine.ship.SensorModuleCatalog.BASIC)
                        && module.isOnline()), "daily brownout handling must keep combat sensors online");
        assertFalse(dailyPower.stations().getFirst().modules().stream()
                .filter(module -> module.id().equals("industry")).findFirst().orElseThrow().isOnline());
    }
    @Test
    void campaignStationPointDefenseLeavesMissileInFlightWhenBatteryIsEmpty() {
        var pointDefense = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.LASER_POINT_DEFENSE);
        var scenario = stationPowerCombatScenario(0, 1, 0);
        GameState state = withStationCombatModule(scenario.state(), pointDefense);
        state = withIncomingStationMissile(state, incomingMissile("station-power-test"));
        GameState result = scenario.schedule().resolveMinute(state);
        var engagement = result.fleetEngagements().getLast();
        assertFalse(engagement.projectileEvents().stream().anyMatch(event ->
                event.status() == CombatProjectileEvent.Status.INTERCEPTED));
        assertTrue(engagement.activeProjectiles().stream().anyMatch(projectile ->
                projectile.id().equals("40000000-0000-0000-0000-000000000004")));
        assertTrue(result.powerGrids().getFirst().isDeficitBrownoutActive());
        assertFalse(online(result, "industry"));
        assertTrue(scenario.schedule().stationCombatActive("station-power-test"));
    }
    @Test
    void stationShieldRechargeUsesEmergencyBatteryAndStopsWithoutCharge() {
        var shield = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.SHIELD);
        var chargedScenario = stationPowerCombatScenario(0, 1, 500);
        GameState chargedState = withStationCombatModule(chargedScenario.state(), shield);
        chargedState = withStationBattery(chargedState, 5_000, 5_000);
        var charged = StationCombatParticipant.prepareParticipant(chargedState, "station-power-test");
        var shielded = com.spaceconquest.engine.ship.ShipCombatPower.roundThreats(
                charged.fleet().ships().getFirst(), charged.design(), 1.0 / 60,
                false, true, 0, List.of());
        assertTrue(shielded.ship().currentShieldHealth() > 100);
        assertTrue(shielded.ship().currentShieldHealth() <= 200);
        assertTrue(shielded.ship().powerState().batteryChargeKwh() < 5_000);
        assertFalse(online(charged.state(), "industry"));
        var emptyScenario = stationPowerCombatScenario(0, 1, 0);
        GameState emptyState = withStationCombatModule(emptyScenario.state(), shield);
        var empty = StationCombatParticipant.prepareParticipant(emptyState, "station-power-test");
        var unpowered = com.spaceconquest.engine.ship.ShipCombatPower.roundThreats(
                empty.fleet().ships().getFirst(), empty.design(), 1.0 / 60,
                false, true, 0, List.of());
        assertEquals(0, unpowered.ship().currentShieldHealth(), 1e-9,
                "a shield emitter with no emergency power cannot maintain its active shield");
        assertEquals(0, unpowered.ship().powerState().batteryChargeKwh(), 1e-9);
        assertFalse(online(empty.state(), "station-gun"));
    }
    @Test
    void stationShieldLoadUsesRatedRechargeInsteadOfFullShieldCapacity() {
        var shield = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.SHIELD);
        var scenario = stationPowerCombatScenario(0, 1, 0);
        GameState state = withStationCombatModule(scenario.state(), shield);
        double baselineDemand = state.orbitalStations().getFirst().currentPowerDemandKw();
        state = withStationGeneration(state, baselineDemand + 25);
        var prepared = StationCombatParticipant.prepareParticipant(state, "station-power-test");
        assertTrue(online(prepared.state(), "industry"),
                "rated shield recharge should fit within generation without shedding industry");
    }
    private GameState withStationBattery(GameState state, double capacityKwh, double chargeKwh) {
        var station = state.orbitalStations().stream()
                .filter(item -> item.id().equals("station-power-test")).findFirst().orElseThrow();
        var modules = station.modules().stream().map(module -> module.id().equals("station-battery")
                ? new com.spaceconquest.engine.macrostructure.StationModule(module.id(), module.name(), module.type(),
                module.slotSize(), module.dryMassKg(), module.powerDrawKw(), module.powerOutputKw(), capacityKwh,
                module.materialInputs(), module.workforceProfessionId(), module.requiredWorkers(), module.isOnline(),
                module.paidWorkers(), module.dailyWageCostsCredits(), module.cargoCapacityKg(),
                module.fuelStorageCapacityKg(), module.habitationSupportCapacity(), module.foodProductionCapacityKgPerDay(),
                module.cultivationFacilityCapacitySlots(), module.resourceRecovery(), module.combatModule(),
                module.combatDamage(), module.powerFuelMaterialId(), module.powerFuelKgPerDay(),
                module.productionApplicationId(), module.powerStorageChargeKw(), module.powerStorageDischargeKw())
                : module).toList();
        var updatedStation = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), modules);
        var grids = state.powerGrids().stream().map(grid -> grid.entityId().equals("station-power-test")
                ? new com.spaceconquest.engine.industry.PowerGridState(grid.entityId(), grid.totalGenerationKw(),
                grid.totalDemandKw(), grid.netBalanceKw(), capacityKwh, chargeKwh, grid.isDeficitBrownoutActive())
                : grid).toList();
        return state.toBuilder().orbitalStations(state.orbitalStations().stream()
                .map(item -> item.id().equals(updatedStation.id()) ? updatedStation : item).toList())
                .powerGrids(grids).build();
    }
    private GameState withIncomingStationMissile(GameState state, InFlightCombatProjectile projectile) {
        var record = new FleetEngagementRecord(state.turn(), "sol", "DOCKED", "station-power-test",
                "station-power-test", "vulkan", "power-attacker-0", "terran", "", List.of(), 1,
                null, List.of(), List.of(), List.of(projectile), List.of());
        return state.toBuilder().fleetEngagements(List.of(record)).build();
    }
    private InFlightCombatProjectile incomingMissile(String stationId) {
        var missile = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.MISSILE);
        return new InFlightCombatProjectile("40000000-0000-0000-0000-000000000004", "power-attacker-0",
                StationCombatParticipant.PREFIX + stationId, "power-a0", missile, 100, 100_000,
                500, 120, 120, false);
    }
    private GameState withStationCombatModule(GameState state,
            com.spaceconquest.engine.ship.ShipModule combatModule) {
        var station = state.orbitalStations().getFirst();
        var modules = new java.util.ArrayList<>(station.modules().stream().map(module -> module.id().equals("station-gun")
                ? new com.spaceconquest.engine.macrostructure.StationModule(module.id(), combatModule.name(),
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_DEFENSIVE_PLATFORM, 1,
                combatModule.dryMassKg(), combatModule.powerDrawKw(), 0, Map.of(), "industrial_worker", 1, true)
                .withCombatModule(combatModule) : module).toList());
        var sensor = com.spaceconquest.engine.ship.SensorModuleCatalog.stationModule(
                com.spaceconquest.engine.ship.SensorModuleCatalog.BASIC);
        boolean addSensor = modules.stream().noneMatch(module -> module.id().equals(sensor.id()));
        if (addSensor) modules.add(sensor);
        var control = new com.spaceconquest.engine.macrostructure.StationModule("station-control", "Station control",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_CONTROL, 1, 100, 0, 0,
                Map.of(), "technician", 1, true);
        if (modules.stream().noneMatch(module -> module.type().equalsIgnoreCase(control.type()))) modules.add(control);
        double demand = station.currentPowerDemandKw() + combatModule.powerDrawKw()
                + (addSensor ? sensor.powerDrawKw() : 0);
        double shieldCapacity = combatModule.operationalStats().getOrDefault("shieldCapacity", 0.0);
        double maxShield = shieldCapacity > 0 ? shieldCapacity : station.maxShieldHealth();
        double currentShield = shieldCapacity > 0 ? shieldCapacity / 2 : station.currentShieldHealth();
        var updated = new com.spaceconquest.engine.macrostructure.OrbitalStation(station.id(), station.name(),
                station.systemId(), station.planetOrbitId(), station.ownerEntityId(), station.ownershipType(),
                station.totalSlots(), modules, station.storedCargoKg(), station.currentPowerGenerationKw(), demand,
                currentShield, maxShield, station.currentHullHealth(), station.maxHullHealth(),
                station.armorMaterialId(), station.armorThicknessCm(), station.isOperational(), station.populations(),
                station.parkingAltitudeKm(), station.orbitalPhaseRadians(), station.storedOreInventory(),
                station.storedFuelKg(), station.fuelPreservation());
        var grids = state.powerGrids().stream().map(grid -> grid.entityId().equals(station.id())
                ? new com.spaceconquest.engine.industry.PowerGridState(grid.entityId(), grid.totalGenerationKw(),
                demand, grid.totalGenerationKw() - demand, grid.batteryCapacityKwh(), grid.currentStoredKwh(),
                grid.isDeficitBrownoutActive()) : grid).toList();
        return state.toBuilder().orbitalStations(List.of(updated)).powerGrids(grids).build();
    }
    private GameState withStationGeneration(GameState state, double generationKw) {
        var station = state.orbitalStations().getFirst();
        List<com.spaceconquest.engine.macrostructure.StationModule> modules = station.modules().stream()
                .map(module -> module.id().equals("generator")
                        ? new com.spaceconquest.engine.macrostructure.StationModule(module.id(), module.name(),
                        module.type(), module.slotSize(), module.dryMassKg(), module.powerDrawKw(), generationKw,
                        module.materialInputs(), module.workforceProfessionId(), module.requiredWorkers(), module.isOnline())
                        : module).toList();
        var powered = new com.spaceconquest.engine.macrostructure.OrbitalStation(station.id(), station.name(),
                station.systemId(), station.planetOrbitId(), station.ownerEntityId(), station.ownershipType(),
                station.totalSlots(), modules, station.storedCargoKg(), generationKw, station.currentPowerDemandKw(),
                station.currentShieldHealth(), station.maxShieldHealth(), station.currentHullHealth(), station.maxHullHealth(),
                station.armorMaterialId(), station.armorThicknessCm(), station.isOperational(), station.populations(),
                station.parkingAltitudeKm(), station.orbitalPhaseRadians(), station.storedOreInventory(),
                station.storedFuelKg(), station.fuelPreservation());
        var grid = new com.spaceconquest.engine.industry.PowerGridState(station.id(), generationKw,
                station.currentPowerDemandKw(), generationKw - station.currentPowerDemandKw(), 500, 0, true);
        return state.toBuilder().orbitalStations(List.of(powered)).powerGrids(List.of(grid)).build();
    }
    private boolean online(GameState state, String moduleId) {
        return state.orbitalStations().getFirst().modules().stream()
                .filter(module -> module.id().equals(moduleId)).findFirst().orElseThrow().isOnline();
    }
    private com.spaceconquest.engine.macrostructure.StationModule withModuleOnline(
            com.spaceconquest.engine.macrostructure.StationModule module, boolean online) {
        return new com.spaceconquest.engine.macrostructure.StationModule(module.id(), module.name(), module.type(),
                module.slotSize(), module.dryMassKg(), module.powerDrawKw(), module.powerOutputKw(),
                module.powerStorageCapacityKwh(), module.materialInputs(), module.workforceProfessionId(),
                module.requiredWorkers(), online, online ? module.paidWorkers() : 0,
                online ? module.dailyWageCostsCredits() : 0, module.cargoCapacityKg(), module.fuelStorageCapacityKg(),
                module.habitationSupportCapacity(), module.foodProductionCapacityKgPerDay(),
                module.cultivationFacilityCapacitySlots(), module.resourceRecovery(), module.combatModule(),
                module.combatDamage(), module.powerFuelMaterialId(), module.powerFuelKgPerDay(),
                module.productionApplicationId());
    }
    private GameState resolveStationPowerCombat(double generationKw) {
        var scenario = stationPowerCombatScenario(generationKw, 1);
        return scenario.schedule().resolveMinute(scenario.state());
    }
    private record StationPowerCombatScenario(GameState state, CombatEncounterSchedule schedule) {}
    private StationPowerCombatScenario stationPowerCombatScenario(double generationKw, int attackerCount) {
        return stationPowerCombatScenario(generationKw, attackerCount, 500);
    }
    private StationPowerCombatScenario stationPowerCombatScenario(double generationKw, int attackerCount,
                                                                    double batteryChargeKwh) {
        var gun = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.GUN);
        var stationGun = new com.spaceconquest.engine.macrostructure.StationModule("station-gun", "Station gun",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_DEFENSIVE_PLATFORM, 1, gun.dryMassKg(),
                0, 0, Map.of(), "industrial_worker", 1, true).withCombatModule(gun);
        var lifeSupport = new com.spaceconquest.engine.macrostructure.StationModule("life-support", "Life support",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_LIFE_SUPPORT, 1, 100, 10, 0,
                Map.of(), "technician", 1, true);
        var industry = new com.spaceconquest.engine.macrostructure.StationModule("industry", "Orbital factory",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_ORBITAL_FACTORY, 1, 1000, 50, 0, 0,
                Map.of(), "industrial_worker", 1, true, 1, 0, 0, 0, 0, 0, 0, null, null, null,
                null, 0, "orbital_copper_smelting");
        var generator = new com.spaceconquest.engine.macrostructure.StationModule("generator", "Station generator",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_POWER, 1, 100, 0, generationKw,
                Map.of(), "technician", 1, true);
        var battery = new com.spaceconquest.engine.macrostructure.StationModule("station-battery", "Station battery",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_POWER, 1, 20_000, 0, 0, 500,
                Map.of(), "technician", 0, true, 0, 0, 0, 0, 0, 0, 0, null,
                null, null, null, 0, null, 200, 400);
        var control = new com.spaceconquest.engine.macrostructure.StationModule("station-control", "Control",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_CONTROL, 1, 100, 0, 0,
                Map.of(), "technician", 0, true);
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station-power-test", "Powered defense station",
                "sol", "earth", "vulkan", "PUBLIC_STATE", 10, List.of(stationGun, lifeSupport, industry, generator, battery, control),
                Map.of(gun.ammunitionId(), 1000.0), generationKw, 60, 0, 0, 10_000, 10_000,
                "steel", 2, true);
        List<Fleet> attackers = java.util.stream.IntStream.range(0, attackerCount).mapToObj(index ->
                new Fleet("power-attacker-" + index, "Attacker " + index, "terran", "sol", "", 0, 0, 0,
                        false, "AGGRESSIVE", List.of(ship("power-a" + index, "terran", 1_000_000)),
                        FleetLocation.at(FleetLocation.Site.docked(station.id())))).toList();
        var grid = new com.spaceconquest.engine.industry.PowerGridState(station.id(), generationKw, 60,
                generationKw - 60, 500, batteryChargeKwh, false);
        var state = GameState.builder().turn(18).shipDesigns(List.of(design("terran")))
                .empires(List.of(empire("terran"), empire("vulkan"))).fleets(attackers)
                .orbitalStations(List.of(station)).powerGrids(List.of(grid))
                .diplomaticRelations(List.of(new DiplomaticRelation("terran", "vulkan", "TOTAL_WAR", 0.0))).build();
        var schedule = new CombatEncounterSchedule(new TacticalCombatProcessor(new Random(42)), List::of);
        schedule.setMinuteMode(true);
        return new StationPowerCombatScenario(state, schedule);
    }
    @Test
    void orbitalStationCanEngageMultipleEnemiesAtItsSiteDuringOneInterval() {
        var gun = com.spaceconquest.engine.ship.CombatModuleCatalog.module(
                com.spaceconquest.engine.ship.CombatModuleCatalog.GUN);
        var stationGun = new com.spaceconquest.engine.macrostructure.StationModule("station-gun", "Station gun",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_DEFENSIVE_PLATFORM, 1, gun.dryMassKg(),
                gun.powerDrawKw(), 0, Map.of(), "industrial_worker", 1, true).withCombatModule(gun);
        var sensor = com.spaceconquest.engine.ship.SensorModuleCatalog.module(
                com.spaceconquest.engine.ship.SensorModuleCatalog.BASIC);
        var stationSensor = new com.spaceconquest.engine.macrostructure.StationModule("station-sensor", "Station sensor",
                sensor.id(), 1, sensor.dryMassKg(), sensor.powerDrawKw(), 0, Map.of(), "industrial_worker", 1, true);
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Defense station", "sol", "earth",
                "vulkan", "PUBLIC_STATE", 10, List.of(stationGun, stationSensor), Map.of(gun.ammunitionId(), 1000.0),
                1000, 0, 0, 0, 10_000, 10_000, "steel", 2, true);
        var firstEnemy = fleet("attacker-a", "terran", List.of(ship("a1", "terran", 1000)))
                .withLocation(FleetLocation.at(FleetLocation.Site.docked("station")));
        var secondEnemy = fleet("attacker-b", "terran", List.of(ship("b1", "terran", 1000)))
                .withLocation(FleetLocation.at(FleetLocation.Site.docked("station")));
        var state = GameState.builder().turn(21).shipDesigns(List.of(design("terran")))
                .empires(List.of(empire("terran"), empire("vulkan"))).fleets(List.of(firstEnemy, secondEnemy))
                .orbitalStations(List.of(station))
                .diplomaticRelations(List.of(new DiplomaticRelation("terran", "vulkan", "TOTAL_WAR", 0.0))).build();
        var result = new TacticalFleetEncounterResolver(new TacticalCombatProcessor(new Random(42)), List::of, 1)
                .resolveEncounters(state);
        assertEquals(2, result.fleetEngagements().size());
        assertTrue(result.fleetEngagements().stream().allMatch(battle ->
                "station".equals(battle.attackerFleetId()) || "station".equals(battle.defenderFleetId())));
        assertTrue(result.fleetEngagements().stream().anyMatch(battle ->
                Set.of(battle.attackerFleetId(), battle.defenderFleetId()).contains("attacker-a")));
        assertTrue(result.fleetEngagements().stream().anyMatch(battle ->
                Set.of(battle.attackerFleetId(), battle.defenderFleetId()).contains("attacker-b")));
    }
    private TacticalFleetEncounterResolver resolver() {
        return new TacticalFleetEncounterResolver(new TacticalCombatProcessor(new Random(42)));
    }
    private Fleet fleet(String id, String owner, List<ShipInstance> ships) {
        return new Fleet(id, id, owner, "sol", "", 0.0, 0.0, 0.0, false, "AGGRESSIVE", ships);
    }
    private Fleet fleet(String id, String owner, List<ShipInstance> ships, String systemId) {
        return new Fleet(id, id, owner, systemId, "", 0.0, 0.0, 0.0, false, "AGGRESSIVE", ships);
    }
    private ShipInstance ship(String id, String owner, double hull) {
        return new ShipInstance(id, design(owner).id(), owner, hull, 500.0, 100.0, Map.of("cannon_round", 1000.0));
    }
}
