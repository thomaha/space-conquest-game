package com.spaceconquest.control;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.PopulationProcessor;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.SaveGameManager;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.scenario.StartingOrbitalAssets;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipComponentCatalog;
import com.spaceconquest.engine.ship.ShipDesignSpecification;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import com.spaceconquest.engine.ship.HullTechnology;
import com.spaceconquest.engine.technology.ResearchProject;
import com.spaceconquest.engine.technology.ResearchWorkforce;
import com.spaceconquest.control.command.LoadOrbitalCargoManifestCommand;
import com.spaceconquest.control.command.UnloadShipToOrbitalStationCommand;
import com.spaceconquest.control.command.ExpandOrbitalStationFrameCommand;
import com.spaceconquest.control.command.AddStationModuleCommand;
import com.spaceconquest.control.command.BuildDevelopedFactoryCommand;
import com.spaceconquest.control.command.DesignShipCommand;
import com.spaceconquest.control.command.QueueShipBuildCommand;
import com.spaceconquest.control.command.StartResearchCommand;
import com.spaceconquest.control.ai.EmpireAIController;
import com.spaceconquest.control.command.CommandQueue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Opt-in, no-UI player campaign for long-range research and economy checks. */
@EnabledIfSystemProperty(named = "spaceconquest.asteroidPlaythrough.enabled", matches = "true")
class HeadlessAsteroidMiningPlaythroughTest {
    private static final String PLAYER_ID = "terran_confederation";
    private static final List<StationModuleTarget> ASTEROID_STATION_MODULES = List.of(
            new StationModuleTarget("orbital_habitation_block", 2),
            new StationModuleTarget("orbital_life_support", 2),
            new StationModuleTarget("orbital_food_production", 1),
            new StationModuleTarget("orbital_solar_array", 2),
            new StationModuleTarget("orbital_commerce_hub", 1),
            new StationModuleTarget("small_cargo_hangar", 1),
            new StationModuleTarget("external_ware_storage", 2));
    private final java.util.Set<String> reportedBlockedMaterialLoads = new java.util.HashSet<>();
    @Test
    @Timeout(value = 1800, unit = TimeUnit.SECONDS)
    void playerResearchCampaignRunsWithMonthlySaveCheckpoints() throws IOException {
        int systems = Integer.getInteger("spaceconquest.asteroidPlaythrough.systems", 50);
        int days = Integer.getInteger("spaceconquest.asteroidPlaythrough.days", 365);
        int scientists = Integer.getInteger("spaceconquest.asteroidPlaythrough.scientists", 100);
        int checkpointDays = Math.max(1, Integer.getInteger(
                "spaceconquest.asteroidPlaythrough.checkpointDays", 30));
        double minimumPopulationRatio = Double.parseDouble(System.getProperty(
                "spaceconquest.asteroidPlaythrough.minimumPopulationRatio", "0.95"));
        String target = System.getProperty("spaceconquest.asteroidPlaythrough.target", "space_mining");
        boolean application = Boolean.getBoolean("spaceconquest.asteroidPlaythrough.application");
        boolean autonomousEmpire = Boolean.getBoolean("spaceconquest.asteroidPlaythrough.autonomousEmpire");
        boolean skipResearchSetup = Boolean.getBoolean("spaceconquest.asteroidPlaythrough.skipResearchSetup");
        List<ResearchGoal> researchPath = parseResearchPath(System.getProperty(
                "spaceconquest.asteroidPlaythrough.researchPath", ""));
        int researchLevel = Math.max(1, Integer.getInteger("spaceconquest.asteroidPlaythrough.researchLevel", 1));
        var saveManager = new SaveGameManager(Path.of(System.getProperty(
                "spaceconquest.asteroidPlaythrough.saveDirectory", "saves/asteroid_exploitation_playthrough_20261115")));
        String loadFile = System.getProperty("spaceconquest.asteroidPlaythrough.loadFile", "");
        SpaceConquestEngine engine = loadFile.isBlank()
                ? freshEngine(systems)
                : new SpaceConquestEngine(saveManager.load(Path.of(loadFile).toFile()));
        String configuredTaxRate = System.getProperty("spaceconquest.asteroidPlaythrough.taxRate", "");
        if (!configuredTaxRate.isBlank()) {
            double taxRate = Double.parseDouble(configuredTaxRate);
            var state = engine.getGameState();
            engine.applyGameState(state.withSystemEconomies(state.systemEconomies().stream()
                    .map(economy -> PLAYER_ID.equals(economy.empireId())
                            ? economy.withTaxRate(taxRate) : economy).toList()));
        }
        int campaignSystems = engine.getGameState().solarSystems().size();
        long initialPopulation = population(engine.getGameState().solarSystems());
        long minimumPopulation = initialPopulation;
        long initialOrbitalCrew = orbitalCrew(engine.getGameState().orbitalStations());
        var startTime = engine.getGameClock().getCampaignStartTime();
        if (!researchPath.isEmpty()) {
            target = researchPath.getFirst().targetId();
            application = researchPath.getFirst().application();
            if (researchPath.getFirst().generation() > 0) researchLevel = researchPath.getFirst().generation();
        }
        final String selectedTarget = target;
        final boolean selectedApplication = application;
        saveCheckpoint(saveManager, engine, "checkpoint_day_%05d".formatted(engine.getGameState().turn()), startTime);
        int staffingWaitDays = autonomousEmpire || skipResearchSetup || !loadFile.isBlank() ? 0
                : startResearch(engine, scientists, target, application, researchLevel);
        int nextGoal = 0;
        var commandQueue = new CommandQueue();
        var aiController = new EmpireAIController(PLAYER_ID, commandQueue);
        if (engine.getGameState().turn() > 0)
            saveCheckpoint(saveManager, engine, "checkpoint_day_%05d".formatted(engine.getGameState().turn()), startTime);

        for (int day = 1; day <= days; day++) {
            resupplyStartingOrbital(engine);
            deliverOrbitalConstructionCargo(engine);
            if (autonomousEmpire) {
                var beforeTick = engine.getGameState();
                aiController.onGameStateUpdate(beforeTick);
                engine.applyGameState(commandQueue.drainAndExecute(beforeTick));
            }
            long tickStartedNanos = System.nanoTime();
            engine.stepTurn();
            long tickElapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - tickStartedNanos);
            if (tickElapsedMillis >= 1000)
                System.out.printf("Headless tick %d completed in %d ms%n", engine.getGameState().turn(), tickElapsedMillis);
            long currentPopulation = population(engine.getGameState().solarSystems());
            minimumPopulation = Math.min(minimumPopulation, currentPopulation);
            boolean populationSafe = currentPopulation >= initialPopulation * minimumPopulationRatio;
            boolean orbitalCrewSafe = orbitalCrew(engine.getGameState().orbitalStations()) >= initialOrbitalCrew;
            if (!populationSafe || !orbitalCrewSafe)
                saveCheckpoint(saveManager, engine, "failure_day_%05d".formatted(engine.getGameState().turn()), startTime);
            assertTrue(populationSafe,
                    "campaign population fell below the configured floor on day " + engine.getGameState().turn()
                            + " (initial=" + initialPopulation + ", current=" + currentPopulation + ")");
            assertTrue(orbitalCrewSafe,
                    "the opening orbital crew should remain intact through scheduled resupply on day "
                            + engine.getGameState().turn() + " (crew="
                            + orbitalCrew(engine.getGameState().orbitalStations()) + ", cargo="
                            + engine.getGameState().orbitalStations().stream()
                            .filter(item -> item.ownerEntityId().equals(PLAYER_ID))
                            .map(OrbitalStation::storedCargoKg).toList() + ", subsistence="
                            + engine.getGameState().householdAccounts().stream()
                            .filter(account -> engine.getGameState().orbitalStations().stream()
                                    .anyMatch(station -> station.id().equals(account.bodyId())
                                            && station.ownerEntityId().equals(PLAYER_ID)))
                            .map(account -> account.wellbeing().subsistence()).toList() + ")");
            if (!autonomousEmpire && !researchPath.isEmpty())
                nextGoal = advanceResearchPath(engine, researchPath, nextGoal, scientists);
            if (!autonomousEmpire && !researchPath.isEmpty() && nextGoal == researchPath.size())
                progressAsteroidIndustry(engine);
            if (day % checkpointDays == 0 || day == days)
                saveCheckpoint(saveManager, engine, "checkpoint_day_%05d".formatted(engine.getGameState().turn()), startTime);
        }

        var state = engine.getGameState();
        if (!researchPath.isEmpty()) {
            assertEquals(researchPath.size(), nextGoal,
                    "the requested research path must complete before the asteroid-industry buildout can proceed");
        }
        assertEquals(campaignSystems, state.solarSystems().size());
        assertTrue(state.empires().stream().anyMatch(empire -> empire.id().equals(PLAYER_ID)));
        assertTrue(population(state.solarSystems()) > 0);
        ResearchProject project = state.researchProjects().stream()
                .filter(item -> item.empireId().equals(PLAYER_ID) && item.targetTechOrAppId().equals(selectedTarget)
                        && item.isApplication() == selectedApplication)
                .findFirst().orElse(null);
        if (!autonomousEmpire && !skipResearchSetup && researchPath.isEmpty()) {
            boolean selectedResearchCompleted = selectedApplication
                    ? state.developmentKnowledge().level(state, PLAYER_ID, selectedTarget) >= researchLevel
                    : state.empires().stream().filter(empire -> empire.id().equals(PLAYER_ID))
                            .anyMatch(empire -> empire.unlockedTechIds().contains(selectedTarget));
            assertTrue(project != null || selectedResearchCompleted,
                    "selected research should remain active or be recorded as completed");
        }
        System.out.printf("Asteroid playthrough: day=%d autonomousEmpire=%s staffingWaitDays=%d initialPopulation=%d "
                        + "minimumPopulation=%d population=%d "
                        + "orbitalCrew=%d researchProjects=%d completedResearchPath=%d/%d bases=%d stations=%d fleets=%d checkpoints=%s%n",
                state.turn(), autonomousEmpire, staffingWaitDays, initialPopulation, minimumPopulation,
                population(state.solarSystems()), orbitalCrew(state.orbitalStations()),
                state.researchProjects().size(), nextGoal, researchPath.size(),
                state.asteroidMiningBases().size(), state.orbitalStations().size(), state.fleets().size(),
                saveManager.getSaveDirectory().toAbsolutePath());
        printFiscalState(state);
        printPowerPlantReadiness(state);
        if (project != null) System.out.printf("Selected research: %s %.2f%% assigned=%d%n", target,
                project.getProgressPercentage(), project.assignedScientists());
        state.constructionProjects().stream().filter(item -> PLAYER_ID.equals(item.ownerEntityId()))
                .forEach(item -> System.out.printf("Construction project %s: %s module=%s progress=%.0f/%.0f "
                                + "completed=%s required=%s consumed=%s deficits=%s staged=%s treasury=%.2f%n", item.projectId(), item.targetStructureType(),
                        item.plannedModule() == null ? "" : item.plannedModule().type() + "/" + item.plannedModule().slotSize(),
                        item.accumulatedProgressTurns(), item.requiredProgressTurns(), item.isCompleted(),
                        item.requiredMaterialsKg(), item.consumedMaterialsKg(), constructionDeficits(item),
                        item.stagedMaterialsKg(), state.empires().stream().filter(empire -> PLAYER_ID.equals(empire.id()))
                                .mapToDouble(com.spaceconquest.engine.Empire::treasuryCredits).findFirst().orElse(-1.0)));
        state.orbitalStations().stream().filter(item -> PLAYER_ID.equals(item.ownerEntityId()))
                .forEach(item -> System.out.printf("Orbital station %s slots=%d used=%d modules=%s%n", item.id(),
                        item.totalSlots(), item.modules().stream().mapToInt(StationModule::slotSize).sum(),
                        item.modules().stream().map(module -> module.type() + "/" + module.slotSize()).toList()));
        String productionReadiness = state.industrialFacilities().stream()
                .filter(facility -> PLAYER_ID.equals(facility.ownerEntityId()))
                .filter(facility -> List.of("mining_outpost", "pig_iron_refining", "pyro_iron_smelting",
                        "alloy_steel", "steel_casting_rolling", "ship_structure_forming",
                        "machine_tool_manufacturing", "orbital_station_assembly",
                        "electronic_computers", "electronics",
                        "industrial_glass_manufacturing", "silicon_refining", "copper_ore_mining",
                        "copper_flotation", "copper_smelting", "copper_refining", "copper_scrap_refining",
                        "industrial_soil_cultivation", "food_processing")
                        .contains(facility.applicationId()))
                .map(facility -> {
                    var plan = com.spaceconquest.engine.industry.IndustryRecipeCatalog.planForFacility(state, facility);
                    var recipe = plan.recipe();
                    String inputs = recipe == null ? "" : recipe.inputsKg().keySet().stream().sorted()
                            .map(material -> {
                                var order = state.commercialHubs().stream()
                                        .filter(hub -> facility.planetId().equals(hub.entityId()))
                                        .findFirst().map(hub -> hub.activeOrders().get(material)).orElse(null);
                                return material + "=" + (order == null ? 0 : order.supplyKg());
                            }).toList().toString();
                    var account = state.industryAccounts().stream()
                            .filter(item -> facility.id().equals(item.facilityId())).findFirst().orElse(null);
                    String flows = account == null ? "" : ",produced=" + account.producedKg()
                            + ",stock=" + account.unsoldStockKg() + ",cash=" + account.operatingCashCredits()
                            + ",workers=" + account.paidWorkers() + ",inputCosts=" + account.inputCostsCredits()
                            + ",wages=" + account.wageCostsCredits() + ",powerCosts=" + account.powerCostsCredits()
                            + ",pending=" + account.pendingProduction() + ",farming=" + account.farmingState();
                    var decision = state.businessLedger().operatingDecisions().get(facility.id());
                    String operationDecision = decision == null ? "" : ",decision=" + decision.operate()
                            + "/" + decision.reason() + "/" + decision.requestedWorkers();
                    var readiness = com.spaceconquest.engine.industry.FacilityOperatingReadiness.inspect(
                            state, PLAYER_ID, facility.id());
                    var grid = state.powerGrids().stream().filter(value -> facility.planetId().equals(value.entityId()))
                            .findFirst().orElse(null);
                    String workPlan = "";
                    if ("electronic_computers".equals(facility.applicationId()) && recipe != null) {
                        var quote = com.spaceconquest.engine.industry.ProductionWork.quote(
                                state, facility, account == null ? 0 : account.paidWorkers(), plan);
                        var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
                        var materialPlan = com.spaceconquest.engine.industry.MaterialGradePolicy.planMarketInputs(
                                recipe.inputsKg(), quote.batchesPerDay(),
                                com.spaceconquest.engine.industry.MaterialGradePolicy.marketStock(hub),
                                com.spaceconquest.engine.industry.MaterialGradePolicy.catalog());
                        workPlan = ",work=" + quote.batchesPerDay() + " batches/" + quote.energyKwh()
                                + " kWh,requestedKw=" + com.spaceconquest.engine.industry.ProductionWork
                                .requestedKw(state, facility, account == null ? 0 : account.paidWorkers(), plan)
                                + ",catalogRecipe=" + (com.spaceconquest.engine.industry.IndustryRecipeCatalog
                                .find(facility.applicationId()) != null) + ",orderBacked="
                                + com.spaceconquest.engine.industry.FactoryStaffing
                                .replenishmentBatches(state, facility, recipe, hub) + ",inputPlan="
                                + materialPlan.batches() + "/" + materialPlan.costCredits()
                                + ",outputCapacity=" + com.spaceconquest.engine.industry.FactoryOutputStorage
                                .maximumBatches(state, facility, recipe);
                    }
                    String operationResources = ",reserve=" + readiness.status() + "/daily="
                            + readiness.dailyCostCredits() + "/target=" + readiness.targetCashCredits()
                            + ",grid=" + (grid == null ? "missing" : grid.totalGenerationKw() + "/"
                            + grid.totalDemandKw() + "/brownout=" + grid.isDeficitBrownoutActive()) + workPlan;
                    if ("copper_flotation".equals(facility.applicationId()))
                        operationResources += ",constraints=" + com.spaceconquest.engine.economy.ProductionConstraints
                                .inspect(state, facility, com.spaceconquest.engine.industry.GridSupplyPricing.forecast(state));
                    String outputOrders = recipe == null ? "" : recipe.outputsKg().keySet().stream().sorted()
                            .map(material -> {
                                var order = state.commercialHubs().stream()
                                        .filter(hub -> facility.planetId().equals(hub.entityId()))
                                        .findFirst().map(hub -> hub.activeOrders().get(material)).orElse(null);
                                return material + "=" + (order == null ? "missing" : "supply=" + order.supplyKg()
                                        + "/demand=" + order.demandKg());
                            }).toList().toString();
                    return facility.applicationId() + ":" + readiness.status() + inputs + flows
                            + ",outputs=" + outputOrders + operationDecision + operationResources;
                })
                .distinct().sorted().toList().toString();
        if (!productionReadiness.equals("[]"))
            System.out.println("Orbital construction supplier readiness: " + productionReadiness);
    }

    private void printFiscalState(com.spaceconquest.engine.GameState state) {
        double treasury = state.empires().stream().filter(empire -> PLAYER_ID.equals(empire.id()))
                .mapToDouble(com.spaceconquest.engine.Empire::treasuryCredits).findFirst().orElse(0);
        for (var economy : state.systemEconomies().stream().filter(item -> PLAYER_ID.equals(item.empireId())).toList()) {
            var sheets = state.planetaryBalanceSheets().stream()
                    .filter(sheet -> economy.systemId().equals(sheet.systemId())
                            && PLAYER_ID.equals(sheet.empireId())).toList();
            var households = state.householdAccounts().stream()
                    .filter(account -> economy.systemId().equals(account.systemId())
                            && PLAYER_ID.equals(account.empireId())).toList();
            double budget = economy.budgetAtPopulation(
                    com.spaceconquest.engine.economy.SystemEconomyPopulation.count(state, economy.systemId()));
            System.out.printf("Fiscal state %s: budget=%.0f revenue=%.0f tax=%.0f expenditure=%.0f "
                            + "publicFunding=%.0f localDebt=%.0f treasury=%.0f%n", economy.systemId(), budget,
                    sheets.stream().mapToDouble(com.spaceconquest.engine.economy.PlanetaryBalanceSheet::totalRevenueCredits).sum(),
                    sheets.stream().mapToDouble(com.spaceconquest.engine.economy.PlanetaryBalanceSheet::incomeTaxRevenue).sum(),
                    sheets.stream().mapToDouble(com.spaceconquest.engine.economy.PlanetaryBalanceSheet::totalExpenditureCredits).sum(),
                    sheets.stream().mapToDouble(com.spaceconquest.engine.economy.PlanetaryBalanceSheet::publicSectorFundingCredits).sum(),
                    sheets.stream().mapToDouble(com.spaceconquest.engine.economy.PlanetaryBalanceSheet::outstandingDebtCredits).sum(),
                    treasury);
            System.out.printf("Household fiscal base %s: population=%d workingAge=%d employed=%d "
                            + "grossWages=%.0f householdTax=%.0f welfare=%.0f marketSpending=%.0f%n",
                    economy.systemId(), households.stream().mapToLong(com.spaceconquest.engine.economy.HouseholdAccount::headcount).sum(),
                    households.stream().mapToLong(account -> account.employment().workingAge()).sum(),
                    households.stream().mapToLong(account -> account.employment().publicWorkers()
                            + account.employment().industryWorkers()).sum(),
                    households.stream().mapToDouble(com.spaceconquest.engine.economy.HouseholdAccount::wageIncomeCredits).sum(),
                    households.stream().mapToDouble(com.spaceconquest.engine.economy.HouseholdAccount::incomeTaxPaidCredits).sum(),
                    households.stream().mapToDouble(com.spaceconquest.engine.economy.HouseholdAccount::welfareIncomeCredits).sum(),
                    households.stream().mapToDouble(com.spaceconquest.engine.economy.HouseholdAccount::marketSpendingCredits).sum());
        }
    }

    private SpaceConquestEngine freshEngine(int systems) throws IOException {
        GameStartScenario scenario = GameStartScenario.PRE_SPACE_FLIGHT;
        return new SpaceConquestEngine(scenario, systems, 0);
    }

    private int startResearch(SpaceConquestEngine engine, int requestedScientists,
                              String target, boolean application, int researchLevel) {
        var empire = engine.getGameState().empires().stream().filter(item -> item.id().equals(PLAYER_ID)).findFirst().orElseThrow();
        int waitedDays = 0;
        long capacity = ResearchWorkforce.capacity(engine.getGameState(), empire);
        while (capacity == 0 && waitedDays < 30) {
            engine.stepTurn();
            waitedDays++;
            capacity = ResearchWorkforce.capacity(engine.getGameState(), empire);
        }
        assertTrue(capacity > 0, "The opening economy should fund scientists within 30 daily updates");
        int assigned = Math.toIntExact(Math.min(requestedScientists, capacity));
        var generation = application
                ? new com.spaceconquest.engine.technology.ResearchGeneration(researchLevel, false) : null;
        var command = new StartResearchCommand(PLAYER_ID, target, application, assigned, null, generation);
        var state = engine.getGameState();
        assertTrue(command.validate(state), "The selected research should accept only available paid scientists");
        engine.applyGameState(command.apply(state));
        assertTrue(engine.getGameState().researchProjects().stream().anyMatch(project ->
                project.empireId().equals(PLAYER_ID) && project.targetTechOrAppId().equals(target)
                        && project.isApplication() == application
                        && project.assignedScientists() == assigned));
        return waitedDays;
    }

    private void resupplyStartingOrbital(SpaceConquestEngine engine) throws IOException {
        var initialState = engine.getGameState();
        OrbitalStation station = initialState.orbitalStations().stream()
                .filter(item -> item.ownerEntityId().equals(PLAYER_ID)).findFirst().orElse(null);
        if (station == null || station.populations().isEmpty()) return;
        long crew = orbitalCrew(List.of(station));
        if (crew <= 0) return;
        String raceId = station.populations().getFirst().raceId();
        Race race = DataModelLoader.loadRaces().stream()
                .filter(item -> item.id().equals(raceId)).findFirst().orElse(null);
        if (race == null) return;
        var dailyNeeds = new java.util.HashMap<>(new PopulationProcessor()
                .calculateDailyMarketRequirements(crew, race, "none", true));
        station.modules().stream().filter(module -> module.resourceRecovery() != null)
                .flatMap(module -> module.resourceRecovery().cabinAtmosphereLeakageKgPerThousandResidentsPerDay()
                        .entrySet().stream()).forEach(entry -> dailyNeeds.merge(entry.getKey(),
                entry.getValue() * crew / 1000.0, Double::sum));
        int reserveDays = StartingOrbitalAssets.load().stations().get(GameStartScenario.PRE_SPACE_FLIGHT).provisionsDays();
        String stationId = station.id();
        Fleet initialFleet = initialState.fleets().stream().filter(item -> item.ownerEntityId().equals(PLAYER_ID)
                && item.ships().stream().anyMatch(candidate -> isResupplyShip(initialState, candidate))).findFirst().orElse(null);
        if (initialFleet == null || !initialFleet.location().stationaryAt(
                com.spaceconquest.engine.ship.FleetLocation.Site.docked(stationId))) return;
        String fleetId = initialFleet.id();
        ShipInstance initialShip = initialFleet.ships().stream()
                .filter(item -> isResupplyShip(initialState, item)).findFirst().orElse(null);
        if (initialShip == null) return;
        String shipId = initialShip.id();
        for (var need : dailyNeeds.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            var state = engine.getGameState();
            station = station(state, stationId);
            Fleet fleet = fleet(state, fleetId);
            ShipInstance ship = ship(fleet, shipId);
            if (station == null || ship == null) return;
            double reserve = need.getValue() * reserveDays;
            double deficit = Math.max(0, reserve - station.storedCargoKg().getOrDefault(need.getKey(), 0.0));
            double carried = ship.storedCargoKg().getOrDefault(need.getKey(), 0.0);
            double transfer = Math.min(deficit, Math.min(carried, station.remainingCargoCapacityKg()));
            if (transfer <= 1e-6) continue;
            var unload = new UnloadShipToOrbitalStationCommand(PLAYER_ID, ship.id(), station.id(), need.getKey(), transfer);
            assertTrue(unload.validate(state), "opening orbital must accept crew provision " + need.getKey());
            engine.applyGameState(unload.apply(state));
        }
        var state = engine.getGameState();
        Fleet fleet = fleet(state, fleetId);
        ShipInstance ship = ship(fleet, shipId);
        OrbitalStation currentStation = station(state, stationId);
        if (ship == null || currentStation == null) return;
        double free = com.spaceconquest.engine.ship.ShipPayloadCapacity.remainingKg(design(state, ship), ship);
        var resupplyManifest = new java.util.TreeMap<String, Double>();
        dailyNeeds.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(need -> {
            double reserve = need.getValue() * reserveDays;
            double deficit = Math.max(0, reserve - ship.storedCargoKg().getOrDefault(need.getKey(), 0.0));
            if (deficit > 1e-6) resupplyManifest.put(need.getKey(), deficit);
        });
        var packedResupply = packManifest(resupplyManifest, free);
        if (Boolean.getBoolean("spaceconquest.asteroidPlaythrough.diagnostics"))
            System.out.printf("Orbital resupply day=%d needs=%s stationFood=%.3f shipFood=%.3f freeKg=%.1f source=%s marketFood=%s manifest=%s%n",
                    state.turn(), dailyNeeds, currentStation.storedCargoKg().getOrDefault("food_matrix", 0.0),
                    ship.storedCargoKg().getOrDefault("food_matrix", 0.0), free, marketSourceIdForBody(state,
                            currentStation.planetOrbitId()), state.commercialHubs().stream()
                            .filter(hub -> hub.entityId().equals(currentStation.planetOrbitId()))
                            .map(hub -> hub.activeOrders().get("food_matrix")).findFirst().orElse(null), packedResupply);
        if (!packedResupply.isEmpty()) {
            String sourceId = marketSourceIdForBody(state, currentStation.planetOrbitId());
            var load = largestValidManifest(state, ship.id(), sourceId, packedResupply);
            if (load != null) {
                if (Boolean.getBoolean("spaceconquest.asteroidPlaythrough.diagnostics"))
                    System.out.printf("Orbital resupply load valid=%s manifest=%s%n", load.validate(state), load.requestedKg());
                assertTrue(load.validate(state), "one launch should carry the mixed orbital resupply manifest");
                engine.applyGameState(load.apply(state));
            } else if (Boolean.getBoolean("spaceconquest.asteroidPlaythrough.diagnostics"))
                System.out.println("Orbital resupply load rejected by all candidate cargo manifests");
        }
    }

    private void progressAsteroidIndustry(SpaceConquestEngine engine) {
        var state = engine.getGameState();
        OrbitalStation shipyard = state.orbitalStations().stream()
                .filter(item -> PLAYER_ID.equals(item.ownerEntityId()))
                .filter(item -> item.hasModuleType(StationModule.TYPE_SHIPYARD_GRID)).findFirst().orElse(null);
        if (shipyard == null) shipyard = state.orbitalStations().stream()
                .filter(item -> PLAYER_ID.equals(item.ownerEntityId())).findFirst().orElse(null);
        if (shipyard == null || !stationSupportApplicationsResearched(state)) return;
        String stationId = shipyard.id();
        if (state.constructionProjects().stream().anyMatch(project -> stationId.equals(project.targetStationId()))) return;
        if (!ensureOrbitalConstructorFactory(engine, shipyard)) return;
        int requiredSlots = plannedOrbitalStationSlots(shipyard);
        int expansionSlots = Math.max(0, requiredSlots - shipyard.totalSlots());
        if (expansionSlots > 0) {
            var expansion = new ExpandOrbitalStationFrameCommand(shipyard.id(), expansionSlots);
            assertTrue(expansion.validate(state), "researched station structure should accept the required frame expansion");
            engine.applyGameState(expansion.apply(state));
            System.out.printf("Queued %d-slot expansion for the research and ship-production orbital; material bill=%s%n",
                    expansionSlots, expansion.materialQuote(state));
            return;
        }
        for (var target : ASTEROID_STATION_MODULES) {
            if (stageTemplateCount(engine, shipyard, target.templateId(), target.count())) return;
        }
        if (!shipyard.hasModuleType(StationModule.TYPE_SHIPYARD_GRID)
                && state.developmentKnowledge().level(state, PLAYER_ID, "orbital_drydocks") >= 1) {
            stageYardModule(engine, shipyard);
            return;
        }
        var updatedState = engine.getGameState();
        var updatedStation = station(updatedState, shipyard.id());
        if (updatedStation == null || !updatedStation.hasModuleType(StationModule.TYPE_COMMERCE)
                || !updatedStation.hasModuleType(StationModule.TYPE_CIVILIAN_HANGAR)
                || !hasOrbitalProductionSupport(updatedStation)
                || updatedState.constructionProjects().stream().anyMatch(project ->
                updatedStation.id().equals(project.targetStationId()))) return;
        buildMiningShip(engine, updatedStation);
    }

    private boolean stationSupportApplicationsResearched(com.spaceconquest.engine.GameState state) {
        return List.of("space_stations", "orbital_station_assembly", "hydroponic_growth_arrays",
                        "solar_panel_manufacturing").stream()
                .allMatch(application -> state.developmentKnowledge().level(state, PLAYER_ID, application) >= 1);
    }

    private int plannedOrbitalStationSlots(OrbitalStation station) {
        int installed = station.modules().stream().mapToInt(StationModule::slotSize).sum();
        int required = installed;
        for (var target : ASTEROID_STATION_MODULES) {
            var template = ShipyardTechnology.stationModuleTemplate(target.templateId());
            if (template == null) continue;
            long count = station.modules().stream().filter(module ->
                    template.module().type().equalsIgnoreCase(module.type())).count();
            required += Math.max(0, target.count() - Math.toIntExact(count)) * template.module().slotSize();
        }
        if (!station.hasModuleType(StationModule.TYPE_SHIPYARD_GRID))
            required += ShipyardTechnology.yard(StationModule.TYPE_SHIPYARD_GRID).slots();
        return required;
    }

    private boolean stageTemplateCount(SpaceConquestEngine engine, OrbitalStation station,
                                       String templateId, int requiredCount) {
        var template = ShipyardTechnology.stationModuleTemplate(templateId);
        if (template == null) return false;
        long installed = station.modules().stream().filter(module ->
                template.module().type().equalsIgnoreCase(module.type())).count();
        if (installed >= requiredCount) return false;
        var command = AddStationModuleCommand.fromTemplate(station.id(), templateId);
        var state = engine.getGameState();
        assertTrue(command.validate(state), "researched orbital support module should be buildable: " + templateId);
        engine.applyGameState(command.apply(state));
        return true;
    }

    private boolean hasOrbitalProductionSupport(OrbitalStation station) {
        long habitation = station.modules().stream().filter(module ->
                StationModule.TYPE_HABITATION.equalsIgnoreCase(module.type()))
                .mapToLong(StationModule::habitationCapacityResidents).sum();
        long lifeSupport = station.modules().stream().filter(module ->
                StationModule.TYPE_LIFE_SUPPORT.equalsIgnoreCase(module.type()))
                .mapToLong(StationModule::habitationSupportCapacity).sum();
        double food = station.modules().stream().mapToDouble(StationModule::foodProductionCapacityKgPerDay).sum();
        double solar = station.modules().stream().filter(module ->
                StationModule.TYPE_SOLAR_ARRAY.equalsIgnoreCase(module.type()))
                .mapToDouble(StationModule::effectivePowerOutputKw).sum();
        return habitation >= 600 && lifeSupport >= 600 && food >= 90 && solar >= 1000
                && station.hasModuleType(StationModule.TYPE_CIVILIAN_HANGAR);
    }

    private record StationModuleTarget(String templateId, int count) { }

    private boolean ensureOrbitalConstructorFactory(SpaceConquestEngine engine, OrbitalStation source) {
        var state = engine.getGameState();
        var factory = state.industrialFacilities().stream().filter(facility ->
                PLAYER_ID.equals(facility.ownerEntityId())
                        && source.planetOrbitId().equals(facility.planetId())
                        && "orbital_station_assembly".equals(facility.applicationId())).findFirst().orElse(null);
        if (factory != null) return state.expansionProjects().stream()
                .noneMatch(project -> factory.id().equals(project.facilityId()));
        var buildFactory = new BuildDevelopedFactoryCommand(PLAYER_ID, source.planetOrbitId(),
                "orbital_station_assembly", 1, 1, null);
        var quote = buildFactory.quote(state);
        if (!buildFactory.validate(state)) {
            String blocker = quote.blocker().isBlank() ? quote.blockerData().toString() : quote.blocker();
            String key = "orbital_station_assembly_factory/" + blocker;
            if (reportedBlockedMaterialLoads.add(key))
                System.out.printf("Orbital assembly factory blocked at day %d: %s; materials=%s%n",
                        state.turn(), blocker, quote.materialsKg());
            return false;
        }
        engine.applyGameState(buildFactory.apply(state));
        System.out.printf("Queued planetary orbital-assembly factory; materials=%s%n", quote.materialsKg());
        return false;
    }

    private void deliverOrbitalConstructionCargo(SpaceConquestEngine engine) {
        final var initialState = engine.getGameState();
        var project = initialState.constructionProjects().stream()
                .filter(item -> PLAYER_ID.equals(item.ownerEntityId()) && !item.isCompleted())
                .filter(item -> item.targetStationId() != null)
                .findFirst().orElse(null);
        if (project == null) return;
        OrbitalStation station = station(initialState, project.targetStationId());
        if (station == null) return;
        String initialStationId = station.id();
        Fleet freightFleet = initialState.fleets().stream().filter(item -> PLAYER_ID.equals(item.ownerEntityId()))
                .filter(item -> item.ships().stream().anyMatch(ship -> isResupplyShip(initialState, ship)))
                .filter(item -> item.location().stationaryAt(
                        com.spaceconquest.engine.ship.FleetLocation.Site.docked(initialStationId)))
                .findFirst().orElse(null);
        if (freightFleet == null) return;
        ShipInstance carrier = freightFleet.ships().stream().filter(ship -> isResupplyShip(initialState, ship))
                .findFirst().orElse(null);
        if (carrier == null) return;
        String projectId = project.projectId();
        String carrierId = carrier.id();
        unloadConstructionCargo(engine, carrierId, projectId);
        var state = engine.getGameState();
        project = state.constructionProjects().stream().filter(item -> projectId.equals(item.projectId()))
                .findFirst().orElse(null);
        if (project == null) return;
        station = station(state, project.targetStationId());
        freightFleet = state.fleets().stream().filter(item -> item.ships().stream()
                .anyMatch(ship -> carrierId.equals(ship.id()))).findFirst().orElse(null);
        carrier = ship(freightFleet, carrierId);
        if (station == null || carrier == null) return;
        var design = design(state, carrier);
        double freePayload = com.spaceconquest.engine.ship.ShipPayloadCapacity.remainingKg(design, carrier);
        if (freePayload <= 1e-6) return;
        var outstanding = new java.util.TreeMap<String, Double>();
        final var activeProject = project;
        final var activeCarrier = carrier;
        activeProject.requiredMaterialsKg().forEach((material, required) -> {
            double alreadyCarried = activeCarrier.storedCargoKg().getOrDefault(material, 0.0);
            double staged = com.spaceconquest.engine.industry.MaterialGradePolicy.qualifyingMaterialIds(
                    material, com.spaceconquest.engine.industry.MaterialGradePolicy.catalog()).stream()
                    .mapToDouble(id -> activeProject.stagedMaterialsKg().getOrDefault(id, 0.0)).sum();
            double missing = required - activeProject.consumedMaterialsKg().getOrDefault(material, 0.0)
                    - staged - alreadyCarried;
            if (missing > 1e-6) outstanding.put(material, missing);
        });
        boolean constructionPackageNeeded = activeProject.requiredMaterialsKg().containsKey(
                "mod_orbital_construction_module")
                && activeProject.requiredMaterialsKg().get("mod_orbital_construction_module")
                - activeProject.consumedMaterialsKg().getOrDefault("mod_orbital_construction_module", 0.0) > 1e-5;
        if (constructionPackageNeeded) {
            outstanding.keySet().removeIf(material -> !"mod_orbital_construction_module".equals(material));
        }
        var manifest = packManifest(outstanding, freePayload);
        if (manifest.isEmpty()) return;
        String sourceId = marketSourceIdForBody(state, station.planetOrbitId());
        var command = largestValidManifest(state, carrier.id(), sourceId, manifest);
        if (command == null || command.requestedKg().isEmpty()) return;
        engine.applyGameState(command.apply(state));
        double launchedKg = command.requestedKg().values().stream().mapToDouble(Double::doubleValue).sum();
        System.out.printf("Launched %.1f kg mixed construction manifest %s on day %d%n",
                launchedKg, command.requestedKg(), state.turn());
    }

    private void unloadConstructionCargo(SpaceConquestEngine engine, String shipId, String projectId) {
        var arrivingCargo = engine.getGameState().fleets().stream().flatMap(fleet -> fleet.ships().stream())
                .filter(ship -> shipId.equals(ship.id())).findFirst()
                .map(ship -> ship.storedCargoKg().keySet().stream().sorted().toList()).orElse(List.of());
        for (String materialId : arrivingCargo) {
            var state = engine.getGameState();
            var project = state.constructionProjects().stream()
                    .filter(item -> projectId.equals(item.projectId())).findFirst().orElse(null);
            Fleet fleet = state.fleets().stream().filter(item -> item.ships().stream()
                    .anyMatch(ship -> shipId.equals(ship.id()))).findFirst().orElse(null);
            ShipInstance ship = ship(fleet, shipId);
            if (project == null || ship == null) return;
            boolean needed = project.requiredMaterialsKg().keySet().stream().anyMatch(required ->
                    com.spaceconquest.engine.industry.MaterialGradePolicy.qualifyingMaterialIds(required,
                            com.spaceconquest.engine.industry.MaterialGradePolicy.catalog())
                            .contains(materialId));
            if (!needed) continue;
            double quantity = largestValidUnload(state, shipId, projectId, materialId,
                    ship.storedCargoKg().getOrDefault(materialId, 0.0));
            if (quantity <= 1e-6) continue;
            var unload = new com.spaceconquest.control.command.UnloadShipToConstructionProjectCommand(
                    PLAYER_ID, shipId, projectId, materialId, quantity);
            assertTrue(unload.validate(state), "docked construction freight should accept " + materialId);
            engine.applyGameState(unload.apply(state));
            System.out.printf("Delivered %.1f kg of %s to orbital construction on day %d%n",
                    quantity, materialId, state.turn());
        }
    }

    private double largestValidUnload(com.spaceconquest.engine.GameState state, String shipId, String projectId,
                                      String materialId, double maximumKg) {
        double low = 0.0;
        double high = maximumKg;
        for (int attempt = 0; attempt < 48; attempt++) {
            double candidate = (low + high) / 2.0;
            var command = new com.spaceconquest.control.command.UnloadShipToConstructionProjectCommand(
                    PLAYER_ID, shipId, projectId, materialId, candidate);
            if (command.validate(state)) low = candidate; else high = candidate;
        }
        return low;
    }

    private Map<String, Double> packManifest(Map<String, Double> needs, double capacityKg) {
        var remaining = new java.util.TreeMap<String, Double>();
        needs.forEach((material, quantity) -> {
            if (quantity != null && Double.isFinite(quantity) && quantity > 1e-6)
                remaining.put(material, quantity);
        });
        var packed = new java.util.TreeMap<String, Double>();
        double capacity = Math.max(0.0, capacityKg);
        while (capacity > 1e-6 && !remaining.isEmpty()) {
            double totalNeed = remaining.values().stream().mapToDouble(Double::doubleValue).sum();
            double roundCapacity = capacity;
            var round = new java.util.TreeMap<String, Double>();
            remaining.forEach((material, need) -> {
                double share = Math.min(need, roundCapacity * need / totalNeed);
                if (share > 1e-6) round.put(material, share);
            });
            if (round.isEmpty()) break;
            double packedThisRound = round.values().stream().mapToDouble(Double::doubleValue).sum();
            round.forEach((material, quantity) -> {
                packed.merge(material, quantity, Double::sum);
                double left = remaining.get(material) - quantity;
                if (left <= 1e-6) remaining.remove(material); else remaining.put(material, left);
            });
            capacity -= packedThisRound;
        }
        return Map.copyOf(packed);
    }

    private LoadOrbitalCargoManifestCommand largestValidManifest(
            com.spaceconquest.engine.GameState state, String shipId, String sourceId,
            Map<String, Double> requestedKg) {
        double requestedCapacity = requestedKg.values().stream().mapToDouble(Double::doubleValue).sum();
        if (requestedCapacity <= 1e-6) return null;
        var individuallyAvailable = new java.util.TreeMap<String, Double>();
        requestedKg.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            double available = largestValidAddition(state, shipId, sourceId, Map.of(), entry.getKey(),
                    entry.getValue());
            if (Boolean.getBoolean("spaceconquest.asteroidPlaythrough.diagnostics"))
                System.out.printf("Resupply candidate %s requested=%.3f available=%.3f linked=%s source=%s%n",
                        entry.getKey(), entry.getValue(), available,
                        com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId), sourceId);
            if (available > 1e-6) individuallyAvailable.put(entry.getKey(), available);
        });
        if (individuallyAvailable.isEmpty()) return null;
        var packed = packManifest(individuallyAvailable, requestedCapacity);
        var full = new LoadOrbitalCargoManifestCommand(shipId, sourceId, packed);
        if (full.validate(state)) return full;
        var accepted = new java.util.TreeMap<String, Double>();
        for (var entry : packed.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            double quantity = largestValidAddition(state, shipId, sourceId, accepted,
                    entry.getKey(), entry.getValue());
            if (quantity > 1e-6) accepted.put(entry.getKey(), quantity);
        }
        if (accepted.isEmpty()) return null;
        var result = new LoadOrbitalCargoManifestCommand(shipId, sourceId, accepted);
        return result.validate(state) ? result : null;
    }

    private double largestValidAddition(com.spaceconquest.engine.GameState state, String shipId,
                                        String sourceId, Map<String, Double> existing,
                                        String materialId, double maximumKg) {
        double low = 0.0;
        double high = maximumKg;
        for (int attempt = 0; attempt < 40; attempt++) {
            double quantity = (low + high) / 2.0;
            var manifest = new java.util.TreeMap<>(existing);
            manifest.put(materialId, quantity);
            if (new LoadOrbitalCargoManifestCommand(shipId, sourceId, manifest).validate(state)) low = quantity;
            else high = quantity;
        }
        if (Boolean.getBoolean("spaceconquest.asteroidPlaythrough.diagnostics")) {
            var manifest = new java.util.TreeMap<>(existing);
            manifest.put(materialId, maximumKg);
            var candidateFleet = state.fleets().stream().filter(fleet -> fleet.ships().stream()
                    .anyMatch(candidate -> shipId.equals(candidate.id()))).findFirst().orElseThrow();
            var candidateShip = ship(candidateFleet, shipId);
            var purchase = com.spaceconquest.engine.industry.ConstructionMaterials.buyUpToAtHub(
                    state, sourceId, PLAYER_ID, manifest,
                    com.spaceconquest.engine.ship.ShipPayloadCapacity.remainingKg(
                            design(state, candidateShip), candidateShip), null);
            String bodyId = state.commercialHubs().stream().filter(hub -> hub.id().equals(sourceId))
                    .map(com.spaceconquest.engine.CommercialHub::entityId).findFirst().orElse(sourceId);
            var launch = com.spaceconquest.engine.logistics.LaunchService.choose(purchase.state(), bodyId,
                    PLAYER_ID, purchase.totalKg(), false, false, 0.0);
            System.out.printf("Resupply validation detail %s: qty=%.3f purchased=%s launch=%s%n",
                    materialId, maximumKg, purchase.acquiredKg(), launch);
        }
        return low;
    }

    private String marketSourceIdForBody(com.spaceconquest.engine.GameState state, String bodyId) {
        return state.commercialHubs().stream().filter(hub -> bodyId.equals(hub.entityId()))
                .sorted(java.util.Comparator.comparing(com.spaceconquest.engine.CommercialHub::id))
                .map(com.spaceconquest.engine.CommercialHub::id).findFirst().orElse(bodyId);
    }

    private void stageYardModule(SpaceConquestEngine engine, OrbitalStation station) {
        var state = engine.getGameState();
        if (station.hasModuleType(StationModule.TYPE_SHIPYARD_GRID)) return;
        var yard = ShipyardTechnology.yard(StationModule.TYPE_SHIPYARD_GRID);
        assertNotNull(yard, "orbital_drydocks should define the starter orbital shipyard");
        var command = new AddStationModuleCommand(station.id(), yard.moduleName(), StationModule.TYPE_SHIPYARD_GRID,
                yard.slots(), yard.dryMassKg(), yard.powerDrawKw(), 0, yard.professionId(), yard.workers());
        assertTrue(command.validate(state), "the larger orbital should accept the researched shipyard module");
        engine.applyGameState(command.apply(state));
    }

    private void buildMiningShip(SpaceConquestEngine engine, OrbitalStation shipyard) {
        var state = engine.getGameState();
        var currentState = state;
        String designId = "asteroid_mining_ship_terran_confederation";
        boolean alreadyOrdered = currentState.shipConstructionOrders().stream().anyMatch(order ->
                designId.equals(order.designId()) || currentState.shipDesigns().stream()
                        .anyMatch(design -> order.designId().equals(design.id())
                                && "Asteroid mining ship".equals(design.name())));
        boolean alreadyBuilt = currentState.fleets().stream().flatMap(item -> item.ships().stream())
                .anyMatch(ship -> designId.equals(ship.designId()) || currentState.shipDesigns().stream()
                        .anyMatch(design -> ship.designId().equals(design.id())
                                && "Asteroid mining ship".equals(design.name())));
        if (alreadyOrdered || alreadyBuilt) return;
        if (state.shipDesigns().stream().noneMatch(item -> designId.equals(item.id()))) {
            String driveId = "mod_chemical_rocket";
            var moduleIds = new java.util.ArrayList<>(ShipComponentCatalog.workbenchModules(
                    driveId, false, ShipComponentCatalog.SOLAR_ARRAY_ID));
            moduleIds.add("mod_ship_mining_array");
            var specification = new ShipDesignSpecification(designId, "Asteroid mining ship", PLAYER_ID,
                    ShipRole.GENERAL_PURPOSE, HullTechnology.baselineStructuralMaterialId(), moduleIds,
                    com.spaceconquest.engine.ArmorRating.defaultMaterialId(), 0, 30, List.of());
            var designCommand = new DesignShipCommand(specification);
            assertTrue(designCommand.validate(state), "researched rocket and mining components should form a valid ship: "
                    + com.spaceconquest.engine.ship.ShipBlueprintFactory.evaluate(state, specification).errors());
            engine.applyGameState(designCommand.apply(state));
            state = engine.getGameState();
        }
        var build = new QueueShipBuildCommand(PLAYER_ID, designId, shipyard.systemId());
        if (!build.validate(state)) return;
        engine.applyGameState(build.apply(state));
        System.out.printf("Queued asteroid mining ship at %s%n", shipyard.name());
    }

    private boolean isResupplyShip(com.spaceconquest.engine.GameState state, ShipInstance ship) {
        return state.shipDesigns().stream().filter(design -> design.id().equals(ship.designId()))
                .anyMatch(design -> design.name().toLowerCase(java.util.Locale.ROOT).contains("cargo spacecraft"));
    }

    private OrbitalStation station(com.spaceconquest.engine.GameState state, String id) {
        return state.orbitalStations().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }

    private Fleet fleet(com.spaceconquest.engine.GameState state, String id) {
        return state.fleets().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }

    private ShipInstance ship(Fleet fleet, String id) {
        return fleet == null ? null : fleet.ships().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }

    private com.spaceconquest.engine.ship.ShipDesign design(com.spaceconquest.engine.GameState state, ShipInstance ship) {
        return state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
    }

    private long orbitalCrew(List<OrbitalStation> stations) {
        return stations.stream().flatMap(station -> station.populations().stream())
                .mapToLong(Population::totalCount).sum();
    }

    private List<ResearchGoal> parseResearchPath(String configuredPath) {
        if (configuredPath == null || configuredPath.isBlank()) return List.of();
        return java.util.Arrays.stream(configuredPath.split(","))
                .map(String::trim).filter(value -> !value.isBlank()).map(value -> {
                    boolean application = value.startsWith("app:");
                    String target = application ? value.substring(4) : value;
                    int generation = 0;
                    int separator = target.lastIndexOf('@');
                    if (separator > 0) {
                        generation = Integer.parseInt(target.substring(separator + 1));
                        target = target.substring(0, separator);
                    }
                    return new ResearchGoal(target, application, generation);
                }).toList();
    }

    private int advanceResearchPath(SpaceConquestEngine engine, List<ResearchGoal> path,
                                    int nextGoal, int requestedScientists) {
        while (nextGoal < path.size()) {
            var goal = path.get(nextGoal);
            var state = engine.getGameState();
            var empire = state.empires().stream().filter(item -> item.id().equals(PLAYER_ID)).findFirst().orElseThrow();
            boolean completed = goal.application()
                    ? state.developmentKnowledge().level(state, PLAYER_ID, goal.targetId())
                    >= Math.max(1, goal.generation())
                    : empire.unlockedTechIds().contains(goal.targetId());
            if (completed) {
                nextGoal++;
                continue;
            }
            boolean active = state.researchProjects().stream().anyMatch(project ->
                    PLAYER_ID.equals(project.empireId()) && goal.targetId().equals(project.targetTechOrAppId()));
            if (active) break;
            long capacity = ResearchWorkforce.capacity(state, empire);
            if (capacity <= 0) break;
            int assigned = Math.toIntExact(Math.min(requestedScientists, capacity));
            var generation = goal.generation() > 0
                    ? new com.spaceconquest.engine.technology.ResearchGeneration(goal.generation(), false) : null;
            var command = new StartResearchCommand(PLAYER_ID, goal.targetId(), goal.application(), assigned, null, generation);
            if (!command.validate(state)) {
                if (Boolean.getBoolean("spaceconquest.asteroidPlaythrough.diagnostics"))
                    System.out.printf("Research path blocked: %s application=%s generation=%d capacity=%d unlocked=%s electronics=%d computers=%d%n",
                            goal.targetId(), goal.application(), goal.generation(), capacity,
                            empire.unlockedTechIds().contains(goal.targetId()),
                            state.developmentKnowledge().level(state, PLAYER_ID, "electronics"),
                            state.developmentKnowledge().level(state, PLAYER_ID, "electronic_computers"));
                break;
            }
            engine.applyGameState(command.apply(state));
            break;
        }
        return nextGoal;
    }

    private record ResearchGoal(String targetId, boolean application, int generation) { }

    private Map<String, Double> constructionDeficits(ConstructionDeploymentProject project) {
        return project.requiredMaterialsKg().entrySet().stream().collect(java.util.stream.Collectors.toMap(
                Map.Entry::getKey,
                entry -> Math.max(0.0, entry.getValue()
                        - project.consumedMaterialsKg().getOrDefault(entry.getKey(), 0.0))));
    }

    private void saveCheckpoint(SaveGameManager saves, SpaceConquestEngine engine,
                                String name, java.time.LocalDateTime campaignStart) throws IOException {
        var state = engine.getGameState();
        var path = saves.save(name, state, 1, engine.getGameClock().getGameTime().toString(), campaignStart.toString());
        var restored = saves.load(path.toFile()).toGameState(state.turn(), state.status());
        assertEquals(state, restored, "monthly checkpoint must preserve the full game state");
        pruneOlderCheckpoints(saves, path);
    }

    private void pruneOlderCheckpoints(SaveGameManager saves, Path current) throws IOException {
        for (Path older : saves.listSaves()) {
            if (!older.getFileName().toString().startsWith("checkpoint_day_") || older.equals(current)) continue;
            for (int attempt = 0; attempt < 5; attempt++) {
                try {
                    java.nio.file.Files.deleteIfExists(older);
                    break;
                } catch (java.nio.file.FileSystemException locked) {
                    if (attempt == 4) System.err.println("Will retry pruning locked checkpoint at next save: " + older);
                    else try { Thread.sleep(100); }
                    catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Interrupted while pruning an older checkpoint", interrupted);
                    }
                }
            }
        }
    }

    private void printPowerPlantReadiness(com.spaceconquest.engine.GameState state) {
        state.industrialFacilities().stream()
                .filter(facility -> PLAYER_ID.equals(facility.ownerEntityId()))
                .filter(facility -> com.spaceconquest.engine.industry.PowerPlantCatalog.forFacility(facility) != null)
                .forEach(facility -> {
                    var account = state.industryAccounts().stream()
                            .filter(item -> facility.id().equals(item.facilityId())).findFirst().orElse(null);
                    var readiness = com.spaceconquest.engine.industry.FacilityOperatingReadiness.inspect(
                            state, PLAYER_ID, facility.id());
                    double treasury = state.empires().stream().filter(empire -> PLAYER_ID.equals(empire.id()))
                            .mapToDouble(com.spaceconquest.engine.Empire::treasuryCredits).findFirst().orElse(0);
                    System.out.printf("Power plant %s/%s allocated=%d paid=%d generationKwh=%.0f cash=%.0f "
                                    + "maintenance=%.1f%% readiness=%s daily=%.0f reserveTarget=%.0f transfer=%.0f treasury=%.0f%n",
                            facility.id(), facility.applicationId(),
                            facility.allocatedWorkers(), account == null ? 0 : account.paidWorkers(),
                            account == null ? 0 : account.generatedKwh(),
                            account == null ? 0 : account.operatingCashCredits(),
                            (account == null ? 1 : account.maintenanceCoverageFraction()) * 100,
                            readiness.status(), readiness.dailyCostCredits(), readiness.targetCashCredits(),
                            readiness.transferCredits(), treasury);
                });
    }

    private long population(List<com.spaceconquest.engine.SolarSystem> systems) {
        return systems.stream().flatMap(system -> system.planets().stream())
                .flatMap(planet -> planet.populations().stream()).mapToLong(group -> group.totalCount()).sum()
                + systems.stream().flatMap(system -> system.planets().stream())
                .flatMap(planet -> planet.moons().stream()).flatMap(moon -> moon.populations().stream())
                .mapToLong(group -> group.totalCount()).sum();
    }
}
