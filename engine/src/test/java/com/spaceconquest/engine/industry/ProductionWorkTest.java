package com.spaceconquest.engine.industry;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.MarketDemandProcessor;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ProductionWorkTest {
    @TempDir Path directory;

    @Test void lineSizeScalesLinearlyAndFactoryLineCountIsCapped() {
        var sizeOne = new ProductionEquipment("line", "PROCESSING", 100, 10, "industrial_worker", 0, 1, 1);
        var sizeTwentyFive = new ProductionEquipment("line", "PROCESSING", 100, 10, "industrial_worker", 0, 1, 1, null, 25);
        var sizeOneHundred = new ProductionEquipment("line", "PROCESSING", 100, 10, "industrial_worker", 0, 1, 1,
                null, ProductionEquipment.STANDARD_LINE_SIZE_MAX);
        var aggregateLine = new ProductionEquipment("aggregate", "PROCESSING", 100, 10, "industrial_worker", 0, 1,
                1, null, ProductionEquipment.STANDARD_LINE_SIZE_MAX + 1);
        assertEquals(25, sizeTwentyFive.ratedWorkPerDay() / sizeOne.ratedWorkPerDay());
        assertEquals(25, sizeTwentyFive.referenceCrew() / sizeOne.referenceCrew());
        assertEquals(100, sizeOneHundred.ratedWorkPerDay() / sizeOne.ratedWorkPerDay());
        assertEquals(101, aggregateLine.ratedWorkPerDay() / sizeOne.ratedWorkPerDay());
        assertThrows(IllegalArgumentException.class, () -> new ProductionEquipment(
                "too-many-lines", "PROCESSING", 100, 10, "industrial_worker", 0, 1,
                ProductionEquipment.MAX_PRODUCTION_LINES + 1));
        assertThrows(IllegalArgumentException.class, () -> new ProductionEquipment(
                "oversized-aggregate", "PROCESSING", 100, 10, "industrial_worker", 0, 1,
                1, null, ProductionEquipment.MAX_AGGREGATE_LINE_SIZE + 1));
    }

    @Test void equipmentCapsWorkWhileSkillAndAutomationChangeStaffingRatherThanTaskSize() throws Exception {
        var normal = facility("alloy_steel", null, 100);
        var state = world(List.of(normal), recipeInputs("alloy_steel"), 100000);
        var full = ProductionWork.quote(state, normal, 10);
        var fullyStaffed = ProductionWork.quote(state, normal, 100);
        assertEquals(full.requiredWorkPerBatch(), fullyStaffed.requiredWorkPerBatch());
        assertEquals(full.processType(), fullyStaffed.processType());
        assertTrue(fullyStaffed.workUnitsPerDay() >= full.workUnitsPerDay());
        var novice = equipment("ALLOYING", 1000, 0, .5);
        var lower = ProductionWork.quote(state, facility("alloy_steel", novice, 100), 10);
        assertEquals(full.requiredWorkPerBatch(), lower.requiredWorkPerBatch());
        assertEquals(500, lower.workUnitsPerDay());
        assertEquals(1000, ProductionWork.quote(state, facility("alloy_steel", novice, 100), 20).workUnitsPerDay());
        var autonomous = facility("alloy_steel", equipment("ALLOYING", 1000, 1, 1), 0);
        assertEquals(1000, ProductionWork.quote(state, autonomous, 0).workUnitsPerDay());
        assertEquals(full.requiredWorkPerBatch(), ProductionWork.quote(state, autonomous, 0).requiredWorkPerBatch());
    }

    @Test void incompatibleProcessResearchAndResidenceTimeAreRealGates() throws Exception {
        var state = world(List.of(), Map.of(), 100000);
        var wrong = facility("alloy_steel", equipment("SMELTING", 1000, 0, 1), 10);
        assertEquals(0, ProductionWork.quote(state, wrong, 10).workUnitsPerDay());
        var fast = facility("alloy_steel", equipment("ALLOYING", 1e9, 1, 1), 0);
        assertEquals(ProductionWork.nominalBatches(state, fast,
                IndustryRecipeCatalog.find("alloy_steel")), ProductionWork.quote(state, fast, 0).batchesPerDay(), 1e-9);
        var locked = state.withEmpires(List.of(new Empire("empire", "Empire", "human", "Individualist", 100000, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of())));
        assertEquals(0, ProductionWork.quote(locked, fast, 0).workUnitsPerDay());
    }

    @Test void partialMixedInputWorkScalesEveryOutputAndPaysOnlyActualEnergy() throws Exception {
        var smelter = facility("pyro_iron_smelting", null, 100);
        var recipe = IndustryRecipeCatalog.find("pyro_iron_smelting");
        var halfBatchInputs = new TreeMap<String, Double>();
        recipe.inputsKg().forEach((id, kg) -> halfBatchInputs.put(id, kg / 2));
        var state = world(List.of(smelter), halfBatchInputs, 1000000000);
        var result = day(state, Map.of("work", 100), 1000);
        var account = result.production().industryAccounts().stream().filter(a -> a.facilityId().equals("work")).findFirst().orElseThrow();
        var runtimeRecipe = IndustryRecipeCatalog.forFacility(state, smelter);
        assertFalse(account.producedKg().isEmpty(), "no output: " + account + " energy="
                + result.production().productionEnergyKwh() + " quote="
                + ProductionWork.quote(state, smelter, 100) + " recipe=" + runtimeRecipe);
        String firstOutput = runtimeRecipe.outputsKg().keySet().stream()
                .filter(account.producedKg()::containsKey).findFirst().orElseThrow();
        double batches = account.producedKg().get(firstOutput) / runtimeRecipe.outputsKg().get(firstOutput);
        assertTrue(batches > 0 && batches < 1, "processed fraction was " + batches);
        runtimeRecipe.outputsKg().forEach((id, kg) -> assertEquals(kg * batches,
                account.producedKg().getOrDefault(id, 0.0), 1e-6, id));
        double energyKwh = runtimeRecipe.work().energyKwhPerBatch() * batches;
        assertEquals(energyKwh, result.production().productionEnergyKwh().get("earth"), 1e-8);
        assertEquals(energyKwh * .02, account.powerCostsCredits(), 1e-8);
        assertEquals(account.powerCostsCredits(), result.production().productionPlantSales().get("plant"), 1e-8);
        account.producedKg().forEach((id, kg) -> assertEquals(kg,
                result.production().hubs().getFirst().activeOrders().get(id).supplyKg(), 1e-8, id));
        double settledGridDemandKw = result.grids().getFirst().totalDemandKw();
        assertTrue(settledGridDemandKw >= energyKwh / 24,
                "settled grid demand must include actual process energy alongside baseline loads");
        assertEquals(money(state), money(result.production()), .001);
    }

    @Test void noInputsNoPowerAndCombinedInputPowerFundingCannotCreateWork() throws Exception {
        var steel = facility("alloy_steel", null, 10);
        var empty = world(List.of(steel), Map.of(), 100000);
        assertTrue(account(day(empty, Map.of("work", 10), 1000)).producedKg().isEmpty());
        assertTrue(day(empty, Map.of("work", 10), 1000).production().productionEnergyKwh().isEmpty());
        var stocked = world(List.of(steel), recipeInputs("alloy_steel"), 100000);
        assertTrue(account(day(stocked, Map.of("work", 10), 0)).producedKg().isEmpty());
        var poor = world(List.of(steel), recipeInputs("alloy_steel"), 2480);
        var funded = day(poor, Map.of("work", 10), 1000);
        double fundedOutputKg = account(funded).producedKg().getOrDefault("crude_steel", 0.0);
        double fullBatchOutputKg = IndustryRecipeCatalog.find("alloy_steel").outputsKg().get("crude_steel");
        assertTrue(fundedOutputKg > 0);
        assertTrue(fundedOutputKg < fullBatchOutputKg);
        assertEquals(account(funded).producedKg().get("crude_steel") * 600 / 1000,
                funded.production().productionEnergyKwh().get("earth"), 1e-8);
        assertTrue(funded.production().corporations().getFirst().liquidCapitalReserves() >= 0);
        assertEquals(money(poor), money(funded.production()), .001);
    }

    @Test void partialGridSupplyAndCompetingFactoriesCannotDoubleSpendEnergyOrMaterials() throws Exception {
        var first = facility("alloy_steel", null, 10);
        var second = new IndustrialFacility("second", "earth", "alloy_steel", "corp",
                IndustrialFacility.PRIVATE_CORPORATE, 1, 10, "industrial_worker", false, 0);
        var state = world(List.of(first, second), recipeInputs("alloy_steel"), 1000000000);
        var result = day(state, Map.of("work", 10, "second", 10), 500.0 / 24);
        double output = result.production().industryAccounts().stream().mapToDouble(a -> a.producedKg().getOrDefault("crude_steel", 0.0)).sum();
        double usedEnergy = result.production().productionEnergyKwh().get("earth");
        assertTrue(usedEnergy > 0 && usedEnergy <= 500 + 1e-6, "energy=" + usedEnergy + " quote="
                + ProductionWork.quote(state, first, 10));
        assertEquals(usedEnergy * 1000000 / 600000, output, 1e-6);
        assertTrue(result.production().hubs().getFirst().activeOrders().values().stream().allMatch(o -> o.supplyKg() >= 0));
        var competing = day(state, Map.of("work", 10, "second", 10), 1000);
        double competingOutput = competing.production().industryAccounts().stream()
                .mapToDouble(a -> a.producedKg().getOrDefault("crude_steel", 0.0)).sum();
        double competingEnergy = competing.production().productionEnergyKwh().get("earth");
        assertTrue(competingOutput > output);
        assertEquals(competingEnergy * 1000000 / 600000, competingOutput, 1e-6);
        assertTrue(competingEnergy <= 24000);
    }

    @Test void autonomousMachineryStillNeedsRealEnergyAndRetainsItsEquipmentThroughDiskReload() throws Exception {
        var factory = facility("alloy_steel", equipment("ALLOYING", 1000, 1, .8), 0);
        var state = world(List.of(factory), recipeInputs("alloy_steel"), 100000);
        var manager = new SaveGameManager(directory);
        var file = manager.save("automated", state, 1, GameClock.START_TIME.toString());
        var loaded = manager.load(file.toFile()).toGameState(state.turn(), state.status());
        assertEquals(factory.productionEquipment(), loaded.industrialFacilities().getFirst().productionEquipment());
        var operating = day(loaded, Map.of(), 1000);
        var outputKg = account(operating).producedKg().get("crude_steel");
        assertTrue(outputKg > 0);
        assertEquals(outputKg * 600000 / 1000000,
                operating.production().productionEnergyKwh().get("earth"), 1e-6);
        assertTrue(account(day(loaded, Map.of(), 0)).producedKg().isEmpty());
        var mapper = new ObjectMapper();
        var old = mapper.readTree(mapper.writeValueAsString(facility("alloy_steel", null, 10)));
        ((com.fasterxml.jackson.databind.node.ObjectNode) old).remove("productionEquipment");
        ((com.fasterxml.jackson.databind.node.ObjectNode) old).remove("effectiveThroughputMultiplier");
        assertNotNull(mapper.treeToValue(old, IndustrialFacility.class).productionEquipment());
    }

    @Test void mixedStoredAndGeneratedElectricityPreservesUnpricedBatteryPolicy() throws Exception {
        var state = world(List.of(facility("alloy_steel", null, 10)), recipeInputs("alloy_steel"), 100000)
                .withPowerGrids(List.of(new PowerGridState("earth", 0, 0, 0, 1000, 500, false)));
        var result = day(state, Map.of("work", 10), 500.0 / 24);
        assertEquals(1000.0 / 600 * 1000, account(result).producedKg().get("crude_steel"), 1e-8);
        assertEquals(10, account(result).powerCostsCredits(), 1e-8);
        assertEquals(0, result.grids().getFirst().currentStoredKwh(), 1e-8);
        assertEquals(money(state), money(result.production()), .001);
    }

    @Test void normalEngineTickDoesNotCreateIndustryWorkWithoutPaidWorkers() throws Exception {
        var steel = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("work", "earth", "alloy_steel", "corp", IndustrialFacility.PRIVATE_CORPORATE,
                1, 10, "industrial_worker", false, 0));
        var plant = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("plant", "earth", "solar_power", "empire", IndustrialFacility.HIVE_GRID,
                1, 100, "technician", false, 0));
        var state = world(List.of(steel), Map.of("refined_iron", 980.0, "carbon", 20.0), 1000000000);
        var planet = new Planet("earth", "Earth", "", 5.97e24, 9.81, SolarRadiation.AU_KM, 0, 12742,
                "terrestrial", "breathable", true, 1, List.of(), List.of(), List.of(new Population("human", Map.of(25, 20000L))));
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG, 1392700, "Yellow", List.of(planet), List.of());
        state = state.toBuilder().industrialFacilities(List.of(steel, plant))
                .solarSystems(List.of(system)).build();
        var engine = new SpaceConquestEngine(); engine.applyGameState(state); engine.stepTurn();
        var result = engine.getGameState();
        var receipt = result.industryAccounts().stream().filter(a -> a.facilityId().equals("work")).findFirst().orElseThrow();
        assertEquals(0, receipt.paidWorkers());
        assertTrue(receipt.producedKg().isEmpty());
        assertEquals(0, result.commercialHubs().getFirst().activeOrders().get("crude_steel").supplyKg());
    }

    private ProductionEquipment equipment(String process, double capacity, double automation, double skill) {
        return new ProductionEquipment("test_line", process, capacity, 10, "industrial_worker", automation, skill);
    }
    private Map<String, Double> recipeInputs(String applicationId) {
        return IndustryRecipeCatalog.find(applicationId).inputsKg();
    }
    private List<SolarSystem> testSolarSystems() throws Exception {
        return DataModelLoader.loadSolarSystems().stream().map(system -> new SolarSystem(system.id(), system.name(),
                system.description(), system.x(), system.y(), system.z(), system.sunMass(), system.sunDiameter(),
                system.sunColor(), system.planets().stream().map(planet -> new Planet(planet.id(), planet.name(),
                        planet.description(), planet.mass(), planet.gravity(), planet.distance(), planet.inclination(),
                        planet.diameter(), planet.type(), planet.atmosphere(), planet.hasLiquidWater(),
                        planet.waterLevel(), planet.resources(), planet.moons(), List.of())).toList(),
                system.asteroidBelts())).toList();
    }
    private IndustrialFacility facility(String recipe, ProductionEquipment equipment, int workers) {
        var profile = ProductionWork.definition(recipe);
        return com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("work", "earth", recipe, "corp", IndustrialFacility.PRIVATE_CORPORATE,
                1, workers, profile.equipment().operatorProfession(), false, 0, equipment));
    }
    private GameState world(List<IndustrialFacility> factories, Map<String, Double> inputs, double funds) throws Exception {
        var orders = new HashMap<String, MarketOrder>();
        inputs.forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 1000,
                com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(id), 0)));
        for (var facility : factories) {
            var recipe = IndustryRecipeCatalog.find(facility.applicationId());
            if (!inputs.isEmpty()) recipe.inputsKg().forEach((id, kg) -> orders.putIfAbsent(id,
                    new MarketOrder(id, kg, 1000,
                            com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(id), 0)));
            for (var output : recipe.outputsKg().keySet())
                orders.putIfAbsent(output, new MarketOrder(output, 0, 1e15, 10, 0));
        }
        var all = new ArrayList<>(factories);
        var deposits = factories.stream().flatMap(facility -> IndustryRecipeCatalog.find(facility.applicationId())
                        .inputSources().stream().filter(input -> input.source() == ProcessInput.Source.DEPOSIT)
                        .map(input -> new GeologicalDeposit("fixture:" + facility.id() + ":" + input.materialId(),
                                facility.planetId(), input.materialId(), inputs.getOrDefault(input.materialId(), input.kgPerBatch()),
                                inputs.getOrDefault(input.materialId(), input.kgPerBatch()), 1, true, facility.ownerEntityId())))
                .toList();
        all.add(new IndustrialFacility("plant", "earth", "solar_power", "empire", IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0));
        var marketAssignments = factories.stream().collect(java.util.stream.Collectors.toMap(
                IndustrialFacility::id, ignored -> "hub"));
        return GameState.builder()
                .solarSystems(testSolarSystems())
                .empires(List.of(new Empire("empire", "Empire", "human", "Individualist", 100000, 0,
                        List.of("sol"), List.of(), Map.of(), List.of("industrial_production", "electricity", "pyro_iron_smelting", "alloy_steel", "mining_outpost", "solar_power"), List.of())))
                .corporations(List.of(new Corporation("corp", "Corp", "empire", "earth", "INDUSTRY", funds,
                        factories.stream().map(IndustrialFacility::id).toList(), List.of(), List.of())))
                .industrialFacilities(all.stream().map(com.spaceconquest.engine.scenario.ScenarioFactoryAssets::commission).toList())
                .geologicalDeposits(deposits).commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e8,
                        inputs.values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e8)))
                .facilityMarketHubIds(marketAssignments).build();
    }
    private record Day(IndustryMarketProcessor.TurnResult production, List<PowerGridState> grids) {}
    private Day day(GameState state, Map<String, Integer> operators, double generationKw) {
        var generator = new IndustryAccount("plant", Map.of(), Map.of(), Map.of(), 0, 0, 0, 0, generationKw * 24, 0).withOperatingCash(10000);
        state = state.toBuilder().industryAccounts(List.of(generator)).build();
        var balance = new PowerProcessor().balanceDay(state, Map.of("earth", generationKw), operators);
        var billing = new PowerBillingProcessor().process(state, balance, List.of(generator), operators, Map.of("earth", .02));
        var billed = state.toBuilder().industryAccounts(billing.industryAccounts()).corporations(billing.corporations())
                .empires(billing.empires()).powerGrids(billing.grids()).build();
        var result = new IndustryMarketProcessor().process(billed, billing.poweredWorkers(), Map.of(), operators, billing.productionEnergy());
        return new Day(result, ProductionWork.settleGrids(state, billing.grids(), billing.productionEnergy(),
                result.productionEnergyKwh()));
    }
    private IndustryAccount account(Day day) {
        return day.production().industryAccounts().stream().filter(a -> a.facilityId().equals("work")).findFirst().orElseThrow();
    }
    private double money(GameState state) {
        return state.corporations().stream().mapToDouble(Corporation::liquidCapitalReserves).sum()
                + state.marketAccounts().stream().mapToDouble(MarketAccount::unsettledSalesCredits).sum();
    }
    private double money(IndustryMarketProcessor.TurnResult result) {
        // The helper gives the public plant a separate 10,000-credit opening account.
        return result.corporations().stream().mapToDouble(Corporation::liquidCapitalReserves).sum()
                + result.marketAccounts().stream().mapToDouble(MarketAccount::unsettledSalesCredits).sum()
                + result.industryAccounts().stream().mapToDouble(IndustryAccount::operatingCashCredits).sum()
                - 10000 + result.industryAccounts().stream().mapToDouble(IndustryAccount::maintenanceCostsCredits).sum();
    }
}
