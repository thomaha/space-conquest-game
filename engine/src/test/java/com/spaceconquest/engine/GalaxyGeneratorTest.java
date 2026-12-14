package com.spaceconquest.engine;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.spaceconquest.engine.scenario.StartingEconomySetup;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class GalaxyGeneratorTest {

    private GalaxyGenerator generator;

    private String powerPlantStatus(GameState state, String bodyId) {
        return state.industrialFacilities().stream()
                .filter(facility -> bodyId.equals(facility.planetId())
                        && com.spaceconquest.engine.industry.PowerPlantCatalog.forFacility(facility) != null)
                .map(facility -> facility.applicationId() + "/" + facility.id() + " workers="
                        + state.industryAccounts().stream().filter(account -> facility.id().equals(account.facilityId()))
                                .mapToInt(com.spaceconquest.engine.industry.IndustryAccount::paidWorkers).findFirst().orElse(0)
                        + " generatedKwh=" + state.industryAccounts().stream()
                                .filter(account -> facility.id().equals(account.facilityId()))
                                .mapToDouble(com.spaceconquest.engine.industry.IndustryAccount::generatedKwh)
                                .findFirst().orElse(0.0))
                .toList() + ", uranium=" + state.commercialHubs().stream()
                        .filter(hub -> bodyId.equals(hub.entityId()))
                        .map(hub -> hub.activeOrders().get("refined_uranium"))
                        .findFirst().orElse(null);
    }

    @BeforeEach
    public void setUp() throws IOException {
        generator = new GalaxyGenerator();
    }

    @Test
    public void testGameStartScenarioEnum() {
        assertEquals(List.of(GameStartScenario.PRE_SPACE_FLIGHT, GameStartScenario.ADVANCED_ROCKETRY,
                GameStartScenario.BASIC_WARP), List.of(GameStartScenario.values()));

        assertTrue(GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies().contains("rocketry"));
        assertTrue(GameStartScenario.ADVANCED_ROCKETRY.startingTechnologies().contains("nuclear_fission"));
        assertTrue(GameStartScenario.BASIC_WARP.startingTechnologies().contains("warp"));
        assertEquals(2027, GameStartScenario.PRE_SPACE_FLIGHT.startTime().getYear());
        assertEquals(2050, GameStartScenario.ADVANCED_ROCKETRY.startTime().getYear());
        assertEquals(2200, GameStartScenario.BASIC_WARP.startTime().getYear());
    }

    @Test
    public void testPreSpaceFlightGeneration() {
        List<SolarSystem> systems = generator.generate(5, GameStartScenario.PRE_SPACE_FLIGHT);
        assertEquals(5, systems.size());

        SolarSystem homeSystem = systems.getFirst();
        assertNotNull(homeSystem);

        // Find home planet
        List<Planet> populatedPlanets = homeSystem.planets().stream()
                .filter(p -> !p.populations().isEmpty())
                .toList();
        assertEquals(1, populatedPlanets.size(), "Pre-space flight should have exactly one populated home planet in home system");

        Planet homePlanet = populatedPlanets.getFirst();
        assertTrue(homePlanet.geothermalPotentialIndex() > 0,
                "the homeworld should have a geothermal resource index independent of its volcanic state");
        long popCount = homePlanet.populations().getFirst().ageGroups().values().stream().mapToLong(Long::longValue).sum();
        assertTrue(popCount > 5_000_000_000L, "Home planet should have civilization-scale population");
        Population openingPopulation = homePlanet.populations().getFirst();
        assertEquals(101, openingPopulation.ageGroups().size());
        assertEquals(0, openingPopulation.ageGroups().keySet().stream().min(Integer::compareTo).orElseThrow());
        assertEquals(100, openingPopulation.ageGroups().keySet().stream().max(Integer::compareTo).orElseThrow());
        assertEquals(0.058, (double) openingPopulation.disabledAgeGroups().get(7)
                / openingPopulation.ageGroups().get(7), 0.001);
        assertEquals(0.155, (double) openingPopulation.disabledAgeGroups().get(37)
                / openingPopulation.ageGroups().get(37), 0.001);
        assertEquals(0.344, (double) openingPopulation.disabledAgeGroups().get(70)
                / openingPopulation.ageGroups().get(70), 0.001);
        assertEquals(0.159, (double) openingPopulation.disabledCount() / openingPopulation.totalCount(), 0.002);

        // All moons in home system should have empty population
        long populatedMoons = homeSystem.planets().stream()
                .flatMap(p -> p.moons().stream())
                .filter(m -> !m.populations().isEmpty())
                .count();
        assertEquals(0, populatedMoons, "Pre-space flight should have no populated moons");

        // Asteroid belts in home system should have empty population
        long populatedBelts = homeSystem.asteroidBelts().stream()
                .filter(ab -> !ab.populations().isEmpty())
                .count();
        assertEquals(0, populatedBelts, "Pre-space flight should have no populated asteroid belts");
    }

    @Test
    public void testSeededGenerationIsReproducible() throws IOException {
        List<SolarSystem> first = new GalaxyGenerator(918_273L)
                .generate(5, GameStartScenario.PRE_SPACE_FLIGHT);
        List<SolarSystem> repeated = new GalaxyGenerator(918_273L)
                .generate(5, GameStartScenario.PRE_SPACE_FLIGHT);
        List<SolarSystem> varied = new GalaxyGenerator(918_274L)
                .generate(5, GameStartScenario.PRE_SPACE_FLIGHT);

        assertEquals(first, repeated);
        assertNotEquals(first, varied);
    }

    @Test
    public void testAdvancedRocketryGeneration() {
        List<SolarSystem> systems = generator.generate(5, GameStartScenario.ADVANCED_ROCKETRY);
        assertEquals(5, systems.size());

        SolarSystem homeSystem = systems.getFirst();
        assertNotNull(homeSystem);

        // Home system should have colonized friendly planets or mining moons/belts
        long totalPopulatedEntities = homeSystem.planets().stream().filter(p -> !p.populations().isEmpty()).count()
                + homeSystem.planets().stream().flatMap(p -> p.moons().stream()).filter(m -> !m.populations().isEmpty()).count()
                + homeSystem.asteroidBelts().stream().filter(ab -> !ab.populations().isEmpty()).count();

        assertTrue(totalPopulatedEntities >= 1, "Advanced rocketry should have colonies and offworld mining outposts");
    }

    @Test
    public void testBasicWarpGeneration() {
        List<SolarSystem> systems = generator.generate(6, GameStartScenario.BASIC_WARP);
        assertEquals(6, systems.size());

        SolarSystem homeSystem = systems.getFirst();
        assertNotNull(homeSystem);

        // Check if neighboring systems have outpost populations
        long populatedOtherSystems = systems.stream()
                .skip(1)
                .filter(sys -> sys.planets().stream().anyMatch(p -> !p.populations().isEmpty()))
                .count();

        assertTrue(populatedOtherSystems >= 1, "Basic warp technology should have established bases in neighboring systems");
    }

    @Test
    public void testGenerateGameState() {
        GameState state = generator.generateGameState(8, GameStartScenario.BASIC_WARP);
        assertNotNull(state);
        assertEquals(8, state.solarSystems().size());
        assertFalse(state.empires().isEmpty());

        Empire terran = state.empires().getFirst();
        assertEquals("terran_confederation", terran.id());
        assertTrue(terran.unlockedTechIds().contains("warp"));
        assertTrue(terran.controlledSystemIds().size() >= 2, "Basic warp should control home system and neighbor systems");
        assertFalse(state.commercialHubs().isEmpty(), "Should have commercial hubs initialized");
        assertFalse(state.corporations().isEmpty(), "Should have corporations initialized");
        Planet home = state.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty())
                .max(java.util.Comparator.comparingLong(planet -> planet.populations().stream()
                        .mapToLong(Population::totalCount).sum())).orElseThrow();
        assertTrue(PopulationProcessor.hasAmbientBreathableOxygen(home.atmosphere()));
        assertTrue(state.commercialHubs().stream()
                .filter(hub -> home.id().equals(hub.entityId())).findFirst().orElseThrow()
                .activeOrders().containsKey("oxygen_gas"));
    }

    @Test
    public void testGenerateAIEmpires() {
        int numSystems = 20;
        int numAI = 3;
        GameState state = generator.generateGameState(numSystems, numAI, GameStartScenario.PRE_SPACE_FLIGHT);
        
        assertNotNull(state);
        assertEquals(numSystems, state.solarSystems().size());
        // 1 player empire + 3 AI empires = 4 total
        assertEquals(4, state.empires().size());
        
        assertTrue(state.empires().stream().anyMatch(e -> e.id().equals("terran_confederation")));
        assertTrue(state.empires().stream().anyMatch(e -> e.id().equals("ai_empire_1")));
        assertTrue(state.empires().stream().anyMatch(e -> e.id().equals("ai_empire_2")));
        assertTrue(state.empires().stream().anyMatch(e -> e.id().equals("ai_empire_3")));
        
        // Each AI empire should have corporations and hubs
        for (int i = 1; i <= numAI; i++) {
            String aiId = "ai_empire_" + i;
            assertTrue(state.corporations().stream().anyMatch(c -> c.empireId().equals(aiId)));
            
            String aiHomeSystemId = state.empires().stream()
                    .filter(e -> e.id().equals(aiId))
                    .findFirst().orElseThrow()
                    .controlledSystemIds().getFirst();
            
            SolarSystem sys = state.solarSystems().stream()
                    .filter(s -> s.id().equals(aiHomeSystemId))
                    .findFirst().orElseThrow();
            
            String homePlanetId = sys.planets().stream()
                    .filter(p -> !p.populations().isEmpty())
                    .findFirst().orElseThrow().id();
            
            assertTrue(state.commercialHubs().stream().anyMatch(h -> h.entityId().equals(homePlanetId)));
        }
    }

    @Test
    public void startingHomeworldHasCommonDepositsAndOptionalMinorDeposits() {
        GameState state = generator.generateGameState(8, 2, GameStartScenario.PRE_SPACE_FLIGHT);
        Planet home = state.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow();
        for (String resource : List.of("iron_ore", "silicates", "aluminum_ore", "copper_ore", "quartz_rock")) {
            assertTrue(home.resources().contains(resource), resource);
            assertTrue(state.geologicalDeposits().stream().anyMatch(deposit ->
                    home.id().equals(deposit.planetId()) && resource.equals(deposit.materialId())
                            && deposit.isDiscovered() && deposit.remainingVolumeKg() > 0.0), resource);
        }
    }

    @Test
    public void expressTerranGalaxyHasFourDistinctPopulatedHomeworlds() {
        GameState state = generator.generateGameState(50, 3, GameStartScenario.PRE_SPACE_FLIGHT);

        assertEquals(50, state.solarSystems().size());
        assertEquals(4, state.empires().size());
        assertEquals("terran_confederation", state.empires().getFirst().id());

        Set<String> homeSystemIds = new HashSet<>();
        Set<String> raceIds = new HashSet<>();
        for (Empire empire : state.empires()) {
            String homeSystemId = empire.controlledSystemIds().getFirst();
            assertTrue(homeSystemIds.add(homeSystemId), "Each race needs a separate home system");
            assertTrue(raceIds.add(empire.raceId()), "Each empire needs a distinct starting race");

            SolarSystem homeSystem = state.solarSystems().stream()
                    .filter(system -> system.id().equals(homeSystemId)).findFirst().orElseThrow();
            assertTrue(homeSystem.planets().stream().anyMatch(planet -> planet.populations().stream()
                    .anyMatch(population -> population.raceId().equals(empire.raceId())
                            && population.totalCount() > 0)), "The homeworld must contain its empire's race");
        }
        assertEquals(4, homeSystemIds.size());
        assertEquals(4, raceIds.size());
    }

    @Test
    public void generatedHomeworldsStartWithIndustryOwnersAndMoney() {
        GameState state = generator.generateGameState(8, 2, GameStartScenario.PRE_SPACE_FLIGHT);
        for (Empire empire : state.empires()) {
            String homeSystemId = empire.controlledSystemIds().getFirst();
            SolarSystem homeSystem = state.solarSystems().stream()
                    .filter(system -> system.id().equals(homeSystemId)).findFirst().orElseThrow();
            Planet home = homeSystem.planets().stream()
                    .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow();
            var facilities = state.industrialFacilities().stream()
                    .filter(facility -> facility.planetId().equals(home.id())).toList();
            assertTrue(facilities.size() >= 7, "Each empire's homeworld should begin with a broad industry mix");
            assertTrue(facilities.stream().anyMatch(facility -> facility.ownerEntityId().equals(empire.id())));
            if (!empire.societyStructure().toLowerCase().contains("hive")) {
                var corporations = state.corporations().stream()
                        .filter(corporation -> corporation.empireId().equals(empire.id())).toList();
                assertTrue(corporations.stream().anyMatch(corporation -> corporation.liquidCapitalReserves() > 0.0));
                assertTrue(facilities.stream().anyMatch(facility -> corporations.stream().anyMatch(corporation ->
                        corporation.id().equals(facility.ownerEntityId())
                                && corporation.ownedFacilityIds().contains(facility.id()))));
                assertTrue(state.householdAccounts().stream().anyMatch(account -> account.bodyId().equals(home.id())
                        && account.savingsCredits() > 0.0));
            }
            assertTrue(state.commercialHubs().stream().anyMatch(hub -> hub.entityId().equals(home.id())
                    && !hub.activeOrders().isEmpty()));
            assertTrue(state.planetaryBalanceSheets().stream().anyMatch(sheet -> sheet.planetId().equals(home.id())
                    && sheet.outstandingDebtCredits() == 0.0));
        }
    }

    @Test
    public void generatedHiveRunsMaterialIndustryWithoutCorporatePayroll() {
        SpaceConquestEngine engine = new SpaceConquestEngine();
        engine.applyGameState(generator.generateGameState(8, 4, GameStartScenario.PRE_SPACE_FLIGHT));
        GameState opening = engine.getGameState();
        Empire hive = opening.empires().stream()
                .filter(empire -> empire.societyStructure().toLowerCase().contains("hive"))
                .findFirst().orElseThrow();
        assertTrue(opening.corporations().stream().noneMatch(corporation -> hive.id().equals(corporation.empireId())));
        String biomassId = opening.industrialFacilities().stream()
                .filter(facility -> hive.id().equals(facility.ownerEntityId()))
                .filter(facility -> "biomass_processing".equals(facility.applicationId()))
                .findFirst().orElseThrow().id();

        engine.stepTurn();
        GameState after = engine.getGameState();
        var industryAccount = after.industryAccounts().stream()
                .filter(account -> biomassId.equals(account.facilityId())).findFirst().orElseThrow();

        assertEquals(0.0, industryAccount.wageCostsCredits(), 0.001);
        assertTrue(after.corporations().stream().noneMatch(corporation -> hive.id().equals(corporation.empireId())));
    }

    @Test
    public void generatedIndustryTradesOnFirstDay() {
        SpaceConquestEngine engine = new SpaceConquestEngine(GameStartScenario.PRE_SPACE_FLIGHT);
        engine.stepTurn();
        GameState state = engine.getGameState();
        assertTrue(state.industryAccounts().stream().anyMatch(account ->
                !account.producedKg().isEmpty() && account.inputCostsCredits() > 0.0
                        && account.salesCredits() > 0.0));
        assertTrue(state.industryAccounts().stream().allMatch(account ->
                account.salesCredits() >= account.tariffCredits()));
        double plantSales = state.industryAccounts().stream().filter(account -> account.generatedKwh() > 0.0)
                .mapToDouble(account -> account.salesCredits()).sum();
        double industryBills = state.industryAccounts().stream()
                .mapToDouble(account -> account.powerCostsCredits()).sum();
        double householdBills = state.householdAccounts().stream()
                .mapToDouble(account -> account.electricitySpendingCredits()).sum();
        assertTrue(plantSales > 0.0);
        assertTrue(industryBills > 0.0);
        assertTrue(householdBills > 0.0);
        assertEquals(industryBills + householdBills, plantSales, 0.01);
    }

    @Test
    public void startingHomeworldMeetsBasicNeedsWhileOptionalProductionUsesFundedCapacity() {
        for (GameStartScenario scenario : GameStartScenario.values()) {
            SpaceConquestEngine engine = new SpaceConquestEngine(scenario);
            GameState opening = engine.getGameState();
            String homeId = opening.solarSystems().getFirst().planets().stream()
                    .filter(planet -> !planet.populations().isEmpty())
                    .max(java.util.Comparator.comparingLong(planet -> planet.populations().stream()
                            .mapToLong(Population::totalCount).sum())).orElseThrow().id();
            boolean hasConsumerGoodsFactory = opening.industrialFacilities().stream()
                    .anyMatch(facility -> homeId.equals(facility.planetId())
                            && "consumer_goods_mfg".equals(facility.applicationId())
                            && facility.allocatedWorkers() > 0);
            double manufacturedConsumerGoods = 0;
            double marketedConsumerGoods = 0;
            for (int day = 1; day <= 30; day++) {
                GameState before = engine.getGameState();
                engine.stepTurn();
                GameState state = engine.getGameState();
                var households = state.householdAccounts().stream()
                        .filter(account -> homeId.equals(account.bodyId()) && account.headcount() > 0).toList();
                assertFalse(households.isEmpty(), scenario + " day " + day);
                for (var household : households) {
                    String context = scenario + " day " + day + " household " + household.key();
                    assertEquals(0.0, household.unmetBasicElectricityKwh(), 0.001, context + " lacks power; balance="
                            + state.powerGrids().stream().filter(grid -> homeId.equals(grid.entityId())).toList()
                            + ", household credits=" + household.savingsCredits() + ", plants="
                            + powerPlantStatus(state, homeId));
                    assertTrue(household.unmetBasicKg().isEmpty(), context + " lacks basic goods: "
                            + household.unmetBasicKg() + ", credits=" + household.savingsCredits()
                            + ", water order=" + state.commercialHubs().stream()
                                    .filter(hub -> homeId.equals(hub.entityId())).map(hub -> hub.activeOrders().get("purified_water"))
                                    .findFirst().orElse(null)
                            + ", water output=" + state.industryAccounts().stream()
                                    .filter(account -> state.industrialFacilities().stream().anyMatch(facility ->
                                            facility.id().equals(account.facilityId()) && homeId.equals(facility.planetId())
                                                    && List.of("surface_water_treatment", "ice_water_treatment")
                                                            .contains(facility.applicationId())))
                                    .map(account -> account.producedKg().getOrDefault("purified_water", 0.0)).toList());
                    var previous = before.householdAccounts().stream()
                            .filter(old -> old.key().equals(household.key())).findFirst().orElse(null);
                    assertOptionalPurchasesArePaid(before, state, previous, household, context);
                }
                var homeSheets = state.planetaryBalanceSheets().stream()
                        .filter(sheet -> homeId.equals(sheet.planetId())).toList();
                for (var sheet : homeSheets) {
                    var previous = before.planetaryBalanceSheets().stream()
                            .filter(old -> homeId.equals(old.planetId())).findFirst().orElse(null);
                    double openingPosition = previous == null ? 0
                            : previous.uncollectedLocalCredits() - previous.outstandingDebtCredits();
                    double closingPosition = sheet.uncollectedLocalCredits() - sheet.outstandingDebtCredits();
                    double expected = openingPosition + sheet.netBalanceCredits() - sheet.empireTransferCredits();
                    assertEquals(expected, closingPosition, Math.max(.001, Math.abs(expected) * 1e-9),
                            scenario + " day " + day + " municipal obligations must remain explicit");
                }
                boolean cultivating = state.industryAccounts().stream()
                        .filter(account -> state.industrialFacilities().stream().anyMatch(facility ->
                                facility.id().equals(account.facilityId()) && homeId.equals(facility.planetId())))
                        .anyMatch(account -> account.farmingState().cultivatedBatches() > 0);
                var food = state.commercialHubs().stream().filter(h -> h.entityId().equals(homeId)).findFirst().orElseThrow()
                        .activeOrders().get("food_matrix");
                int growingDays = state.industrialFacilities().stream().filter(f -> f.planetId().equals(homeId))
                        .map(f -> com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(f.applicationId()))
                        .filter(r -> r != null && r.farming() != null).mapToInt(r -> r.farming().growingDays()).max().orElse(0);
                assertTrue(cultivating || food.supplyKg() >= food.demandKg() * (growingDays + 30),
                        scenario + " day " + day + " lacks cultivation before the delivery-aware food buffer is exhausted");
                double consumerGoodsProduced = state.industryAccounts().stream()
                        .filter(account -> state.industrialFacilities().stream().anyMatch(facility ->
                                facility.id().equals(account.facilityId()) && homeId.equals(facility.planetId())))
                        .mapToDouble(account -> account.producedKg().getOrDefault("consumer_goods", 0.0)).sum();
                manufacturedConsumerGoods += consumerGoodsProduced;
                marketedConsumerGoods += state.industryAccounts().stream().filter(a -> state.industrialFacilities().stream()
                        .anyMatch(f -> f.id().equals(a.facilityId()) && homeId.equals(f.planetId())))
                        .mapToDouble(a -> a.soldKg().getOrDefault("consumer_goods", 0.0)).sum();
            }
            // Higher-era starts are not required to commission or restart this optional industry within 30 days.
            if (scenario == GameStartScenario.PRE_SPACE_FLIGHT && hasConsumerGoodsFactory) {
                assertTrue(manufacturedConsumerGoods > 0, scenario + " has no actual consumer-goods replenishment");
                assertTrue(marketedConsumerGoods > 0, scenario + " has no funded consumer-goods delivery");
            }
        }
    }

    @Test
    public void nonHumanHomeworldsMeetBasicNeedsAndPayForAffordableOptionalGoods() throws IOException {
        List<Race> raceCatalog = DataModelLoader.loadRaces();
        PopulationProcessor nutrients = new PopulationProcessor();
        for (GameStartScenario scenario : GameStartScenario.values()) {
            SpaceConquestEngine engine = new SpaceConquestEngine(scenario);
            engine.applyGameState(generator.generateGameState(10, 4, scenario));
            GameState opening = engine.getGameState();
            var homeByEmpire = new java.util.HashMap<String, String>();
            var claimedSystems = new java.util.HashSet<String>();
            for (Empire empire : opening.empires()) {
                for (String controlledId : empire.controlledSystemIds()) {
                    assertTrue(claimedSystems.add(controlledId),
                            scenario + " gives more than one empire control of " + controlledId);
                }
                String systemId = empire.controlledSystemIds().getFirst();
                SolarSystem system = opening.solarSystems().stream()
                        .filter(candidate -> systemId.equals(candidate.id())).findFirst().orElseThrow();
                Planet home = system.planets().stream().filter(planet -> !planet.populations().isEmpty())
                        .max(java.util.Comparator.comparingLong(planet -> planet.populations().stream()
                                .mapToLong(Population::totalCount).sum())).orElseThrow();
                homeByEmpire.put(empire.id(), home.id());
                assertTrue(opening.industrialFacilities().stream()
                        .anyMatch(facility -> home.id().equals(facility.planetId())));
                CommercialHub hub = opening.commercialHubs().stream()
                        .filter(candidate -> home.id().equals(candidate.entityId()))
                        .findFirst().orElseThrow();
                StartingEconomySetup reservePolicy = StartingEconomySetup.load();
                for (Population group : home.populations()) {
                    Race race = raceCatalog.stream().filter(candidate -> candidate.id().equals(group.raceId()))
                            .findFirst().orElseThrow();
                    nutrients.calculateDailyMarketRequirements(group.totalCount(), race, home.atmosphere())
                            .forEach((resource, perDay) -> {
                                int defaultDays = reservePolicy.liveChainMaterials().contains(resource)
                                        ? reservePolicy.liveChainReserveDays() : reservePolicy.initialMarketDays();
                                int reserveDays = reservePolicy.materialReserveDays()
                                        .getOrDefault(resource, defaultDays);
                                assertTrue(hub.activeOrders().get(resource).supplyKg() >= perDay * reserveDays,
                                        scenario + " " + empire.id() + " lacks its configured " + reserveDays
                                                + "-day opening reserve of " + resource + ": stock="
                                                + hub.activeOrders().get(resource).supplyKg() + " kg, daily="
                                                + perDay + " kg");
                            });
                }
            }
            for (int day = 1; day <= 30; day++) {
                GameState before = engine.getGameState();
                engine.stepTurn();
                GameState state = engine.getGameState();
                for (var account : state.householdAccounts()) {
                    if (!account.bodyId().equals(homeByEmpire.get(account.empireId()))
                            || account.headcount() == 0) continue;
                    String context = scenario + " " + account.empireId() + " day " + day + " " + account.key();
                    assertTrue(account.unmetBasicKg().isEmpty(), context + " lacks basic goods: "
                            + account.unmetBasicKg() + ", credits=" + account.savingsCredits());
                    assertEquals(0.0, account.unmetBasicElectricityKwh(), 0.001, context + " lacks power; balance="
                            + state.powerGrids().stream().filter(grid -> homeByEmpire.get(account.empireId())
                                    .equals(grid.entityId())).toList()
                            + ", household credits=" + account.savingsCredits() + ", plants="
                            + powerPlantStatus(state, homeByEmpire.get(account.empireId())));
                    var previous = before.householdAccounts().stream()
                            .filter(old -> old.key().equals(account.key())).findFirst().orElse(null);
                    assertOptionalPurchasesArePaid(before, state, previous, account, context);
                }
                for (Empire empire : state.empires()) {
                    String homeId = homeByEmpire.get(empire.id());
                    var homeSheets = state.planetaryBalanceSheets().stream()
                            .filter(sheet -> homeId.equals(sheet.planetId())).toList();
                    for (var sheet : homeSheets) {
                        var previous = before.planetaryBalanceSheets().stream()
                                .filter(old -> homeId.equals(old.planetId())).findFirst().orElse(null);
                        double openingPosition = previous == null ? 0 : previous.uncollectedLocalCredits() - previous.outstandingDebtCredits();
                        double closingPosition = sheet.uncollectedLocalCredits() - sheet.outstandingDebtCredits();
                        double expected = openingPosition + sheet.netBalanceCredits() - sheet.empireTransferCredits();
                        assertTrue(Double.isFinite(closingPosition), scenario + " " + empire.id() + " day " + day);
                        assertEquals(expected, closingPosition, Math.max(.001, Math.abs(expected) * 1e-9),
                                "Municipal deficits must remain explicit debt rather than unaccounted funding");
                    }
                }
            }
        }
    }

    @Test
    public void testEngineScenarioInitialization() {
        SpaceConquestEngine engine = new SpaceConquestEngine(GameStartScenario.ADVANCED_ROCKETRY);
        engine.start();

        GameState state = engine.getGameState();
        assertNotNull(state);
        assertEquals(10, state.solarSystems().size());

        Empire empire = state.empires().getFirst();
        assertTrue(empire.unlockedTechIds().contains("nuclear_fission"));
        assertTrue(empire.unlockedTechIds().contains("supply_chain_automation"));

        // Advance turns
        engine.update();
        assertEquals(1, engine.getGameState().turn());
        engine.stop();
    }
    private void assertOptionalPurchasesArePaid(GameState before, GameState state,
            com.spaceconquest.engine.economy.HouseholdAccount previous,
            com.spaceconquest.engine.economy.HouseholdAccount household, String context) {
        var beforeHub = before.commercialHubs().stream().filter(h -> h.entityId().equals(household.bodyId())).findFirst().orElseThrow();
        var afterHub = state.commercialHubs().stream().filter(h -> h.entityId().equals(household.bodyId())).findFirst().orElseThrow();
        double minimum = 0;
        for (String material : List.of("consumer_goods", "luxury_goods")) {
            double heldBefore = previous == null ? 0 : previous.durables().assets().massKg(material);
            double heldAfter = household.durables().assets().massKg(material);
            double retired = household.durables().retiredKg().getOrDefault(material, 0.0);
            double purchased = Math.max(0, heldAfter - heldBefore + retired);
            double price = Math.min(beforeHub.activeOrders().get(material).pricePerKg(),
                    afterHub.activeOrders().get(material).pricePerKg());
            minimum += purchased * price;
        }
        assertTrue(household.marketSpendingCredits() + Math.max(1e-6, minimum * 1e-9) >= minimum,
                context + " received optional goods without paying their local prices: required=" + minimum
                        + ", paid=" + household.marketSpendingCredits()
                        + ", artisan activities=" + household.employment().artisanActivityWorkers()
                        + ", before=" + (previous == null ? null : previous.durables())
                        + ", after=" + household.durables());
    }
}
