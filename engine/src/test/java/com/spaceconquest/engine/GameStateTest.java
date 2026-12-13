package com.spaceconquest.engine;

import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.economy.PlanetaryBalanceSheet;
import com.spaceconquest.engine.economy.ImperialBalanceSheet;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdEmployment;
import com.spaceconquest.engine.economy.HouseholdWellbeing;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.ShipConstructionOrder;
import com.spaceconquest.engine.ship.ShipyardWorkCapacity;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.LocalSiteGeometry;
import com.spaceconquest.engine.ship.ShipConstructionProcessor;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.ship.ShipyardLedger;
import com.spaceconquest.engine.ship.ShipyardMaterialReceipt;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.logistics.LaunchServiceActivity;
import com.spaceconquest.engine.governance.WarDeclarationRecord;
import com.spaceconquest.engine.governance.DiplomaticProposal;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import com.spaceconquest.engine.combat.SpaceDebrisField;
import com.spaceconquest.engine.habitation.PassengerManifest;
import com.spaceconquest.engine.technology.ApplicationOptimization;
import com.spaceconquest.engine.technology.ResearchInsight;
import com.spaceconquest.engine.technology.ResearchVarianceResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class GameStateTest {

    @TempDir
    Path tempDir;

    @Test
    public void testGameStateDefaults() {
        GameState state = new GameState();
        assertEquals(0, state.turn());
        assertEquals("INITIALIZING", state.status());
        assertNotNull(state.solarSystems());
        assertNotNull(state.empires());
        assertNotNull(state.corporations());
        assertNotNull(state.commercialHubs());
        assertNotNull(state.shadowSyndicates());
        assertNotNull(state.diplomaticRelations());
        assertNotNull(state.systemGovernors());
    }

    @Test
    public void testSaveGameSerializationRoundTrip() throws IOException {
        SaveGameManager manager = new SaveGameManager(tempDir);

        Empire empire = new Empire(
                "terran",
                "Terran Confederation",
                "human",
                "Individualist",
                50000.0,
                0.15,
                List.of("sol"),
                List.of(new MinistryAssignment("ministry_industry_refining", "miner", 1.25)),
                Map.of("sol", "gov_1"),
                List.of("tech_1"),
                List.of("ship_1")
        );

        Corporation corp = new Corporation(
                "corp_1",
                "Mining Syndicate",
                "terran",
                "earth",
                "EXTRACTION",
                25000.0,
                List.of("fac_1"),
                List.of("ship_miner"),
                List.of("vein_1")
        );

        CommercialHub hub = new CommercialHub(
                "hub_1",
                "earth",
                0.05,
                100000.0,
                2500.0,
                10.0,
                Map.of("iron_ore", new MarketOrder("iron_ore", 100.0, 50.0, 10.0, 0.0))
        );

        ShadowSyndicate shadow = new ShadowSyndicate(
                "syndicate_1",
                "Red Sun Syndicate",
                "terran",
                "sol",
                5000.0,
                List.of("rogue_1")
        );

        DiplomaticRelation relation = new DiplomaticRelation(
                "terran",
                "silicon",
                "COMMERCIAL_ALLIANCE",
                0.50
        );

        SystemGovernor governor = new SystemGovernor(
                "gov_1",
                "Governor Marcus",
                "sol",
                "miner",
                1.15,
                0.20
        );

        SystemEconomy economy = new SystemEconomy(
                "sol",
                "terran",
                0.30, 0.20, 0.20, 0.15, 0.15,
                4500.0,
                8000.0,
                1.5, 1.0, 1.0, 0.75, 0.75,
                50, 30, 80, 40, 100, 150, 120, 500, 0.10
        ).withEmpireContributionRate(-0.25);

        CourierShip courier = new CourierShip("courier_1", "terran", 125.0, "sol", "capital", 2, false);
        PlanetaryBalanceSheet sheet = new PlanetaryBalanceSheet(
                "earth", "sol", "terran", 10_000.0, 1_000.0, 0.0, 0.0,
                1_000.0, 100.0, 25.0, 25.0, 50.0, 650.0,
                350.0, 750.0, 0.0, 450.0, 0.0
        ).withOutstandingDebt(400.0);
        ImperialBalanceSheet imperialSheet = new ImperialBalanceSheet("terran", 5,
                125.0, 200.0, 75.0, 0.0);
        WarDeclarationRecord declaration = new WarDeclarationRecord(4, "terran", "silicon",
                null, false, -0.40, 0.0, "Unprovoked aggression");
        DiplomaticProposal proposal = new DiplomaticProposal("prop_1", "terran", "silicon",
                "MUTUAL_TRADE_AGREEMENT", 35, DiplomaticProposal.STATUS_PENDING);
        FleetEngagementRecord battle = new FleetEngagementRecord(4, "sol", "ORBIT", "earth",
                "fleet_a", "terran", "fleet_b", "silicon", "terran", List.of("ship_b"), 3);
        OreAssay wreckAssay = new OreAssay(Map.of("Cu", 32.0, "Fe", 8.0, "Si", 60.0));
        LocalSiteGeometry.Point wreckOrigin = new LocalSiteGeometry.Point(123.5, -456.25, 789.0);
        SpaceDebrisField partialWreck = new SpaceDebrisField("wreck:ship_a", "silicon", "design_a",
                "sol", "ORBIT", "earth", 1_500, Map.of("steel", 500.0, "copper_concentrate", 1_000.0),
                List.of("foreign_smelting_application"), 0.25, 1_500, wreckOrigin,
                new OreInventory(List.of(new OreLot("copper_concentrate", "asteroid-7", 500, wreckAssay))));
        battle = battle.withDebrisFields(List.of(partialWreck));
        PassengerManifest troopDeployment = new PassengerManifest("troop_ship", "earth", "mars",
                "human", Map.of(25, 50L), true, false, Map.of(25, 5L));
        Planet inhabitedPlanet = new Planet("earth", "Earth", "", 1.0, 9.81, 0, 0, 1,
                "terrestrial", "breathable", true, 1, List.of(), List.of(),
                List.of(new Population("human", Map.of(20, 500L, 70, 20L),
                        Map.of(20, 3L, 70, 5L))));
        SolarSystem inhabitedSystem = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1,
                "yellow", List.of(inhabitedPlanet), List.of());
        LaunchServiceActivity launch = new LaunchServiceActivity("terminal_1", "corp_1",
                "earth", 120.0, 45.0, 9.0);

        GameState state = GameState.builder()
                .turn(5)
                .status("RUNNING")
                .solarSystems(List.of(inhabitedSystem))
                .empires(List.of(empire))
                .corporations(List.of(corp))
                .commercialHubs(List.of(hub))
                .shadowSyndicates(List.of(shadow))
                .diplomaticRelations(List.of(relation))
                .systemGovernors(List.of(governor))
                .systemEconomies(List.of(economy))
                .courierShips(List.of(courier))
                .planetaryBalanceSheets(List.of(sheet))
                .imperialBalanceSheets(List.of(imperialSheet))
                .householdAccounts(List.of(new HouseholdAccount("earth", "sol", "terran", "human",
                        "farmer", 1_000, 25.0, 10.0, 3.0, 1.0, 4.0, 2.0,
                        Map.of("food_matrix", 5.0), 0.5, 0.0, 2.0, 3.0,
                        HouseholdWellbeing.healthy(), HouseholdEmployment.none(),
                        com.spaceconquest.engine.economy.HouseholdDurables.empty(),
                        com.spaceconquest.engine.economy.HouseholdWater.empty(), null, 7.0)
                        .withFoodPantry(new com.spaceconquest.engine.economy.HouseholdFoodPantry(
                                Map.of("food_matrix", 42.0)))
                        .withArtisanInventory(new com.spaceconquest.engine.economy.HouseholdArtisanInventory(
                                Map.of("gold_ore", 12.5)))))
                .marketAccounts(List.of(new MarketAccount("hub_1", 90.0, 25.0)))
                .industryAccounts(List.of(new IndustryAccount("facility_1", Map.of("ore", 3.0),
                        Map.of("ore", 5.0), Map.of("ore", 2.0), 4.0, 6.0, 12.0, 1.0, 24.0, 2.0)
                        .withOperatingCash(-10.0).withPublicSubsidy(true).withSubsidy(7.0)
                        .withMaintenanceCost(5.0)))
                .corporateTaxAccounts(List.of(new com.spaceconquest.engine.economy.CorporateTaxAccount(
                        "corp_1", 20.0, 5.0, 100.0, 20.0, 15.0)))
                .launchUsageKg(Map.of("terminal_1", 2_500.0))
                .launchActivities(List.of(launch))
                .warDeclarations(List.of(declaration))
                .diplomaticProposals(List.of(proposal))
                .fleetEngagements(List.of(battle))
                .researchInsights(List.of(new ResearchInsight("terran", "foreign_smelting_application", 20)))
                .applicationOptimizations(List.of(new ApplicationOptimization(
                        "terran", "fission_engine", "PATH_A",
                        new ResearchVarianceResult(ResearchVarianceResult.OPTIMIZED_SUCCESS, 1.15, 1.20, 1))))
                .passengerManifests(List.of(troopDeployment))
                .build();

        assertEquals(state, state.toBuilder().build());

        File saveFile = tempDir.resolve("test_save.scsave").toFile();
        manager.save(saveFile, state, 1, "2026-08-22T00:00:00Z");

        SaveGame loaded = manager.load(saveFile);
        assertNotNull(loaded);
        assertEquals(SaveGame.CURRENT_VERSION, loaded.version());
        assertEquals("2026-08-22T00:00:00Z", loaded.gameTime());
        assertEquals(GameClock.START_TIME, loaded.resolvedCampaignStartTime());
        assertEquals(1, loaded.empires().size());
        assertEquals("terran", loaded.empires().getFirst().id());
        assertEquals(1, loaded.corporations().size());
        assertEquals(state.industryAccounts(), loaded.industryAccounts());
        assertEquals("corp_1", loaded.corporations().getFirst().id());
        assertEquals(1, loaded.commercialHubs().size());
        assertEquals("hub_1", loaded.commercialHubs().getFirst().id());
        assertEquals(1, loaded.shadowSyndicates().size());
        assertEquals("syndicate_1", loaded.shadowSyndicates().getFirst().id());
        assertEquals(1, loaded.diplomaticRelations().size());
        assertEquals("COMMERCIAL_ALLIANCE", loaded.diplomaticRelations().getFirst().tier());
        assertEquals(1, loaded.systemGovernors().size());
        assertEquals("gov_1", loaded.systemGovernors().getFirst().id());
        assertEquals(1, loaded.systemEconomies().size());
        assertEquals("sol", loaded.systemEconomies().getFirst().systemId());
        assertEquals(0.30, loaded.systemEconomies().getFirst().educationAllocation(), 0.001);
        assertEquals(4500.0, loaded.systemEconomies().getFirst().totalBudgetCredits(), 0.001);
        assertEquals(8000.0, loaded.systemEconomies().getFirst().accumulatedMilitiaInvestment(), 0.001);
        assertEquals(-0.25, loaded.systemEconomies().getFirst().empireContributionRate(), 0.001);
        assertEquals(List.of(courier), loaded.courierShips());
        assertEquals(750.0, loaded.planetaryBalanceSheets().getFirst().uncollectedLocalCredits(), 0.001);
        assertEquals(400.0, loaded.planetaryBalanceSheets().getFirst().outstandingDebtCredits(), 0.001);
        assertEquals(List.of(imperialSheet), loaded.imperialBalanceSheets());
        assertEquals(state.householdAccounts(), loaded.householdAccounts());
        assertEquals(state.marketAccounts(), loaded.marketAccounts());
        assertEquals(state.industryAccounts(), loaded.industryAccounts());
        assertEquals(state.corporateTaxAccounts(), loaded.corporateTaxAccounts());
        assertEquals(state.launchUsageKg(), loaded.launchUsageKg());
        assertEquals(state.launchActivities(), loaded.launchActivities());
        assertEquals(List.of(declaration), loaded.warDeclarations());
        assertEquals(List.of(proposal), loaded.diplomaticProposals());
        assertEquals(state.applicationOptimizations(), loaded.applicationOptimizations());
        assertEquals(state.applicationOptimizations(), loaded.toGameState(state.turn(), state.status()).applicationOptimizations());
        assertEquals(List.of(battle), loaded.fleetEngagements());
        assertEquals(state.researchInsights(), loaded.researchInsights());
        assertEquals(state.researchInsights(), loaded.toGameState(state.turn(), state.status()).researchInsights());
        assertEquals(List.of(troopDeployment), loaded.passengerManifests());
        assertEquals(inhabitedSystem.planets().getFirst().populations(),
                loaded.solarSystems().getFirst().planets().getFirst().populations());
        assertEquals(state, loaded.toGameState(5, "RUNNING"));
        GameState restored = new SpaceConquestEngine(loaded).getGameState();
        assertEquals(List.of(declaration), restored.warDeclarations());
        assertEquals(List.of(battle), restored.fleetEngagements());
        assertEquals(state.researchInsights(), restored.researchInsights());
        SpaceDebrisField loadedWreck = restored.fleetEngagements().getFirst().debrisFields().getFirst();
        assertEquals(wreckOrigin, loadedWreck.origin());
        assertEquals(1_000.0, loadedWreck.recoverableMaterialsKg().get("copper_concentrate"), 1e-9);
        assertEquals(500.0, loadedWreck.recoverableOreInventory().massKg("copper_concentrate"), 1e-9);
        assertTrue(loadedWreck.recoverableOreInventory().assay("copper_concentrate", 500)
                .sameComposition(wreckAssay));
        assertEquals(List.of(courier), restored.courierShips());
        assertEquals(750.0, restored.planetaryBalanceSheets().getFirst().uncollectedLocalCredits(), 0.001);
        assertEquals(400.0, restored.planetaryBalanceSheets().getFirst().outstandingDebtCredits(), 0.001);
        assertEquals(List.of(imperialSheet), restored.imperialBalanceSheets());
        assertEquals(state.householdAccounts(), restored.householdAccounts());
        assertEquals(state.marketAccounts(), restored.marketAccounts());
        assertEquals(state.industryAccounts(), restored.industryAccounts());
        assertEquals(state.corporateTaxAccounts(), restored.corporateTaxAccounts());
        assertEquals(state.launchUsageKg(), restored.launchUsageKg());
        assertEquals(state.launchActivities(), restored.launchActivities());
    }

    @Test
    void perResidentSystemBudgetRateSurvivesSaveRoundTrip() throws IOException {
        SystemEconomy economy = SystemEconomy.createDefault("sol", "terran", 1_000_000L);
        GameState state = GameState.builder().turn(4).status("RUNNING")
                .systemEconomies(List.of(economy)).build();
        SaveGameManager manager = new SaveGameManager(tempDir);
        File saveFile = manager.save("system-budget-rate", state, 1,
                "2027-01-05T00:00:00", "2027-01-01T00:00:00").toFile();

        GameState restored = manager.load(saveFile).toGameState(state.turn(), state.status());

        assertEquals(economy, restored.systemEconomies().getFirst());
        assertEquals(0.002, restored.systemEconomies().getFirst().budgetCreditsPerResident(), 0.000001);
    }

    @Test
    public void testCurrentSaveWithEmptyOptionalCollectionsUsesCurrentCalendar() throws IOException {
        Path path = tempDir.resolve("legacy.scsave");
        Files.writeString(path, """
                {"version":2,"savedAt":"2026-01-01T00:00:00Z","gameSpeed":1,
                 "gameTime":"2026-01-01T00:00:00Z","solarSystems":[]}
                """);

        SaveGame loaded = new SaveGameManager(tempDir).load(path.toFile());
        assertEquals(GameClock.START_TIME, loaded.resolvedCampaignStartTime());
        assertTrue(loaded.courierShips().isEmpty());
        assertTrue(loaded.planetaryBalanceSheets().isEmpty());
        assertTrue(loaded.imperialBalanceSheets().isEmpty());
        assertTrue(loaded.householdAccounts().isEmpty());
        assertTrue(loaded.marketAccounts().isEmpty());
        assertTrue(loaded.industryAccounts().isEmpty());
        assertTrue(loaded.corporateTaxAccounts().isEmpty());
        assertTrue(loaded.launchUsageKg().isEmpty());
        assertTrue(loaded.launchActivities().isEmpty());
        assertTrue(loaded.diplomaticProposals().isEmpty());
    }

    @Test
    public void constructionProgressAndMaterialReceiptsSurviveSave() throws IOException {
        ShipConstructionOrder ship = new ShipConstructionOrder("ship_order", "terran", "design",
                "sol", "station", 100.0, 500.0, Map.of("steel", 1_000.0),
                Map.of("steel", 200.0)).withProgress(100.0, Map.of("steel", 200.0),
                Map.of("steel", 200.0), null, null);
        var materialReceipt = new ShipyardMaterialReceipt(
                Map.of("formed_aluminum_lithium_2195_structure_l10", 100.0), Map.of(), Map.of(), Map.of(),
                Map.of("formed_aluminum_lithium_2195_structure_l10", 100.0));
        StationModule module = new StationModule("module", "Shipyard grid",
                StationModule.TYPE_SHIPYARD_GRID, 4, 1_000.0, 10.0, 0.0,
                Map.of(), "industrial_worker", 20, true).withInstalledMaterialSources(
                Map.of("formed_ship_structure_l10", 50.0)).withPayroll(17, 425.0);
        ConstructionDeploymentProject stationWork = new ConstructionDeploymentProject(
                "module_order", "", "sol", "earth",
                ConstructionDeploymentProject.TYPE_STATION_MODULE, 1.0, 2.0,
                "terran", Map.of("steel", 800.0), Map.of("steel", 400.0),
                "Shipyard grid", "PUBLIC_STATE", "station", module, 0, "steel", 5.0, 0.0, false);
        OrbitalStation station = new OrbitalStation("station", "Yard", "sol", "earth",
                "terran", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 30, List.of(module),
                Map.of(), 100, 100, 0, 0, 100, 100, "steel", 1, true);
        var factoryInstallation = new com.spaceconquest.engine.industry.FactoryInstallation(1, 1,
                List.of(), List.of(), Map.of("formed_ship_structure", 200.0), Map.of(), Map.of())
                .withInstalledMaterialSources(Map.of("formed_ship_structure_l10", 200.0))
                .withConstructionMaterialReceipts(List.of(new com.spaceconquest.engine.industry.FactoryConstructionMaterialReceipt(
                        "formed_ship_structure_l10", 200.0, Map.of("steel_scrap", 0.8), 0.2)));
        var factoryEquipment = new com.spaceconquest.engine.industry.ProductionEquipment("factory-line",
                "PROCESSING", 100, 10, "industrial_worker", 0, 1, 1, factoryInstallation);
        var facility = new com.spaceconquest.engine.industry.IndustrialFacility("factory", "earth",
                "uranium_groundwater_extraction", "terran", IndustrialFacility.PUBLIC_STATE,
                1, 10, "industrial_worker", false, 0, factoryEquipment);
        Empire owner = new Empire("terran", "Terran", "human", "Individualist", 50_000,
                0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        CommercialHub orbitalHub = new CommercialHub("yard_market", "station", 0,
                10_000, 1_000, 10, Map.of("steel",
                new MarketOrder("steel", 1_000, 0, 1, 0)));
        ShipDesign design = new ShipDesign("design", "Yard craft", "terran",
                ShipRole.CARGO_TRANSPORT, "steel", List.of(), "steel", 0,
                10_000, 1_000, 0, 1, 0, 0, true, false);
        GameState state = GameState.builder().shipConstructionOrders(List.of(ship))
                .shipyardLedger(ShipyardLedger.empty().materialReceipt("commissioned_ship", materialReceipt))
                .constructionProjects(List.of(stationWork)).orbitalStations(List.of(station))
                .industrialFacilities(List.of(facility))
                .commercialHubs(List.of(orbitalHub)).shipDesigns(List.of(design))
                .empires(List.of(owner)).build();
        File file = tempDir.resolve("construction.scsave").toFile();
        SaveGameManager manager = new SaveGameManager(tempDir);
        manager.save(file, state, 1, "2027-01-01T00:00:00Z");
        GameState restored = manager.load(file).toGameState(0, "INITIALIZING");
        assertEquals(state.shipConstructionOrders(), restored.shipConstructionOrders());
        assertEquals(materialReceipt, restored.shipyardLedger().materialReceipts().get("commissioned_ship"));
        assertEquals(state.constructionProjects(), restored.constructionProjects());
        assertEquals(state.orbitalStations(), restored.orbitalStations());
        StationModule restoredGrid = restored.orbitalStations().getFirst().modules().getFirst();
        assertEquals(17, restoredGrid.paidWorkers());
        assertEquals(425.0, restoredGrid.dailyWageCostsCredits(), 0.001);
        assertEquals(Map.of("formed_ship_structure_l10", 50.0), restoredGrid.installedMaterialSourcesKg());
        assertEquals(Map.of("formed_ship_structure_l10", 200.0), restored.industrialFacilities().getFirst()
                .productionEquipment().installation().installedMaterialSourcesKg());
        assertEquals(factoryInstallation.constructionMaterialReceipts(), restored.industrialFacilities().getFirst()
                .productionEquipment().installation().constructionMaterialReceipts());
        assertEquals(85.0, ShipyardWorkCapacity.forYard(
                restored, "terran", "sol", "station").workPerDay(), 0.001);
        assertEquals(100.0, restored.shipConstructionOrders().getFirst().accumulatedWorkHours(), 0.001);
        assertEquals(Map.of("steel", 200.0),
                restored.shipConstructionOrders().getFirst().consumedMaterialsKg());
        assertEquals(Map.of("steel", 200.0), restored.shipConstructionOrders().getFirst().consumedSourcesKg());
        GameState resumed = new ShipConstructionProcessor().process(restored);
        ShipConstructionOrder resumedOrder = resumed.shipConstructionOrders().getFirst();
        assertEquals(185.0, resumedOrder.accumulatedWorkHours(), 0.001);
        assertEquals(Map.of("steel", 370.0), resumedOrder.consumedMaterialsKg());
        assertEquals(Map.of("steel", 370.0), resumedOrder.consumedSourcesKg());
        assertEquals(830.0, resumed.commercialHubs().getFirst().activeOrders()
                .get("steel").supplyKg(), 0.001);
    }

    @Test
    public void currentOrbitalStationSaveDefaultsUnsettledPayrollFields() throws IOException {
        Path path = tempDir.resolve("legacy_orbital_payroll.scsave");
        Files.writeString(path, """
                {"version":2,"savedAt":"2026-01-01T00:00:00Z","gameSpeed":1,
                 "gameTime":"2026-01-01T00:00:00Z","solarSystems":[],
                 "orbitalStations":[{"id":"station","name":"Yard","systemId":"sol",
                   "planetOrbitId":"earth","ownerEntityId":"terran",
                   "ownershipType":"PUBLIC_STATE","totalSlots":30,
                   "modules":[{"id":"grid","name":"Grid","type":"SHIPYARD_GRID",
                     "slotSize":10,"dryMassKg":1000,"powerDrawKw":10,"powerOutputKw":0,
                     "materialInputs":{},"workforceProfessionId":"industrial_worker",
                     "requiredWorkers":20,"isOnline":true}],"storedCargoKg":{},
                   "currentPowerGenerationKw":100,"currentPowerDemandKw":100,
                   "currentShieldHealth":0,"maxShieldHealth":0,"currentHullHealth":100,
                   "maxHullHealth":100,"armorMaterialId":"steel","armorThicknessCm":1,
                   "isOperational":true}]}
                """);

        SaveGame loaded = new SaveGameManager(tempDir).load(path.toFile());
        StationModule module = loaded.orbitalStations().getFirst().modules().getFirst();
        assertEquals(0, module.paidWorkers());
        assertEquals(0.0, module.dailyWageCostsCredits(), 0.001);
    }

    @Test
    public void scenarioDateSurvivesSaveAndEngineRestore() throws IOException {
        LocalDateTime start = GameStartScenario.ADVANCED_ROCKETRY.startTime();
        LocalDateTime savedTime = start.plusDays(4).plusHours(6);
        File file = tempDir.resolve("era.scsave").toFile();
        SaveGameManager manager = new SaveGameManager(tempDir);
        manager.save(file, GameState.builder().build(), 1, savedTime.toString(), start.toString());

        SaveGame loaded = manager.load(file);
        SpaceConquestEngine restored = new SpaceConquestEngine(loaded);
        assertEquals(start, loaded.resolvedCampaignStartTime());
        assertEquals(start, restored.getGameClock().getCampaignStartTime());
        assertEquals(savedTime, restored.getGameClock().getGameTime());
        assertEquals(4, restored.getGameClock().getCurrentTurn());
    }

    @Test
    public void fleetTravelAndLoadedRouteSurviveSave() throws IOException {
        FleetLocation location = FleetLocation.at(FleetLocation.Site.orbit("earth"))
                .depart(FleetLocation.Site.orbit("luna"), 2.0).advanceDay();
        Fleet fleet = new Fleet("fleet", "Freighter", "emp", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(), location);
        TradeRoute route = new TradeRoute("route", "Moon delivery", "emp", "earth_hub",
                "luna_hub", "steel", 10, 0, 100, List.of("ship"), 0,
                true, TradeRoute.DELIVERING, 10, 42, -2, 5);
        GameState state = GameState.builder().fleets(List.of(fleet))
                .tradeRoutes(List.of(route)).build();
        File file = tempDir.resolve("travel.scsave").toFile();
        SaveGameManager manager = new SaveGameManager(tempDir);
        manager.save(file, state, 1, "2027-01-01T00:00:00Z");
        GameState restored = manager.load(file).toGameState(0, "INITIALIZING");
        assertEquals(location, restored.fleets().getFirst().location());
        assertEquals(route, restored.tradeRoutes().getFirst());
    }
}
