package com.spaceconquest.engine;
import com.spaceconquest.engine.audio.AudioSynthesizer;
import com.spaceconquest.engine.combat.ColonizationProcessor;
import com.spaceconquest.engine.combat.OrbitalBombardmentProcessor;
import com.spaceconquest.engine.combat.TacticalCombatProcessor;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import com.spaceconquest.engine.combat.CombatEncounterSchedule;
import com.spaceconquest.engine.community.GalacticCommunity;
import com.spaceconquest.engine.community.GalacticCommunityProcessor;
import com.spaceconquest.engine.economy.PlanetaryBalanceSheet;
import com.spaceconquest.engine.economy.ImperialBalanceSheet;
import com.spaceconquest.engine.economy.ImperialFinanceCoordinator;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdEconomyProcessor;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.CorporateTaxAccount;
import com.spaceconquest.engine.economy.PlanetaryMunicipalProcessor;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.economy.SystemEconomyProcessor;
import com.spaceconquest.engine.espionage.EspionageOperation;
import com.spaceconquest.engine.espionage.EspionageProcessor;
import com.spaceconquest.engine.espionage.PirateBase;
import com.spaceconquest.engine.espionage.SleeperAgent;
import com.spaceconquest.engine.galaxy.FogOfWarState;
import com.spaceconquest.engine.galaxy.SensorProcessor;
import com.spaceconquest.engine.governance.DiplomacyProcessor;
import com.spaceconquest.engine.governance.GovernanceProcessor;
import com.spaceconquest.engine.governance.GroundCombatProcessor;
import com.spaceconquest.engine.governance.IdeologicalAccessionManager;
import com.spaceconquest.engine.governance.TerritoryProcessor;
import com.spaceconquest.engine.governance.WarDeclarationRecord;
import com.spaceconquest.engine.governance.DiplomaticProposal;
import com.spaceconquest.engine.industry.FacilityExpansionProject;
import com.spaceconquest.engine.industry.GeologicalDeposit;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustryMarketProcessor;
import com.spaceconquest.engine.industry.IndustryProcessor;
import com.spaceconquest.engine.industry.PowerGridState;
import com.spaceconquest.engine.habitation.PassengerManifest;
import com.spaceconquest.engine.habitation.PassengerTransitProcessor;
import com.spaceconquest.engine.industry.PowerGenerationProcessor;
import com.spaceconquest.engine.industry.PowerBillingProcessor;
import com.spaceconquest.engine.industry.PowerProcessor;
import com.spaceconquest.engine.industry.ProspectingProcessor;
import com.spaceconquest.engine.industry.refinement.RefinementProcessor;
import com.spaceconquest.engine.logistics.LogisticsProcessor;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.logistics.LaunchServiceActivity;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.macrostructure.MacroStructureProcessor;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.SpaceElevator;
import com.spaceconquest.engine.market.CorporateInvestmentProcessor;
import com.spaceconquest.engine.market.CrimeProcessor;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.market.MarketDemandProcessor;
import com.spaceconquest.engine.megastructure.Megastructure;
import com.spaceconquest.engine.megastructure.MegastructureProcessor;
import com.spaceconquest.engine.scenario.CampaignSetup;
import com.spaceconquest.engine.scenario.VictoryConditionChecker;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.technology.ResearchProcessor;
import com.spaceconquest.engine.technology.ResearchProject;
import com.spaceconquest.engine.technology.ApplicationOptimization;
import com.spaceconquest.engine.technology.ResearchTickProcessor;
import com.spaceconquest.engine.technology.TechnologyExchangeRoute;
import com.spaceconquest.engine.terraforming.AtmosphericComposition;
import com.spaceconquest.engine.terraforming.GeoengineeringProject;
import com.spaceconquest.engine.terraforming.TerraformingProcessor;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public class SpaceConquestEngine implements GameEngine {
    private static final Logger logger = LogManager.getLogger(SpaceConquestEngine.class);
    private final AtomicBoolean running = new AtomicBoolean(false);
    private long turn = 0;
    private com.spaceconquest.engine.market.MarketPurchaseQueue marketPurchasesForTurn;
    private List<SolarSystem> solarSystems = new ArrayList<>();
    private List<Race> races = new ArrayList<>();
    private List<Material> materials = new ArrayList<>();
    private List<Empire> empires = new ArrayList<>();
    private List<Corporation> corporations = new ArrayList<>();
    private List<CommercialHub> commercialHubs = new ArrayList<>();
    private List<ShadowSyndicate> shadowSyndicates = new ArrayList<>();
    private List<DiplomaticRelation> diplomaticRelations = new ArrayList<>();
    private List<SystemGovernor> systemGovernors = new ArrayList<>();
    private List<MinistryPortfolio> ministryPortfolios = new ArrayList<>();
    private List<ResearchProject> researchProjects = new ArrayList<>();
    private List<TechnologyExchangeRoute> technologyExchangeRoutes = new ArrayList<>();
    private List<ShipDesign> shipDesigns = new ArrayList<>();
    private List<ShipConstructionOrder> shipConstructionOrders = new ArrayList<>();
    private com.spaceconquest.engine.ship.ShipyardLedger shipyardLedger = com.spaceconquest.engine.ship.ShipyardLedger.empty();
    private List<Fleet> fleets = new ArrayList<>();
    private List<IndependentShip> independentShips = new ArrayList<>();
    private List<com.spaceconquest.engine.ship.ShipSalvageOrder> shipSalvageOrders = new ArrayList<>();
    private List<com.spaceconquest.engine.technology.ResearchInsight> researchInsights = new ArrayList<>();
    private List<com.spaceconquest.engine.governance.EmpirePolicySetting> empirePolicySettings = new ArrayList<>();
    private List<GeologicalDeposit> geologicalDeposits = new ArrayList<>();
    private List<GeologicalDeposit> geologicalDepositSnapshotSource;
    private List<GeologicalDeposit> geologicalDepositSnapshot = List.of();
    private List<AsteroidMiningBase> asteroidMiningBases = new ArrayList<>();
    private com.spaceconquest.engine.ship.ShipMiningState shipMiningState = com.spaceconquest.engine.ship.ShipMiningState.empty();
    private List<PowerGridState> powerGrids = new ArrayList<>();
    private List<PassengerManifest> passengerManifests = new ArrayList<>();
    private List<IndustrialFacility> industrialFacilities = new ArrayList<>();
    private Map<String, String> facilityMarketHubIds = new HashMap<>();
    private List<FacilityExpansionProject> expansionProjects = new ArrayList<>();
    private List<OrbitalStation> orbitalStations = new ArrayList<>();
    private List<SpaceElevator> spaceElevators = new ArrayList<>();
    private List<ConstructionDeploymentProject> constructionProjects = new ArrayList<>();
    private List<SleeperAgent> sleeperAgents = new ArrayList<>();
    private List<EspionageOperation> espionageOperations = new ArrayList<>();
    private List<PirateBase> pirateBases = new ArrayList<>();
    private List<GeoengineeringProject> terraformingProjects = new ArrayList<>();
    private List<Megastructure> megastructures = new ArrayList<>();
    private GalacticCommunity galacticCommunity;
    private List<TradeRoute> tradeRoutes = new ArrayList<>();
    private List<FogOfWarState> fogOfWarStates = new ArrayList<>();
    private List<CourierShip> courierShips = new ArrayList<>();
    private List<SystemEconomy> systemEconomies = new ArrayList<>();
    private List<PlanetaryBalanceSheet> planetaryBalanceSheets = new ArrayList<>();
    private List<ImperialBalanceSheet> imperialBalanceSheets = new ArrayList<>();
    private List<HouseholdAccount> householdAccounts = new ArrayList<>();
    private List<MarketAccount> marketAccounts = new ArrayList<>();
    private Map<String, Double> launchUsageKg = new HashMap<>();
    private List<LaunchServiceActivity> launchActivities = new ArrayList<>();
    private List<WarDeclarationRecord> warDeclarations = new ArrayList<>();
    private List<DiplomaticProposal> diplomaticProposals = new ArrayList<>();
    private List<FleetEngagementRecord> fleetEngagements = new ArrayList<>();
    private List<ApplicationOptimization> applicationOptimizations = new ArrayList<>(); private com.spaceconquest.engine.technology.DevelopmentKnowledge developmentKnowledge = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty();
    private com.spaceconquest.engine.combat.AuxiliaryForces auxiliaryForces = com.spaceconquest.engine.combat.AuxiliaryForces.empty();
    private List<com.spaceconquest.engine.ship.FleetServiceEvent> fleetServiceEvents = List.of();
    private List<com.spaceconquest.engine.technology.ResearchEvent> researchHistory = List.of();
    private List<IndustryAccount> industryAccounts = new ArrayList<>();
    private List<CorporateTaxAccount> corporateTaxAccounts = new ArrayList<>(); private List<com.spaceconquest.engine.logistics.SupplyDevelopmentPlan> supplyDevelopmentPlans = List.of(); private List<com.spaceconquest.engine.industry.SurveyTeam> surveyTeams = List.of(); private com.spaceconquest.engine.economy.BusinessLedger businessLedger = com.spaceconquest.engine.economy.BusinessLedger.empty();
    private final ImperialFinanceCoordinator imperialFinance = new ImperialFinanceCoordinator();

    private final PopulationProcessor populationProcessor = new PopulationProcessor();
    private final MarketProcessor marketProcessor = new MarketProcessor();
    private final MarketDemandProcessor marketDemandProcessor = new MarketDemandProcessor();
    private final CorporateInvestmentProcessor corporateInvestmentProcessor = new CorporateInvestmentProcessor();
    private final LogisticsProcessor logisticsProcessor = new LogisticsProcessor();
    private final SensorProcessor sensorProcessor = new SensorProcessor();
    private final CrimeProcessor crimeProcessor = new CrimeProcessor();
    private final SystemEconomyProcessor systemEconomyProcessor = new SystemEconomyProcessor();
    private final PlanetaryMunicipalProcessor planetaryMunicipalProcessor = new PlanetaryMunicipalProcessor();
    private final HouseholdEconomyProcessor householdEconomyProcessor = new HouseholdEconomyProcessor();
    private final GovernanceProcessor governanceProcessor = new GovernanceProcessor();
    private final IdeologicalAccessionManager accessionManager = new IdeologicalAccessionManager(governanceProcessor);
    private final DiplomacyProcessor diplomacyProcessor = new DiplomacyProcessor();
    private final TerritoryProcessor territoryProcessor = new TerritoryProcessor(diplomacyProcessor);
    private final GroundCombatProcessor groundCombatProcessor = new GroundCombatProcessor();
    private final ResearchProcessor researchProcessor = new ResearchProcessor();
    private final FleetProcessor fleetProcessor = new FleetProcessor();
    private final ProspectingProcessor prospectingProcessor = new ProspectingProcessor();
    private final PowerProcessor powerProcessor = new PowerProcessor();
    private final PowerGenerationProcessor powerGenerationProcessor = new PowerGenerationProcessor();
    private final IndustryProcessor industryProcessor = new IndustryProcessor();
    private final IndustryMarketProcessor industryMarketProcessor = new IndustryMarketProcessor();
    private final com.spaceconquest.engine.macrostructure.OrbitalResourceRecoveryProcessor orbitalResourceRecoveryProcessor =
            new com.spaceconquest.engine.macrostructure.OrbitalResourceRecoveryProcessor();
    private final java.util.Random combatRandom = new java.util.Random();
    private final TacticalCombatProcessor tacticalCombatProcessor = new TacticalCombatProcessor(combatRandom);
    private final CombatEncounterSchedule combatSchedule = new CombatEncounterSchedule(tacticalCombatProcessor, () -> races);
    private final OrbitalBombardmentProcessor orbitalBombardmentProcessor = new OrbitalBombardmentProcessor();
    private final ColonizationProcessor colonizationProcessor = new ColonizationProcessor();
    private final MacroStructureProcessor macroStructureProcessor = new MacroStructureProcessor();
    private final EspionageProcessor espionageProcessor = new EspionageProcessor();
    private final RefinementProcessor refinementProcessor = new RefinementProcessor();
    private final TerraformingProcessor terraformingProcessor = new TerraformingProcessor();
    private final MegastructureProcessor megastructureProcessor = new MegastructureProcessor();
    private final GalacticCommunityProcessor galacticCommunityProcessor = new GalacticCommunityProcessor();
    private final VictoryConditionChecker victoryConditionChecker = new VictoryConditionChecker();
    private final AudioSynthesizer audioSynthesizer = new AudioSynthesizer();
    private final GameClock gameClock = new GameClock();
    private CampaignSetup campaignSetup = CampaignSetup.createDefault();

    public SpaceConquestEngine() {
        try {
            races = DataModelLoader.loadRaces();
            materials = DataModelLoader.loadMaterials();
            ministryPortfolios = DataModelLoader.loadMinistries();
        } catch (java.io.IOException e) {
            logger.error("Failed to load catalogs", e);
        }
    }
    public SpaceConquestEngine(long combatSeed) { this(); combatRandom.setSeed(combatSeed); }
    /** Preserves the former Sol and Earth fixture as an explicit scenario. */
    public static SpaceConquestEngine fromSolScenario() {
        SpaceConquestEngine engine = new SpaceConquestEngine();
        engine.loadSolScenario();
        return engine;
    }

    private void loadSolScenario() {
        try {
            solarSystems = DataModelLoader.loadSolarSystems();
            empires = DataModelLoader.loadEmpires();
            corporations = DataModelLoader.loadCorporations();
            pirateBases = DataModelLoader.loadPirateBases();
            for (SolarSystem sys : solarSystems) {
                for (Planet p : sys.planets()) {
                    if (!p.populations().isEmpty()) {
                        commercialHubs.add(new CommercialHub(
                                "hub_" + p.id(),
                                p.id(),
                                0.05,
                                500000.0,
                                50000.0,
                                15.0,
                                Map.of()
                        ));
                    }
                }
            }
            systemEconomies = initializeDefaultSystemEconomies(solarSystems, empires, orbitalStations);
            planetaryBalanceSheets = planetaryMunicipalProcessor.createOpeningBalanceSheets(getGameState());
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Failed to load the Sol scenario", e);
        }
    }

    public SpaceConquestEngine(GameStartScenario scenario) {
        try {
            gameClock.startNewCampaign((scenario == null ? GameStartScenario.PRE_SPACE_FLIGHT : scenario).startTime());
            races = DataModelLoader.loadRaces();
            materials = DataModelLoader.loadMaterials();
            ministryPortfolios = DataModelLoader.loadMinistries();
            GalaxyGenerator generator = new GalaxyGenerator();
            GameState generated = generator.generateGameState(10, scenario);
            applyGameStateInternal(generated);
        } catch (java.io.IOException e) {
            logger.error("Failed to load scenario data", e);
        }
    }

    public SpaceConquestEngine(SaveGame saveGame) {
        try {
            gameClock.startNewCampaign(saveGame.resolvedCampaignStartTime());
            try {
                gameClock.restore(java.time.LocalDateTime.parse(saveGame.gameTime()), gameClock.getSpeed());
            } catch (java.time.format.DateTimeParseException | NullPointerException | IllegalArgumentException ignored) {
                // Legacy saves may have no usable clock value; their state still loads at turn zero.
            }
            races = DataModelLoader.loadRaces();
            materials = DataModelLoader.loadMaterials();
            ministryPortfolios = DataModelLoader.loadMinistries();
            applyGameStateInternal(saveGame.toGameState(gameClock.getCurrentTurn(), "STOPPED"));
        } catch (java.io.IOException e) {
            logger.error("Failed to load save data", e);
        }
    }

    @Override
    public void start() {
        running.set(true);
        logger.info("GameEngine started");
    }

    @Override
    public void stop() {
        running.set(false);
        logger.info("GameEngine stopped");
    }

    @Override
    public void update() {
        stepTurn();
    }

    public void stepTurn() {
        gameClock.stepTurn();
        runDailyTurn();
    }

    /** Processes one day already counted by the authoritative clock. */
    public void processScheduledTurn() {
        if (turn >= gameClock.getCurrentTurn()) {
            throw new IllegalStateException("No scheduled day is waiting to be processed");
        }
        runDailyTurn();
    }

    private void runDailyTurn() {
        turn++;
        long tickStart = EngineTickPerformanceDiagnostics.start();
        long phaseStart = EngineTickPerformanceDiagnostics.start();
        commercialHubs = commercialHubs.stream().map(hub -> hub.observeDay(turn)).toList();
        EngineTickPerformanceDiagnostics.finish(turn, "opening_hub_observation", commercialHubs.size(), phaseStart);
        diplomaticProposals = diplomacyProcessor.expirePendingProposals(diplomaticProposals, turn);
        imperialFinance.beginTurn();
        logger.info("Advancing to turn {}", turn);
        // Demographic age brackets are measured in years, unlike daily work turns.
        if (gameClock.beginsNewYearAtTurn(turn)) {
            phaseStart = EngineTickPerformanceDiagnostics.start();
            updatePopulations();
            EngineTickPerformanceDiagnostics.finish(turn, "annual_population", solarSystems.size(), phaseStart);
        }

        phaseStart = EngineTickPerformanceDiagnostics.start();
        updateGovernance();
        EngineTickPerformanceDiagnostics.finish(turn, "governance", solarSystems.size(), phaseStart);
        phaseStart = EngineTickPerformanceDiagnostics.start();
        updateMarketsAndEconomy();
        EngineTickPerformanceDiagnostics.finish(turn, "markets_and_economy", solarSystems.size(), phaseStart);
        phaseStart = EngineTickPerformanceDiagnostics.start();
        updateResearch();
        EngineTickPerformanceDiagnostics.finish(turn, "research", empires.size(), phaseStart);
        phaseStart = EngineTickPerformanceDiagnostics.start();
        updateMacroStructures(marketPurchasesForTurn);
        EngineTickPerformanceDiagnostics.finish(turn, "macrostructures", orbitalStations.size() + constructionProjects.size(), phaseStart);
        phaseStart = EngineTickPerformanceDiagnostics.start();
        updateEspionage();
        EngineTickPerformanceDiagnostics.finish(turn, "espionage", empires.size(), phaseStart);
        phaseStart = EngineTickPerformanceDiagnostics.start();
        updateFleets(marketPurchasesForTurn);
        EngineTickPerformanceDiagnostics.finish(turn, "fleets", fleets.size() + independentShips.size(), phaseStart);
        phaseStart = EngineTickPerformanceDiagnostics.start();
        updateTerraforming(marketPurchasesForTurn);
        EngineTickPerformanceDiagnostics.finish(turn, "terraforming", terraformingProjects.size(), phaseStart);
        phaseStart = EngineTickPerformanceDiagnostics.start();
        updateMegastructures(marketPurchasesForTurn);
        EngineTickPerformanceDiagnostics.finish(turn, "megastructures", megastructures.size(), phaseStart);
        if (marketPurchasesForTurn != null) marketPurchasesForTurn.finish();
        marketPurchasesForTurn = null;
        phaseStart = EngineTickPerformanceDiagnostics.start();
        updateGalacticCommunity();
        EngineTickPerformanceDiagnostics.finish(turn, "galactic_community", empires.size(), phaseStart);
        phaseStart = EngineTickPerformanceDiagnostics.start();
        updateCouriers();
        EngineTickPerformanceDiagnostics.finish(turn, "couriers", courierShips.size(), phaseStart);
        phaseStart = EngineTickPerformanceDiagnostics.start();
        ImperialFinanceCoordinator.Settlement settlement = imperialFinance.settle(turn, empires, imperialBalanceSheets);
        empires = settlement.empires();
        imperialBalanceSheets = settlement.balanceSheets();
        EngineTickPerformanceDiagnostics.finish(turn, "imperial_finance", empires.size(), phaseStart);
        launchUsageKg = new HashMap<>();
        launchActivities = new ArrayList<>();
        phaseStart = EngineTickPerformanceDiagnostics.start();
        commercialHubs = commercialHubs.stream().map(hub -> hub.observeDay(turn)).toList();
        EngineTickPerformanceDiagnostics.finish(turn, "closing_hub_observation", commercialHubs.size(), phaseStart);
        EngineTickPerformanceDiagnostics.finish(turn, "daily_tick_total", solarSystems.size(), tickStart);
    }
    private void updateCouriers() {
        if (courierShips.isEmpty()) return;
        List<Empire> beforeTreasuries = empires;
        CourierArrivalProcessor.Result result = new CourierArrivalProcessor().advance(courierShips, empires, corporations);
        courierShips = new ArrayList<>(result.couriers());
        empires = new ArrayList<>(result.empires());
        corporations = new ArrayList<>(result.corporations());
        imperialFinance.recordTreasuryChanges(beforeTreasuries, empires);
    }

    private void updateTerraforming(com.spaceconquest.engine.market.MarketPurchaseQueue marketPurchases) {
        if (terraformingProjects.isEmpty()) return;
        List<Empire> beforeConstruction = empires;
        GameState construction = terraformingProcessor.processConstruction(getGameState(), marketPurchases);
        if (construction.terraformingProjects().stream().anyMatch(project -> project.isCompleted()
                && terraformingProjects.stream().anyMatch(old -> old.id().equals(project.id())
                && !old.isCompleted()))) audioSynthesizer.triggerCue(AudioSynthesizer.EVENT_TERRAFORM_COMPLETE);
        terraformingProjects = construction.terraformingProjects();
        empires = construction.empires(); corporations = construction.corporations();
        commercialHubs = construction.commercialHubs(); marketAccounts = construction.marketAccounts();
        imperialFinance.recordTreasuryChanges(beforeConstruction, empires);
    }

    private void updateMegastructures(com.spaceconquest.engine.market.MarketPurchaseQueue marketPurchases) {
        if (megastructures.isEmpty()) return;
        List<Empire> beforeConstruction = empires;
        GameState construction = megastructureProcessor.processMegastructures(getGameState(), marketPurchases);
        megastructures = construction.megastructures(); empires = construction.empires();
        corporations = construction.corporations(); commercialHubs = construction.commercialHubs();
        fleets = construction.fleets();
        marketAccounts = construction.marketAccounts();
        imperialFinance.recordTreasuryChanges(beforeConstruction, empires);
    }

    private void updateGalacticCommunity() {
        if (galacticCommunity == null) return;
        Map<String, Double> gdpMap = new HashMap<>();
        Map<String, Double> fleetMap = new HashMap<>();
        for (Empire emp : empires) {
            gdpMap.put(emp.id(), emp.treasuryCredits());
            fleetMap.put(emp.id(), 1000.0);
        }
        GalacticCommunityProcessor.CommunityTurnResult commRes = galacticCommunityProcessor.processSenateSession(
                galacticCommunity, empires, gdpMap, fleetMap, turn
        );
        galacticCommunity = commRes.updatedCommunity();
        if (!commRes.newlyPassedResolutions().isEmpty()) {
            audioSynthesizer.triggerCue(AudioSynthesizer.EVENT_SENATE_GAVEL);
        }
    }

    private void updateMacroStructures(com.spaceconquest.engine.market.MarketPurchaseQueue marketPurchases) {
        List<Empire> beforeConstruction = empires;
        GameState construction = macroStructureProcessor.advanceConstructionProjects(
                getGameState(), marketPurchases);
        constructionProjects = construction.constructionProjects();
        asteroidMiningBases = construction.asteroidMiningBases();
        orbitalStations = construction.orbitalStations();
        spaceElevators = construction.spaceElevators(); industrialFacilities = construction.industrialFacilities(); industryAccounts = construction.industryAccounts();
        fleets = construction.fleets();
        empires = construction.empires(); corporations = construction.corporations();
        commercialHubs = construction.commercialHubs(); marketAccounts = construction.marketAccounts();
        industrialFacilities = new com.spaceconquest.engine.macrostructure.OrbitalFactoryFacilityProcessor()
                .synchronize(getGameState()).industrialFacilities();
        imperialFinance.recordTreasuryChanges(beforeConstruction, empires);
    }

    private void updateOrbitalStationPower() {
        var result = new com.spaceconquest.engine.macrostructure.OrbitalStationPowerProcessor().process(
                orbitalStations, powerGrids, solarSystems, macroStructureProcessor,
                combatSchedule::stationCombatActive);
        orbitalStations = result.stations();
        powerGrids = result.powerGrids();
    }

    private void updateEspionage() {
        EspionageProcessor.EspionageTurnResult espRes = espionageProcessor.processEspionageTurn(
                espionageOperations, sleeperAgents, pirateBases, empires
        );
        espionageOperations = espRes.updatedOperations();
        sleeperAgents = espRes.updatedAgents();
        pirateBases = espRes.updatedBases();
    }

    private void updateIndustryAndPower(HouseholdEconomyProcessor.TurnResult payroll,
                                        com.spaceconquest.engine.market.MarketPurchaseQueue marketPurchases) {
        List<Empire> beforeConstruction = empires;
        GameState construction = industryProcessor.processIndustrialProduction(getGameState(),
                payroll.paidWorkersByFacility(), marketPurchases);
        industrialFacilities = construction.industrialFacilities();
        expansionProjects = construction.expansionProjects();
        shipyardLedger = construction.shipyardLedger(); shipConstructionOrders = construction.shipConstructionOrders(); fleets = construction.fleets(); auxiliaryForces = construction.auxiliaryForces();
        empires = construction.empires();
        corporations = construction.corporations();
        commercialHubs = construction.commercialHubs();
        marketAccounts = construction.marketAccounts();
        imperialFinance.recordTreasuryChanges(beforeConstruction, empires);
        List<Empire> beforeFuel = empires;
        PowerGenerationProcessor.Result power = powerGenerationProcessor.process(getGameState(),
                payroll.paidWorkersByFacility(), payroll.wagesByFacility(), true, marketPurchases);
        empires = power.empires();
        corporations = power.corporations();
        commercialHubs = power.hubs();
        marketAccounts = power.marketAccounts();
        industryAccounts = power.industryAccounts();
        imperialFinance.recordTreasuryChanges(beforeFuel, empires);
        PowerProcessor.DayResult balance = powerProcessor.balanceDay(getGameState(),
                power.generationKw(), payroll.paidWorkersByFacility());
        List<Empire> beforeLaunchPowerSettlement = empires;
        GameState beforePowerBilling = getGameState();
        PowerBillingProcessor.Result billing = new PowerBillingProcessor().process(getGameState(),
                balance, power.accounts(), payroll.paidWorkersByFacility());
        empires = billing.empires(); corporations = billing.corporations();
        householdAccounts = billing.households();
        powerGrids = billing.grids();
        industryAccounts = billing.industryAccounts();
        launchActivities = new ArrayList<>(billing.launchActivities());
        imperialFinance.recordTreasuryChanges(beforeLaunchPowerSettlement, empires);
        imperialFinance.recordIndustryFlows(billing.imperialReceipts(), billing.imperialExpenses());
        IndustryMarketProcessor.TurnResult marketResult = industryMarketProcessor.process(
                getGameState(), billing.poweredWorkers(), payroll.wagesByFacility(),
                payroll.paidWorkersByFacility(), billing.productionEnergy(), marketPurchases);
        empires = marketResult.empires(); corporations = marketResult.corporations();
        commercialHubs = marketResult.hubs();
        marketAccounts = marketResult.marketAccounts();
        geologicalDeposits = marketResult.deposits();
        powerGrids = com.spaceconquest.engine.industry.ProductionWork.settleGrids(beforePowerBilling, billing.grids(), marketResult.productionEnergyKwh());
        Map<String, IndustryAccount> accounts = new LinkedHashMap<>();
        for (IndustryAccount account : marketResult.industryAccounts()) accounts.put(account.facilityId(),
                account.withPowerCost(billing.facilityPowerCosts().getOrDefault(account.facilityId(), 0.0)));
        for (IndustryAccount account : power.accounts()) accounts.computeIfPresent(account.facilityId(),
                (id, settled) -> settled.withDailyTransactions(account.withPowerSale(
                        billing.plantSales().getOrDefault(id, 0.0) + marketResult.productionPlantSales().getOrDefault(id, 0.0))
                        .withMaintenanceCost(settled.maintenanceCostsCredits())));
        industryAccounts = List.copyOf(accounts.values()); businessLedger = marketResult.businessLedger();
        GameState recovery = orbitalResourceRecoveryProcessor.process(getGameState());
        commercialHubs = recovery.commercialHubs();
        industryAccounts = recovery.industryAccounts();
        imperialFinance.recordIndustryFlows(marketResult.imperialReceipts(), marketResult.imperialExpenses());
    }
    private void updateFleets() {
        updateFleets(marketPurchasesForTurn);
    }

    private void updateFleets(com.spaceconquest.engine.market.MarketPurchaseQueue marketPurchases) {
        fogOfWarStates = sensorProcessor.updateSensorCoverage(getGameState(), List.of());
        GameState operation = IndependentFleetProjection.addProxies(getGameState());
        operation = com.spaceconquest.engine.ship.AutonomousFleetFuelSharingProcessor.advance(operation, races);
        GameState protection = com.spaceconquest.engine.ship.FleetProtectionProcessor.advance(operation, races);
        GameState interception = com.spaceconquest.engine.ship.FleetInterceptProcessor.advance(protection, marketPurchases);
        GameState mining = com.spaceconquest.engine.ship.ShipMiningProcessor.powerAndAdvance(
                interception, marketPurchases);
        GameState salvaging = com.spaceconquest.engine.combat.ShipSalvageOrderProcessor.beforeFleetMovement(mining);
        GameState debrisAvoidance = salvaging.withFleets(salvaging.fleets().stream()
                .map(fleet -> com.spaceconquest.engine.ship.LocalSpaceTravel.rerouteForDetectedDebris(salvaging, fleet)).toList());
        GameState moved = debrisAvoidance.withFleets(fleetProcessor.processFleetMovements(
                debrisAvoidance.fleets(), orbitalStations, diplomaticRelations));
        GameState salvageArrivals = com.spaceconquest.engine.combat.ShipSalvageOrderProcessor.afterFleetMovement(moved);
        GameState debrisCollisions = salvageArrivals.withFleets(
                com.spaceconquest.engine.combat.SpaceDebrisHazardProcessor.applyCollisions(debrisAvoidance, salvageArrivals));
        GameState restored = IndependentFleetProjection.restore(debrisCollisions);
        fleets = restored.fleets(); independentShips = new ArrayList<>(restored.independentShips());
        shipSalvageOrders = new ArrayList<>(restored.shipSalvageOrders());
        researchProjects = new ArrayList<>(restored.researchProjects());
        researchInsights = new ArrayList<>(restored.researchInsights());
        tradeRoutes = restored.tradeRoutes(); fleetServiceEvents = restored.fleetServiceEvents();
        commercialHubs = restored.commercialHubs(); marketAccounts = restored.marketAccounts();
        empires = restored.empires(); corporations = restored.corporations();
        geologicalDeposits = restored.geologicalDeposits(); shipMiningState = restored.shipMiningState();
        GameState arrivals = com.spaceconquest.engine.ship.BaseRepairProcessor.advanceDay(
                PassengerTransitProcessor.advanceDayWithLifeSupportRecoveryIncludingIndependentShips(
                        getGameState(), races), marketPurchases);
        GameState engagements = combatSchedule.resolveDaily(arrivals);
        GameState stationSalvage = com.spaceconquest.engine.combat.SpaceDebrisSalvageProcessor
                .salvageOrbitalStations(engagements);
        fleets = engagements.fleets(); independentShips = new ArrayList<>(engagements.independentShips());
        commercialHubs = arrivals.commercialHubs(); marketAccounts = arrivals.marketAccounts();
        solarSystems = arrivals.solarSystems(); empires = arrivals.empires(); corporations = arrivals.corporations();
        passengerManifests = arrivals.passengerManifests();
        fleetEngagements = new ArrayList<>(stationSalvage.fleetEngagements());
        orbitalStations = new ArrayList<>(stationSalvage.orbitalStations());
        researchProjects = new ArrayList<>(stationSalvage.researchProjects());
        researchInsights = new ArrayList<>(stationSalvage.researchInsights());
        auxiliaryForces = engagements.auxiliaryForces();
        shipSalvageOrders = new ArrayList<>(engagements.shipSalvageOrders());
        fogOfWarStates = sensorProcessor.updateSensorCoverage(getGameState(), List.of());
    }

    public synchronized void setSubdailyCombatEnabled(boolean enabled) {
        combatSchedule.setMinuteMode(enabled);
    }

    public synchronized GameState processCombatInterval() {
        if (combatSchedule.minuteMode()) applyGameStateInternal(combatSchedule.resolveMinute(getGameState()));
        return getGameState();
    }
    private void updateResearch() {
        var result = new ResearchTickProcessor().process(getGameState(), races, researchProcessor);
        researchProjects = new ArrayList<>(result.projects());
        empires = new ArrayList<>(result.empires());
        applicationOptimizations = new ArrayList<>(result.optimizations());
        researchHistory = result.history(); developmentKnowledge = result.knowledge();
    }

    private void updateGovernance() {
        if (ministryPortfolios.isEmpty()) {
            try {
                ministryPortfolios = DataModelLoader.loadMinistries();
            } catch (java.io.IOException e) {
                logger.error("Failed to load ministries during update", e);
            }
        }

        // 1. Recalculate imperial cabinet ministerial efficiencies
        empires = empires.stream()
                .map(empire -> governanceProcessor.updateEmpireCabinet(empire, ministryPortfolios))
                .toList();

        // 2. Update dynamic territorial control based on range of influence (I_v)
        empires = territoryProcessor.updateTerritorialControl(getGameState());

        // 3. Democratic election cycles every five calendar years.
        if (gameClock.beginsElectionYearAtTurn(turn) && !commercialHubs.isEmpty()) {
            Map<String, Double> shortages = calculateAverageShortages();
            empires = empires.stream()
                    .map(empire -> {
                        if ("Individualist".equalsIgnoreCase(empire.societyStructure())) {
                            return accessionManager.runDemocraticElection(empire, shortages, ministryPortfolios);
                        }
                        return empire;
                    })
                    .toList();
        }
    }

    private Map<String, Double> calculateAverageShortages() {
        Map<String, Double> shortages = new HashMap<>();
        for (CommercialHub hub : commercialHubs) {
            for (Map.Entry<String, MarketOrder> entry : hub.activeOrders().entrySet()) {
                String res = entry.getKey();
                double score = entry.getValue().shortcomingScore();
                shortages.merge(res, score, Math::max);
            }
        }
        return shortages;
    }

    private void updatePopulations() {
        solarSystems = solarSystems.stream()
            .map(system -> {
                String empireId = empires.stream()
                        .filter(empire -> empire.controlledSystemIds().contains(system.id()))
                        .map(Empire::id)
                        .findFirst().orElse(null);
                return new SolarSystem(
                        system.id(), system.name(), system.description(), system.x(), system.y(), system.z(),
                        system.sunMass(), system.sunDiameter(), system.sunColor(),
                        system.planets().stream().map(planet -> updatePlanet(planet, empireId)).toList(),
                        system.asteroidBelts().stream()
                                .map(belt -> updateAsteroidBelt(belt, empireId)).toList()
                );
            })
            .toList();
        orbitalStations = orbitalStations.stream().map(station -> {
            String empireId = empires.stream().filter(empire ->
                    empire.controlledSystemIds().contains(station.systemId()))
                    .map(Empire::id).findFirst().orElse(null);
            List<Population> grown = station.populations().stream()
                    .map(population -> updatePopulation(population, station.id(), empireId)).toList();
            return station.withPopulations(fitOrbitalCapacity(grown, station.habitationCapacityByAtmosphereProfile()));
        }).toList();
        householdAccounts = householdAccounts.stream()
                .map(HouseholdAccount::withResetAnnualShortfall).toList();
    }

    private void updateMarketsAndEconomy() {
        GameState gasCargo = new com.spaceconquest.engine.macrostructure.OrbitalFuelGasTransferProcessor()
                .transferToStationCargo(getGameState());
        orbitalStations = gasCargo.orbitalStations();
        GameState storedOrbitalCargo = new com.spaceconquest.engine.macrostructure.OrbitalStationCargoStorageProcessor()
                .storeCargo(gasCargo);
        orbitalStations = storedOrbitalCargo.orbitalStations();
        commercialHubs = storedOrbitalCargo.commercialHubs();
        GameState marketOpening = getGameState();
        List<CommercialHub> repricedHubs = marketProcessor.updateCommercialHubs(marketOpening,
                marketDemandProcessor.refresh(marketOpening, races));
        commercialHubs = marketDemandProcessor.refresh(marketOpening.withCommercialHubs(repricedHubs), races);
        ensureMarketAccounts();
        GameState procurement = com.spaceconquest.engine.market.SupplyProcurement.prepare(getGameState()); businessLedger = procurement.businessLedger(); marketAccounts = procurement.marketAccounts();
        Map<String, Double> trustPenalties = activeCorporateTrustPenalties();
        GameState invested = corporateInvestmentProcessor.processCorporateInvestments(getGameState(), trustPenalties);
        corporations = invested.corporations();
        industrialFacilities = invested.industrialFacilities();
        expansionProjects = invested.expansionProjects();
        shipDesigns = invested.shipDesigns();
        fleets = invested.fleets();
        marketPurchasesForTurn = com.spaceconquest.engine.market.MarketPurchaseQueue.openFor(getGameState());
        var marketPurchases = marketPurchasesForTurn;

        // 4. Automated Trade & Logistics Routes
        LogisticsProcessor.FreightResult logisticsResult =
                logisticsProcessor.processTradeRoutes(IndependentFleetProjection.addProxies(getGameState()),
                        marketPurchases);
        GameState logisticsState = IndependentFleetProjection.restore(logisticsResult.state());
        List<Empire> beforeTreasuries = empires;
        tradeRoutes = logisticsState.tradeRoutes();
        commercialHubs = logisticsState.commercialHubs();
        marketAccounts = logisticsState.marketAccounts();
        powerGrids = logisticsState.powerGrids();
        launchUsageKg = new HashMap<>(logisticsState.launchUsageKg());
        launchActivities = new ArrayList<>(logisticsState.launchActivities());
        fleets = logisticsState.fleets(); independentShips = new ArrayList<>(logisticsState.independentShips());
        empires = logisticsState.empires();
        imperialFinance.recordTreasuryChanges(beforeTreasuries, empires);
        corporations = logisticsState.corporations();

        GameState reactorFuel = com.spaceconquest.engine.macrostructure.OrbitalReactorFuelResupply
                .transferDeliveredFuel(getGameState(), turn);
        orbitalStations = reactorFuel.orbitalStations();
        commercialHubs = reactorFuel.commercialHubs();
        updateOrbitalStationPower();

        SystemEconomyProcessor.SystemEconomyTurnResult economyResult = systemEconomyProcessor.processSystemEconomies(getGameState());
        systemEconomies = economyResult.updatedEconomies();
        empires = economyResult.updatedEmpires();

        GameState householdOpening = com.spaceconquest.engine.industry.FactoryConstruction
                .prepare(getGameState(), marketPurchases);
        var operatingForecast = com.spaceconquest.engine.industry.GridSupplyPricing.forecast(householdOpening);
        GameState operatingPlan = com.spaceconquest.engine.economy.BusinessOperatingPlan
                .prepare(householdOpening, operatingForecast);
        businessLedger = operatingPlan.businessLedger();
        HouseholdEconomyProcessor.TurnResult householdResult = householdEconomyProcessor.processPrepared(
                operatingPlan, races, gameClock.beginsNewMonthAtTurn(turn), marketPurchases,
                operatingForecast.tariffs());
        householdAccounts = householdResult.householdAccounts();
        orbitalStations = householdResult.orbitalStations();
        marketAccounts = householdResult.marketAccounts();
        commercialHubs = householdResult.commercialHubs();
        corporations = householdResult.corporations();
        industryAccounts = householdResult.industryAccounts(); businessLedger = householdResult.businessLedger();
        GameState recoveredStationWater = new com.spaceconquest.engine.macrostructure.OrbitalHouseholdWaterRecoveryProcessor()
                .process(getGameState());
        householdAccounts = recoveredStationWater.householdAccounts();
        orbitalStations = recoveredStationWater.orbitalStations();
        GameState capturedRespirationGas = new com.spaceconquest.engine.macrostructure.OrbitalRespirationGasCaptureProcessor()
                .process(getGameState(), races);
        orbitalStations = capturedRespirationGas.orbitalStations();
        GameState recoveredRespirationOxygen = new com.spaceconquest.engine.macrostructure.OrbitalRespirationOxygenRecoveryProcessor()
                .process(getGameState(), races);
        orbitalStations = recoveredRespirationOxygen.orbitalStations();
        List<Empire> beforeIndustryPayroll = empires;
        empires = householdResult.empires();
        imperialFinance.recordTreasuryChanges(beforeIndustryPayroll, empires);
        updateIndustryAndPower(householdResult, marketPurchases);
        var survival = com.spaceconquest.engine.economy.SubsistenceMortality.apply(getGameState());
        solarSystems = survival.solarSystems(); orbitalStations = survival.orbitalStations(); householdAccounts = survival.householdAccounts();
        var survey = com.spaceconquest.engine.industry.SurveyOperations.advance(getGameState(),
                householdResult.paidWorkersByFacility(), marketPurchases);
        fleets = survey.fleets(); industryAccounts = survey.industryAccounts(); surveyTeams = survey.surveyTeams(); geologicalDeposits = survey.geologicalDeposits(); commercialHubs = survey.commercialHubs(); marketAccounts = survey.marketAccounts(); empires = survey.empires();
        var beforeOperatingCapital = empires; var profitTax = com.spaceconquest.engine.economy.BusinessSettlement.closeDay(getGameState());
        corporations = profitTax.state().corporations(); corporateTaxAccounts = profitTax.state().corporateTaxAccounts();
        empires = profitTax.state().empires(); industryAccounts = profitTax.state().industryAccounts(); businessLedger = profitTax.state().businessLedger(); imperialFinance.recordTreasuryChanges(beforeOperatingCapital, empires);
        GameState piracy = new com.spaceconquest.engine.espionage.CorporatePiracyProcessor().process(getGameState());
        corporations = piracy.corporations(); pirateBases = piracy.pirateBases();
        PlanetaryMunicipalProcessor.MunicipalTurnResult municipalResult =
                planetaryMunicipalProcessor.processMunicipalFinances(getGameState(), householdResult,
                        profitTax.collectedByBody());
        planetaryBalanceSheets = municipalResult.balanceSheets();
        industryAccounts = municipalResult.industryAccounts();
        if (municipalResult.dispatchedCouriers() != null && !municipalResult.dispatchedCouriers().isEmpty()) {
            courierShips.addAll(municipalResult.dispatchedCouriers());
        }
        empires = municipalResult.updatedEmpires();
        var municipalMaterials = new com.spaceconquest.engine.economy.MunicipalMaterialProcessor()
                .process(getGameState(), marketPurchases);
        planetaryBalanceSheets = municipalMaterials.balanceSheets(); commercialHubs = municipalMaterials.commercialHubs(); marketAccounts = municipalMaterials.marketAccounts();
        householdAccounts = com.spaceconquest.engine.economy.WorkforceSkillPolicy.settleDailyLearning(getGameState());
        imperialFinance.recordMunicipal(planetaryBalanceSheets, empires, municipalResult.newImperialDebtCredits());
        GameState currentState = getGameState();
        CrimeProcessor.CrimeResult crimeResult = crimeProcessor.processCrime(currentState);
        empires = crimeResult.empires();
        shadowSyndicates = crimeResult.shadowSyndicates();
    }
    private Planet updatePlanet(Planet p, String empireId) {
        return new Planet(
            p.id(), p.name(), p.description(), p.mass(), p.gravity(), p.distance(), 
            p.inclination(), p.diameter(), p.type(), p.atmosphere(), p.hasLiquidWater(), 
            p.waterLevel(), p.resources(),
            p.moons().stream().map(moon -> updateMoon(moon, empireId)).toList(),
            p.populations().stream().map(pop -> updatePopulation(pop, p.id(), empireId)).toList()
        );
    }

    private void ensureMarketAccounts() {
        List<Empire> beforeCapitalization = empires;
        empires = new ArrayList<>(empires);
        corporations = new ArrayList<>(corporations);
        java.util.Set<String> funded = marketAccounts.stream()
                .map(MarketAccount::hubId).collect(java.util.stream.Collectors.toSet());
        List<MarketAccount> updated = new ArrayList<>(marketAccounts);
        for (CommercialHub hub : commercialHubs) {
            if (!funded.add(hub.id())) continue;
            double requested = com.spaceconquest.engine.market.MarketStockpilePolicy.initialHubAccountCredits();
            updated.add(new MarketAccount(hub.id(), capitalizeMarketHub(hub, requested)));
        }
        marketAccounts = updated;
        imperialFinance.recordTreasuryChanges(beforeCapitalization, empires);
    }

    private double capitalizeMarketHub(CommercialHub hub, double requestedCredits) {
        var owner = com.spaceconquest.engine.economy.MarketHubOwner.resolve(getGameState(), hub).orElse(null);
        if (owner == null) return 0;
        if (owner.corporation()) {
            for (int index = 0; index < corporations.size(); index++) {
                Corporation corporation = corporations.get(index);
                if (!owner.entityId().equals(corporation.id())) continue;
                double funded = Math.min(requestedCredits, Math.max(0, corporation.liquidCapitalReserves()));
                corporations.set(index, withCapital(corporation,
                        corporation.liquidCapitalReserves() - funded));
                return funded;
            }
            return 0;
        }
        for (int index = 0; index < empires.size(); index++) {
            Empire empire = empires.get(index);
            if (!owner.entityId().equals(empire.id())) continue;
            double funded = Math.min(requestedCredits, Math.max(0, empire.treasuryCredits()));
            empires.set(index, withTreasury(empire, empire.treasuryCredits() - funded));
            return funded;
        }
        return 0;
    }

    private Corporation withCapital(Corporation corporation, double capital) {
        return new Corporation(corporation.id(), corporation.name(), corporation.empireId(),
                corporation.headquartersEntityId(), corporation.marketOrientation(), capital,
                corporation.ownedFacilityIds(), corporation.ownedShipIds(), corporation.claimedVeinIds());
    }

    private Empire withTreasury(Empire empire, double treasury) {
        return new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(), treasury,
                empire.corporateTaxRate(), empire.controlledSystemIds(), empire.ministries(),
                empire.systemGovernorAssignments(), empire.unlockedTechIds(), empire.activeShipDesignIds());
    }
    private Moon updateMoon(Moon m, String empireId) {
        return new Moon(
            m.id(), m.name(), m.description(), m.mass(), m.gravity(), m.distance(),
            m.diameter(), m.atmosphere(), m.hasLiquidWater(), m.waterLevel(), m.resources(),
            m.populations().stream().map(pop -> updatePopulation(pop, m.id(), empireId)).toList()
        );
    }
    private AsteroidBelt updateAsteroidBelt(AsteroidBelt ab, String empireId) {
        return new AsteroidBelt(
            ab.id(), ab.name(), ab.description(), ab.resources(),
            ab.populations().stream().map(pop -> updatePopulation(pop, ab.id(), empireId)).toList(), ab.distanceKm()
        );
    }
    private Population updatePopulation(Population pop, String bodyId, String empireId) {
        Race race = races.stream()
            .filter(r -> r.id().equals(pop.raceId()))
            .findFirst()
            .orElse(null);
        if (race == null) return pop;
        double weightedStress = 0.0;
        long countedPeople = 0L;
        for (HouseholdAccount account : householdAccounts) {
            if (!bodyId.equals(account.bodyId()) || !pop.raceId().equals(account.raceId())) continue;
            weightedStress += account.wellbeing().annualAverageShortfall() * account.headcount();
            countedPeople += account.headcount();
        }
        double averageStress = countedPeople == 0L ? 0.0 : weightedStress / countedPeople;
        double warStress = activeCivilianWarStress(empireId);
        return populationProcessor.advanceYears(pop, race, 1, 1, List.of(), averageStress + warStress);
    }

    private List<Population> fitOrbitalCapacity(List<Population> populations, Map<String, Long> capacityByProfile) {
        var policy = RespirationPolicy.load();
        var racesById = races.stream().collect(java.util.stream.Collectors.toMap(Race::id, race -> race));
        var countsByProfile = new HashMap<String, Long>();
        for (Population population : populations) {
            var race = racesById.get(population.raceId());
            if (race != null) countsByProfile.merge(policy.profileIdForRace(race), population.totalCount(), Math::addExact);
        }
        var ratios = new HashMap<String, Double>();
        countsByProfile.forEach((profile, residents) -> ratios.put(profile, residents == 0 ? 1
                : Math.min(1, (double) capacityByProfile.getOrDefault(profile, 0L) / residents)));
        return populations.stream().map(population -> {
            var race = racesById.get(population.raceId());
            return race == null ? population : scalePopulation(population,
                    ratios.getOrDefault(policy.profileIdForRace(race), 0.0));
        }).toList();
    }

    private Population scalePopulation(Population population, double ratio) {
        if (ratio >= 1) return population;
        var ages = new HashMap<Integer, Long>();
        population.ageGroups().forEach((age, count) -> {
            long fitted = (long) Math.floor(count * ratio);
            if (fitted > 0) ages.put(age, fitted);
        });
        return new Population(population.raceId(), ages);
    }

    double activeCivilianWarStress(String empireId) {
        if (empireId == null) return 0.0;
        return warDeclarations.stream()
                .filter(declaration -> declaration.initiatorType()
                        == com.spaceconquest.engine.governance.DiplomaticParticipant.Type.EMPIRE)
                .filter(declaration -> empireId.equals(declaration.initiatorEmpireId()))
                .filter(declaration -> DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(
                        diplomacyProcessor.getDiplomaticTier(declaration.initiator(),
                                declaration.target(), diplomaticRelations)))
                .mapToDouble(declaration -> Math.max(0.0, -declaration.civilianHappinessPenalty()))
                .max().orElse(0.0);
    }

    Map<String, Double> activeCorporateTrustPenalties() {
        Map<String, Double> penalties = new HashMap<>();
        for (WarDeclarationRecord declaration : warDeclarations) {
            if (declaration.initiatorType() != com.spaceconquest.engine.governance.DiplomaticParticipant.Type.EMPIRE) {
                continue;
            }
            if (!DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(diplomacyProcessor.getDiplomaticTier(
                    declaration.initiator(), declaration.target(), diplomaticRelations))) {
                continue;
            }
            if (declaration.corporateTrustPenalty() < 0.0) {
                penalties.merge(declaration.initiatorEmpireId(), declaration.corporateTrustPenalty(), Math::min);
            }
        }
        return penalties;
    }

    @Override
    public synchronized GameState getGameState() {
        return new GameState(
                turn, running.get() ? "RUNNING" : "STOPPED", solarSystems, empires,
                corporations, commercialHubs, shadowSyndicates, diplomaticRelations,
                systemGovernors, researchProjects, technologyExchangeRoutes, shipDesigns,
                shipConstructionOrders, fleets, passengerManifests, geologicalDepositSnapshot(), asteroidMiningBases,
                powerGrids, industrialFacilities, facilityMarketHubIds, expansionProjects, orbitalStations,
                spaceElevators, constructionProjects, sleeperAgents, espionageOperations,
                pirateBases, terraformingProjects, megastructures, galacticCommunity,
                tradeRoutes, fogOfWarStates, systemEconomies, courierShips,
                planetaryBalanceSheets, imperialBalanceSheets, householdAccounts, marketAccounts,
                industryAccounts, corporateTaxAccounts, launchUsageKg, launchActivities,
                warDeclarations, diplomaticProposals, fleetEngagements, applicationOptimizations, auxiliaryForces, fleetServiceEvents, researchHistory, shipyardLedger, shipMiningState, businessLedger, supplyDevelopmentPlans, surveyTeams, developmentKnowledge, independentShips, shipSalvageOrders, researchInsights, empirePolicySettings
        );
    }

    private List<GeologicalDeposit> geologicalDepositSnapshot() {
        if (geologicalDepositSnapshotSource != geologicalDeposits) {
            geologicalDepositSnapshotSource = geologicalDeposits;
            geologicalDepositSnapshot = List.copyOf(geologicalDeposits);
        }
        return geologicalDepositSnapshot;
    }

    public ResearchProcessor getResearchProcessor() { return researchProcessor; }

    public FleetProcessor getFleetProcessor() { return fleetProcessor; }

    public ProspectingProcessor getProspectingProcessor() { return prospectingProcessor; }

    public PowerProcessor getPowerProcessor() { return powerProcessor; }

    public IndustryProcessor getIndustryProcessor() { return industryProcessor; }

    public TacticalCombatProcessor getTacticalCombatProcessor() { return tacticalCombatProcessor; }

    public OrbitalBombardmentProcessor getOrbitalBombardmentProcessor() { return orbitalBombardmentProcessor; }

    public ColonizationProcessor getColonizationProcessor() { return colonizationProcessor; }

    public MacroStructureProcessor getMacroStructureProcessor() { return macroStructureProcessor; }

    public EspionageProcessor getEspionageProcessor() { return espionageProcessor; }

    public RefinementProcessor getRefinementProcessor() { return refinementProcessor; }

    public TerraformingProcessor getTerraformingProcessor() {
        return terraformingProcessor;
    }

    public MegastructureProcessor getMegastructureProcessor() {
        return megastructureProcessor;
    }

    public SystemEconomyProcessor getSystemEconomyProcessor() {
        return systemEconomyProcessor;
    }

    public GalacticCommunityProcessor getGalacticCommunityProcessor() {
        return galacticCommunityProcessor;
    }

    public VictoryConditionChecker getVictoryConditionChecker() {
        return victoryConditionChecker;
    }

    public AudioSynthesizer getAudioSynthesizer() {
        return audioSynthesizer;
    }

    public CampaignSetup getCampaignSetup() {
        return campaignSetup;
    }

    public void setCampaignSetup(CampaignSetup campaignSetup) {
        this.campaignSetup = campaignSetup;
    }

    public List<GeoengineeringProject> getTerraformingProjects() {
        return terraformingProjects;
    }

    public List<Megastructure> getMegastructures() {
        return megastructures;
    }

    public GalacticCommunity getGalacticCommunity() {
        return galacticCommunity;
    }

    public void setGalacticCommunity(GalacticCommunity galacticCommunity) {
        this.galacticCommunity = galacticCommunity;
    }

    public GameClock getGameClock() {
        return gameClock;
    }

    public synchronized List<Planet> getAllPlanets() {
        List<Planet> all = new ArrayList<>();
        for (SolarSystem sys : solarSystems) {
            all.addAll(sys.planets());
        }
        return all;
    }

    public synchronized List<AtmosphericComposition> getAtmospheres() {
        return getGameState().atmosphericCompositions();
    }

    public synchronized void applyGameState(GameState state) {
        applyGameStateInternal(state);
    }

    private void applyGameStateInternal(GameState state) {
        if (state == null) return;
        this.turn = state.turn();
        this.solarSystems = new ArrayList<>(state.solarSystems());
        this.empires = new ArrayList<>(state.empires());
        this.corporations = new ArrayList<>(state.corporations());
        this.commercialHubs = new ArrayList<>(state.commercialHubs());
        this.shadowSyndicates = new ArrayList<>(state.shadowSyndicates());
        this.diplomaticRelations = new ArrayList<>(state.diplomaticRelations());
        this.systemGovernors = new ArrayList<>(state.systemGovernors());
        this.researchProjects = new ArrayList<>(state.researchProjects());
        this.technologyExchangeRoutes = new ArrayList<>(state.technologyExchangeRoutes());
        this.shipyardLedger = state.shipyardLedger(); this.shipDesigns = new ArrayList<>(state.shipDesigns()); this.shipConstructionOrders = new ArrayList<>(state.shipConstructionOrders());
        this.fleets = new ArrayList<>(state.fleets());
        this.independentShips = new ArrayList<>(state.independentShips());
        this.shipSalvageOrders = new ArrayList<>(state.shipSalvageOrders());
        this.researchInsights = new ArrayList<>(state.researchInsights());
        this.empirePolicySettings = new ArrayList<>(state.empirePolicySettings());
        this.passengerManifests = new ArrayList<>(state.passengerManifests());
        this.geologicalDeposits = new ArrayList<>(state.geologicalDeposits()); this.shipMiningState = state.shipMiningState();
        this.asteroidMiningBases = new ArrayList<>(state.asteroidMiningBases());
        this.powerGrids = new ArrayList<>(state.powerGrids());
        this.industrialFacilities = new ArrayList<>(state.industrialFacilities());
        this.facilityMarketHubIds = new HashMap<>(state.facilityMarketHubIds());
        this.expansionProjects = new ArrayList<>(state.expansionProjects());
        this.orbitalStations = new ArrayList<>(state.orbitalStations());
        this.spaceElevators = new ArrayList<>(state.spaceElevators());
        this.constructionProjects = new ArrayList<>(state.constructionProjects());
        this.sleeperAgents = new ArrayList<>(state.sleeperAgents());
        this.espionageOperations = new ArrayList<>(state.espionageOperations());
        this.pirateBases = new ArrayList<>(state.pirateBases());
        this.terraformingProjects = new ArrayList<>(state.terraformingProjects());
        this.megastructures = new ArrayList<>(state.megastructures());
        this.galacticCommunity = state.galacticCommunity();
        this.tradeRoutes = new ArrayList<>(state.tradeRoutes());
        this.fogOfWarStates = new ArrayList<>(state.fogOfWarStates());
        if (state.systemEconomies() != null && !state.systemEconomies().isEmpty()) {
            this.systemEconomies = new ArrayList<>(state.systemEconomies());
        } else {
            this.systemEconomies = initializeDefaultSystemEconomies(this.solarSystems, this.empires, this.orbitalStations);
        }
        if (state.planetaryBalanceSheets() != null) {
            this.planetaryBalanceSheets = new ArrayList<>(state.planetaryBalanceSheets());
        } else {
            this.planetaryBalanceSheets = new ArrayList<>();
        }
        this.courierShips = new ArrayList<>(state.courierShips());
        this.imperialBalanceSheets = new ArrayList<>(state.imperialBalanceSheets());
        this.householdAccounts = new ArrayList<>(state.householdAccounts());
        this.marketAccounts = new ArrayList<>(state.marketAccounts());
        this.industryAccounts = new ArrayList<>(state.industryAccounts());
        this.corporateTaxAccounts = new ArrayList<>(state.corporateTaxAccounts()); this.businessLedger = state.businessLedger(); this.supplyDevelopmentPlans = state.supplyDevelopmentPlans(); this.surveyTeams = state.surveyTeams();
        this.launchUsageKg = new HashMap<>(state.launchUsageKg());
        this.launchActivities = new ArrayList<>(state.launchActivities());
        this.warDeclarations = new ArrayList<>(state.warDeclarations());
        this.diplomaticProposals = new ArrayList<>(state.diplomaticProposals());
        this.fleetEngagements = new ArrayList<>(state.fleetEngagements());
        this.applicationOptimizations = new ArrayList<>(state.applicationOptimizations()); this.auxiliaryForces = state.auxiliaryForces(); fleetServiceEvents = state.fleetServiceEvents();
        researchHistory = state.researchHistory(); developmentKnowledge = state.developmentKnowledge();
    }

    public synchronized void recordCommandTreasuryChanges(List<Empire> before, List<Empire> after) {
        imperialFinance.recordCommands(before, after);
    }

    public List<PlanetaryBalanceSheet> getPlanetaryBalanceSheets() {
        return planetaryBalanceSheets;
    }
    public void setPlanetaryBalanceSheets(List<PlanetaryBalanceSheet> planetaryBalanceSheets) {
        this.planetaryBalanceSheets = planetaryBalanceSheets != null ? new ArrayList<>(planetaryBalanceSheets) : new ArrayList<>();
    }
    public List<SystemEconomy> getSystemEconomies() {
        return systemEconomies;
    }
    public void setSystemEconomies(List<SystemEconomy> systemEconomies) {
        this.systemEconomies = systemEconomies != null ? new ArrayList<>(systemEconomies) : new ArrayList<>();
    }
    private List<SystemEconomy> initializeDefaultSystemEconomies(List<SolarSystem> systems, List<Empire> empiresList,
                                                                 List<OrbitalStation> stations) {
        List<SystemEconomy> list = new ArrayList<>();
        if (systems == null) return list;
        for (SolarSystem sys : systems) {
            long totalPop = 0;
            if (sys.planets() != null) {
                for (Planet p : sys.planets()) {
                    if (p.populations() != null) {
                        for (Population pop : p.populations()) {
                            totalPop += pop.totalCount();
                        }
                    }
                    if (p.moons() != null) {
                        for (Moon m : p.moons()) {
                            if (m.populations() != null) {
                                for (Population pop : m.populations()) {
                                    totalPop += pop.totalCount();
                                }
                            }
                        }
                    }
                }
                for (AsteroidBelt belt : sys.asteroidBelts()) {
                    if (belt.populations() != null) {
                        for (Population pop : belt.populations()) totalPop += pop.totalCount();
                    }
                }
                for (OrbitalStation station : stations) {
                    if (sys.id().equals(station.systemId()) && station.populations() != null) {
                        for (Population pop : station.populations()) totalPop += pop.totalCount();
                    }
                }
            }
            if (totalPop > 0) {
                String ownerEmpireId = "terran_confederation";
                if (empiresList != null) {
                    for (Empire emp : empiresList) {
                        if (emp.controlledSystemIds() != null && emp.controlledSystemIds().contains(sys.id())) {
                            ownerEmpireId = emp.id();
                            break;
                        }
                    }
                }
                list.add(SystemEconomy.createDefault(sys.id(), ownerEmpireId, totalPop));
            }
        }
        return list;
    }
    public List<TradeRoute> getTradeRoutes() {
        return tradeRoutes;
    }
    public void setTradeRoutes(List<TradeRoute> tradeRoutes) {
        this.tradeRoutes = tradeRoutes != null ? new ArrayList<>(tradeRoutes) : new ArrayList<>();
    }
    public List<FogOfWarState> getFogOfWarStates() {
        return fogOfWarStates;
    }
    public void setFogOfWarStates(List<FogOfWarState> fogOfWarStates) {
        this.fogOfWarStates = fogOfWarStates != null ? new ArrayList<>(fogOfWarStates) : new ArrayList<>();
    }
    public LogisticsProcessor getLogisticsProcessor() {
        return logisticsProcessor;
    }
    public SensorProcessor getSensorProcessor() {
        return sensorProcessor;
    }
    public void reset(GameState state) {
        applyGameState(state);
        if (state != null) gameClock.alignTurn(state.turn());
    }
}
