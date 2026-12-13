package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.logistics.TradeCargo;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.technology.ResearchProject;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalStationDebrisSalvageTest {
    @Test
    void ownerSalvageShipAccountsFreightRecoveredFromItsLostCarrier() {
        var design = new ShipDesign("salvager-design", "Salvager", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of("mod_debris_salvage"), "steel", 0,
                1_800, 2_000, 0, 0, 1_000, 0, 0, false, false);
        var ship = new ShipInstance("salvager", design.id(), "owner", 1_000, 0, 0, Map.of());
        var fleet = new Fleet("salvage-fleet", "Salvage fleet", "owner", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(ship))
                .withLocation(FleetLocation.at(FleetLocation.Site.orbit("earth")));
        var wreck = new SpaceDebrisField("wreck:freighter", "owner", "freighter-design", "sol",
                "ORBIT", "earth", 1_000, Map.of("steel", 1_000.0), List.of(), 0, 1_000);
        var battle = new FleetEngagementRecord(1, "sol", "ORBIT", "earth", "a", "owner",
                "b", "rival", "owner", List.of(), 0, null, List.of(), List.of(), List.of(), List.of(), List.of(wreck));
        var route = new TradeRoute("route", "Freight", "owner", "source", "destination", "steel", 10,
                0, 100, List.of("freighter"), 0, false, TradeRoute.LOST, 400,
                80, 0, 0, false, "lost", Map.of("steel", new TradeCargo(400, 80)));
        GameState state = GameState.builder().shipDesigns(List.of(design)).fleets(List.of(fleet))
                .tradeRoutes(List.of(route)).fleetEngagements(List.of(battle)).build();

        GameState result = SpaceDebrisSalvageProcessor.salvage(state, ship.id(), wreck.id());

        var recoveredRoute = result.tradeRoutes().getFirst();
        assertEquals(TradeRoute.RECOVERED, recoveredRoute.phase());
        assertEquals(0, recoveredRoute.onboardKg(), 1e-9);
        assertTrue(recoveredRoute.cargoManifest().isEmpty());
        assertEquals(0, recoveredRoute.totalVolumeMovedKg(), 1e-9);
        assertEquals(500, result.fleets().getFirst().ships().getFirst().storedCargoKg().get("steel"), 1e-9);
    }

    @Test
    void ownerStationSalvageAccountsForFreightRecoveredFromItsLostCarrier() {
        var assembly = ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY)
                .module(StationModule.TYPE_COMPONENT_ASSEMBLY).withPayroll(50, 50);
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true,
                0, 0, 2_000, 0, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(assembly, storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var wreck = new SpaceDebrisField("wreck:freighter", "owner", "design", "sol", "ORBIT", "earth",
                1_000, Map.of("steel", 1_000.0), List.of(), 0, 1_000);
        var battle = new FleetEngagementRecord(1, "sol", "ORBIT", "earth", "a", "owner",
                "b", "rival", "owner", List.of(), 0, null, List.of(), List.of(), List.of(), List.of(), List.of(wreck));
        var route = new TradeRoute("route", "Freight", "owner", "source", "destination", "steel", 10,
                0, 100, List.of("freighter"), 0, false, TradeRoute.LOST, 400,
                80, 0, 0, false, "lost", Map.of("steel", new TradeCargo(400, 80)));
        GameState state = GameState.builder().orbitalStations(List.of(station))
                .tradeRoutes(List.of(route)).fleetEngagements(List.of(battle)).build();

        GameState result = SpaceDebrisSalvageProcessor.salvageOrbitalStations(state);

        var recoveredRoute = result.tradeRoutes().getFirst();
        assertEquals(TradeRoute.RECOVERED, recoveredRoute.phase());
        assertEquals(0, recoveredRoute.onboardKg(), 1e-9);
        assertTrue(recoveredRoute.cargoManifest().isEmpty());
        assertEquals(0, recoveredRoute.totalVolumeMovedKg(), 1e-9);
        assertEquals(0, recoveredRoute.cumulativeOperatingResultCredits(), 1e-9);
        assertEquals(500, result.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-9);
    }

    @Test
    void anotherOwnersStationCannotSettleLostFreightClaim() {
        var assembly = ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY)
                .module(StationModule.TYPE_COMPONENT_ASSEMBLY).withPayroll(50, 50);
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true,
                0, 0, 2_000, 0, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "salvager",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(assembly, storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var wreck = new SpaceDebrisField("wreck:freighter", "owner", "design", "sol", "ORBIT", "earth",
                1_000, Map.of("steel", 1_000.0), List.of(), 0, 1_000);
        var battle = new FleetEngagementRecord(1, "sol", "ORBIT", "earth", "a", "salvager",
                "b", "owner", "salvager", List.of(), 0, null, List.of(), List.of(), List.of(), List.of(), List.of(wreck));
        var route = new TradeRoute("route", "Freight", "owner", "source", "destination", "steel", 10,
                0, 100, List.of("freighter"), 0, false, TradeRoute.LOST, 400,
                80, 0, 0, false, "lost", Map.of("steel", new TradeCargo(400, 80)));
        GameState state = GameState.builder().orbitalStations(List.of(station))
                .tradeRoutes(List.of(route)).fleetEngagements(List.of(battle)).build();

        GameState result = SpaceDebrisSalvageProcessor.salvageOrbitalStations(state);

        assertEquals(TradeRoute.LOST, result.tradeRoutes().getFirst().phase());
        assertEquals(400, result.tradeRoutes().getFirst().onboardKg(), 1e-9);
    }

    @Test
    void multiTickWreckRecoveryAppliesDestructionLossOnlyOnce() {
        var assembly = ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY)
                .module(StationModule.TYPE_COMPONENT_ASSEMBLY).withPayroll(50, 50);
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true,
                0, 0, 20_000, 0, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(assembly, storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var wreck = new SpaceDebrisField("wreck:freighter", "owner", "design", "sol", "ORBIT", "earth",
                20_000, Map.of("steel", 16_000.0), List.of(), 0.2, 20_000);
        var battle = new FleetEngagementRecord(1, "sol", "ORBIT", "earth", "a", "owner",
                "b", "rival", "owner", List.of(), 0, null, List.of(), List.of(), List.of(), List.of(), List.of(wreck));
        var route = new TradeRoute("route", "Freight", "owner", "source", "destination", "steel", 10,
                0, 100, List.of("freighter"), 0, false, TradeRoute.LOST, 1_000,
                200, 0, 0, false, "lost", Map.of("steel", new TradeCargo(1_000, 200)));
        GameState initial = GameState.builder().orbitalStations(List.of(station))
                .tradeRoutes(List.of(route)).fleetEngagements(List.of(battle)).build();

        GameState partial = SpaceDebrisSalvageProcessor.salvageOrbitalStations(initial);
        assertEquals(TradeRoute.RECOVERING, partial.tradeRoutes().getFirst().phase());
        assertEquals(600, partial.tradeRoutes().getFirst().onboardKg(), 1e-9);

        GameState complete = SpaceDebrisSalvageProcessor.salvageOrbitalStations(partial);
        assertEquals(TradeRoute.RECOVERED, complete.tradeRoutes().getFirst().phase());
        assertEquals(0, complete.tradeRoutes().getFirst().onboardKg(), 1e-9);
        assertEquals(8_000, complete.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-9);
    }

    @Test
    void stationFrameAndArmorReceiptsBecomeSalvageAndSurviveStationUpdates() {
        var station = new OrbitalStation("built", "Built station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 5, true)
                .withConstructionMaterialSources(Map.of("formed_ship_structure_l4", 6_400.0,
                        "steel", 1_000.0));
        var updated = station.withCargo(Map.of("water", 20.0))
                .withCombatState(80, 0, Map.of("water", 20.0), List.of());

        var debris = SpaceDebrisField.fromDestroyedStation(updated, "sol", "ORBIT", "earth");

        assertEquals(6_400.0, debris.recoverableMaterialsKg().get("formed_ship_structure_l4"), 1e-9);
        assertEquals(1_000.0, debris.recoverableMaterialsKg().get("steel"), 1e-9);
        assertEquals(20.0, debris.recoverableMaterialsKg().get("water"), 1e-9);
        assertEquals(7_420.0, debris.debrisMassKg(), 1e-9);
    }

    @Test
    void stationConstructionReceiptsSurviveCurrentFormatSaveReload() throws Exception {
        var station = new OrbitalStation("built", "Built station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 10, List.of(), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 5, true)
                .withConstructionMaterialSources(Map.of("formed_ship_structure_l4", 6_400.0,
                        "steel", 1_000.0));
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var saved = com.spaceconquest.engine.SaveGame.fromGameState(
                GameState.builder().orbitalStations(List.of(station)).build(), "now", 1, "now");

        GameState restored = mapper.readValue(mapper.writeValueAsString(saved),
                com.spaceconquest.engine.SaveGame.class).toGameState(1, "RUNNING");

        assertEquals(station.constructionMaterialSourcesKg(),
                restored.orbitalStations().getFirst().constructionMaterialSourcesKg());
    }

    @Test
    void staffedAssemblyYardRecoversMaterialsAndAssayedOreIntoStationStorage() {
        var assembly = ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY)
                .module(StationModule.TYPE_COMPONENT_ASSEMBLY).withPayroll(50, 50);
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true,
                0, 0, 2_000, 0, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "salvager",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(assembly, storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var assay = new OreAssay(Map.of("Cu", 32.0, "Fe", 8.0, "Si", 60.0));
        var wreck = new SpaceDebrisField("wreck", "foreign", "design", "sol", "ORBIT", "earth",
                2_000, Map.of("copper_concentrate", 1_000.0, "formed_ship_structure_l10", 1_000.0),
                List.of("foreign_module_application"), 0, 2_000, null,
                new OreInventory(List.of(new OreLot("copper_concentrate", "asteroid-7", 500, assay))));
        var battle = new FleetEngagementRecord(1, "sol", "ORBIT", "earth", "a", "salvager",
                "b", "foreign", "salvager", List.of(), 0, null, List.of(), List.of(), List.of(), List.of(),
                List.of(wreck));
        GameState state = GameState.builder().orbitalStations(List.of(station))
                .fleetEngagements(List.of(battle)).build();

        GameState result = SpaceDebrisSalvageProcessor.salvageOrbitalStations(state);

        var recovered = result.orbitalStations().getFirst();
        assertEquals(500, recovered.storedCargoKg().get("copper_concentrate"), 1e-9);
        assertEquals(500, recovered.storedCargoKg().get("formed_ship_structure_l10"), 1e-9);
        assertEquals(250, recovered.storedOreInventory().massKg("copper_concentrate"), 1e-9);
        assertTrue(recovered.storedOreInventory().assay("copper_concentrate", 250).sameComposition(assay));
        assertTrue(result.fleetEngagements().getFirst().debrisFields().isEmpty());
    }

    @Test
    void yardWithNoStaffDoesNotHarvestWreckage() {
        var assembly = ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY)
                .module(StationModule.TYPE_COMPONENT_ASSEMBLY);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 1, List.of(assembly), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var wreck = new SpaceDebrisField("wreck", "foreign", "design", "sol", "ORBIT", "earth",
                1_000, Map.of("steel", 1_000.0), List.of(), 0, 1_000);
        var battle = new FleetEngagementRecord(1, "sol", "ORBIT", "earth", "a", "owner",
                "b", "foreign", "owner", List.of(), 0, null, List.of(), List.of(), List.of(), List.of(),
                List.of(wreck));
        GameState state = GameState.builder().orbitalStations(List.of(station))
                .fleetEngagements(List.of(battle)).build();

        GameState result = SpaceDebrisSalvageProcessor.salvageOrbitalStations(state);

        assertEquals(1_000, result.fleetEngagements().getFirst().debrisFields().getFirst().debrisMassKg(), 1e-9);
        assertTrue(result.orbitalStations().getFirst().storedCargoKg().isEmpty());
    }

    @Test
    void limitedStationStorageLeavesTheUnworkedWreckForLaterSalvage() {
        var assembly = ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY)
                .module(StationModule.TYPE_COMPONENT_ASSEMBLY).withPayroll(50, 50);
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true,
                0, 0, 100, 0, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "salvager",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(assembly, storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var wreck = new SpaceDebrisField("wreck", "foreign", "design", "sol", "ORBIT", "earth",
                2_000, Map.of("steel", 2_000.0), List.of(), 0, 2_000);
        var battle = new FleetEngagementRecord(1, "sol", "ORBIT", "earth", "a", "salvager",
                "b", "foreign", "salvager", List.of(), 0, null, List.of(), List.of(), List.of(), List.of(),
                List.of(wreck));
        GameState state = GameState.builder().orbitalStations(List.of(station))
                .fleetEngagements(List.of(battle)).build();

        GameState result = SpaceDebrisSalvageProcessor.salvageOrbitalStations(state);

        assertEquals(100, result.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-9);
        assertEquals(0.9, result.fleetEngagements().getFirst().debrisFields().getFirst().debrisMassKg() / 2_000, 1e-9);
    }

    @Test
    void deepSpaceAssemblyYardCanRecoverDeepSpaceWrecks() {
        var assembly = ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY)
                .module(StationModule.TYPE_COMPONENT_ASSEMBLY).withPayroll(50, 50);
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true,
                0, 0, 2_000, 0, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Station", "sol", null, "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(assembly, storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var wreck = new SpaceDebrisField("wreck", "foreign", "design", "sol", "DEEP_SPACE", "system_space",
                1_000, Map.of("steel", 1_000.0), List.of(), 0, 1_000);
        var battle = new FleetEngagementRecord(1, "sol", "DEEP_SPACE", "system_space", "a", "owner",
                "b", "foreign", "owner", List.of(), 0, null, List.of(), List.of(), List.of(), List.of(),
                List.of(wreck));
        GameState state = GameState.builder().orbitalStations(List.of(station))
                .fleetEngagements(List.of(battle)).build();

        GameState result = SpaceDebrisSalvageProcessor.salvageOrbitalStations(state);

        assertEquals(500, result.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-9);
        assertTrue(result.fleetEngagements().getFirst().debrisFields().isEmpty());
    }

    @Test
    void oneStationProcessesWrecksFromMultipleBattlesAtItsSite() {
        var assembly = ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY)
                .module(StationModule.TYPE_COMPONENT_ASSEMBLY).withPayroll(50, 50);
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true,
                0, 0, 20_000, 0, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(assembly, storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var first = wreck("wreck:first", "earth");
        var second = wreck("wreck:second", "earth");
        var distant = wreck("wreck:distant", "mars");
        GameState state = GameState.builder().orbitalStations(List.of(station))
                .fleetEngagements(List.of(battle(first), battle(second), battle(distant))).build();

        GameState result = SpaceDebrisSalvageProcessor.salvageOrbitalStations(state);

        assertEquals(5_000, result.orbitalStations().getFirst().storedCargoKg().get("steel"), 1e-9);
        assertTrue(result.fleetEngagements().get(0).debrisFields().isEmpty());
        assertEquals(6_000, result.fleetEngagements().get(1).debrisFields().getFirst().debrisMassKg(), 1e-9);
        assertEquals("wreck:distant", result.fleetEngagements().get(2).debrisFields().getFirst().id());
    }

    @Test
    void foreignResearchHintsScaleWithDestructionAndExcludeOwnWrecks() {
        var assembly = ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY)
                .module(StationModule.TYPE_COMPONENT_ASSEMBLY).withPayroll(50, 50);
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true,
                0, 0, 10_000, 0, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(assembly, storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var foreignLightDamage = researchWreck("foreign-light", "rival", 0.2);
        var foreignHeavyDamage = researchWreck("foreign-heavy", "rival", 0.8);
        var project = new ResearchProject("project", "owner", "foreign_module_application",
                true, 10, 100, 0, 1);
        GameState foreignState = GameState.builder().orbitalStations(List.of(station))
                .researchProjects(List.of(project))
                .fleetEngagements(List.of(battle(foreignLightDamage), battle(foreignHeavyDamage))).build();

        GameState researched = SpaceDebrisSalvageProcessor.salvageOrbitalStations(foreignState);

        assertEquals(35, researched.researchProjects().getFirst().accumulatedPoints(), 1e-9);

        var ownWreck = researchWreck("own", "owner", 0.2);
        GameState ownState = GameState.builder().orbitalStations(List.of(station))
                .researchProjects(List.of(project)).fleetEngagements(List.of(battle(ownWreck))).build();
        GameState ownSalvage = SpaceDebrisSalvageProcessor.salvageOrbitalStations(ownState);
        assertEquals(10, ownSalvage.researchProjects().getFirst().accumulatedPoints(), 1e-9);
    }

    @Test
    void foreignResearchHintsAreBankedWhenNoMatchingProjectExists() {
        var assembly = ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY)
                .module(StationModule.TYPE_COMPONENT_ASSEMBLY).withPayroll(50, 50);
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true,
                0, 0, 10_000, 0, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(assembly, storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var empire = new Empire("owner", "Owner", "human", "Individualist", 50_000, 0.15,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        GameState state = GameState.builder().empires(List.of(empire)).orbitalStations(List.of(station))
                .fleetEngagements(List.of(battle(researchWreck("foreign", "rival", 0.2)))).build();

        GameState result = SpaceDebrisSalvageProcessor.salvageOrbitalStations(state);

        assertTrue(result.researchProjects().isEmpty());
        assertEquals(1, result.researchInsights().size());
        assertEquals("owner", result.researchInsights().getFirst().empireId());
        assertEquals("foreign_module_application", result.researchInsights().getFirst().applicationId());
        assertTrue(result.researchInsights().getFirst().progressPoints() > 0);
    }

    @Test
    void oneSalvagedHintAdvancesOnlyOneMatchingApplicationProject() {
        var assembly = ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY)
                .module(StationModule.TYPE_COMPONENT_ASSEMBLY).withPayroll(50, 50);
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true,
                0, 0, 10_000, 0, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(assembly, storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var empire = new Empire("owner", "Owner", "human", "Individualist", 50_000, 0.15,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var first = new ResearchProject("first", "owner", "foreign_module_application", true,
                0, 100, 0, 1);
        var second = new ResearchProject("second", "owner", "foreign_module_application", true,
                0, 100, 0, 1);
        GameState state = GameState.builder().empires(List.of(empire)).orbitalStations(List.of(station))
                .researchProjects(List.of(first, second))
                .fleetEngagements(List.of(battle(researchWreck("foreign", "rival", 0.2)))).build();

        GameState result = SpaceDebrisSalvageProcessor.salvageOrbitalStations(state);

        assertTrue(result.researchProjects().getFirst().accumulatedPoints() > 0);
        assertEquals(0, result.researchProjects().get(1).accumulatedPoints());
    }

    private SpaceDebrisField researchWreck(String id, String owner, double severity) {
        return new SpaceDebrisField(id, owner, "design", "sol", "ORBIT", "earth",
                5_000, Map.of("steel", 5_000.0), List.of("foreign_module_application"), severity, 5_000);
    }

    private SpaceDebrisField wreck(String id, String orbit) {
        return new SpaceDebrisField(id, "foreign", "design", "sol", "ORBIT", orbit,
                8_000, Map.of("steel", 8_000.0), List.of(), 0, 8_000);
    }

    private FleetEngagementRecord battle(SpaceDebrisField field) {
        return new FleetEngagementRecord(1, "sol", "ORBIT", field.siteEntityId(), "a", "owner",
                "b", "foreign", "owner", List.of(), 0, null, List.of(), List.of(), List.of(), List.of(),
                List.of(field));
    }
}
