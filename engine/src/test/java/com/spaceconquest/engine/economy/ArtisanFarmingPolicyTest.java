package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArtisanFarmingPolicyTest {
    private final ArtisanFarmingPolicy policy = ArtisanFarmingPolicy.load();

    @Test
    void cropsAreHarvestedOnlyDuringTheConfiguredSeason() {
        assertEquals(20, policy.harvestKg(180, 0.5), 1e-9);
        assertEquals(20, policy.harvestKg(224, 0.5), 1e-9);
        assertEquals(0, policy.harvestKg(225, 0.5), 1e-9);
        assertEquals(20, policy.harvestKg(545, 0.5), 1e-9);
    }

    @Test
    void artisanFarmersCanEnterGraduallyFromZeroWhenLandIsAvailable() {
        var labour = ArtisanLabourPolicy.load();

        long farmers = 0;
        for (long turn = 0; turn < 100; turn++)
            farmers = policy.farmersForNextDay(farmers, 100, 0, 50, labour,
                    "human/artisan", turn);

        assertTrue(farmers > 0 && farmers < 100);
        assertEquals(0, policy.farmersForNextDay(0, 100, 0, 0, labour));
        assertEquals(100, policy.farmersRepresentedByLand(policy.desiredLandHectares(100)));
    }

    @Test
    void pastureAndForestryDoNotConsumeArtisanCroplandCapacity() {
        var cropRecipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(
                policy.farmingApplicationId());
        var pastureRecipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(
                "managed_pasture_forage");
        var forestryRecipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("managed_forestry");

        assertTrue(cropRecipe != null && cropRecipe.farming() != null);
        assertTrue(pastureRecipe != null && pastureRecipe.farming() != null);
        assertTrue(forestryRecipe != null && forestryRecipe.farming() != null);
        assertTrue(!cropRecipe.farming().sharesLandUseWith(pastureRecipe.farming()));
        assertTrue(!cropRecipe.farming().sharesLandUseWith(forestryRecipe.farming()));
    }

    @Test
    void industrialPastureCanProduceAtReducedYieldWithoutFertilizer() {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("managed_pasture_forage");
        var nutrients = List.of("urea_fertilizer", "ammonium_nitrate_fertilizer", "phosphates", "potash");

        assertTrue(recipe != null && recipe.farming() != null);
        assertTrue(nutrients.stream().noneMatch(recipe.requiredInputsKg()::containsKey));
        assertEquals(0.5, recipe.farming().yieldMultiplier(recipe.inputsKg(), Map.of(), 1), 1e-9);
    }

    @Test
    void undevelopedArtisanalFarmsCanUseUnreservedSuitableLandAndTheirMarginalAllowance() {
        var state = new com.spaceconquest.engine.SpaceConquestEngine(
                com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT, 10, 20261213L).getGameState();
        String home = state.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow().id();
        var undeveloped = state.toBuilder().industrialFacilities(List.of()).householdAccounts(List.of()).build();
        double suitableLand = policy.suitableLandHectares(undeveloped, home);
        double marginalAllowance = policy.marginalLandHectares(undeveloped, home)
                * policy.maximumMarginalLandShare();
        assertTrue(policy.marginalLandHectares(undeveloped, home) > suitableLand);
        assertEquals(suitableLand + marginalAllowance, policy.artisanLandCapacity(undeveloped, home), 1e-6);
    }

    @Test
    void industrialFarmReservationsReduceArtisanAccessToSuitableLandWithoutOverlappingIt() {
        var state = new com.spaceconquest.engine.SpaceConquestEngine(
                com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT, 10, 20261213L).getGameState();
        String home = state.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow().id();
        var undeveloped = state.toBuilder().industrialFacilities(List.of()).householdAccounts(List.of()).build();
        var developed = state.toBuilder().householdAccounts(List.of()).build();

        assertTrue(policy.industrialLandHectares(developed, home) > 0);
        assertTrue(policy.artisanLandCapacity(developed, home) < policy.artisanLandCapacity(undeveloped, home));
        assertEquals(Math.max(0, policy.suitableLandHectares(developed, home)
                        - policy.industrialLandHectares(developed, home))
                        + policy.marginalLandHectares(developed, home) * policy.maximumMarginalLandShare(),
                policy.artisanLandCapacity(developed, home), 1e-6);
    }

    @Test
    void industrialExpansionScalesExistingArtisanLandClaimsToTheRemainingAllowance() {
        var state = new com.spaceconquest.engine.SpaceConquestEngine(
                com.spaceconquest.engine.GameStartScenario.PRE_SPACE_FLIGHT, 10, 20261213L).getGameState();
        String home = state.solarSystems().getFirst().planets().stream()
                .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow().id();
        double allowance = policy.artisanLandAllowanceHectares(state, home);
        double existingClaim = allowance + 100;
        var household = new com.spaceconquest.engine.economy.HouseholdAccount(home, "sol", "owner",
                "human", "artisan", 1, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                com.spaceconquest.engine.economy.HouseholdWellbeing.healthy(),
                com.spaceconquest.engine.economy.HouseholdEmployment.none())
                .withArtisanInventory(new com.spaceconquest.engine.economy.HouseholdArtisanInventory(
                        Map.of(), existingClaim));
        var occupied = state.toBuilder().householdAccounts(List.of(household)).build();

        double retainedFraction = policy.retainedLandClaimFraction(occupied, home);

        assertTrue(retainedFraction < 1);
        assertEquals(allowance, existingClaim * retainedFraction, 1e-6);
    }

    @Test
    void farmingCohortIsCappedByItsOwnAvailableLand() {
        var labour = ArtisanLabourPolicy.load();

        long farmers = policy.farmersForNextDay(100, 100, 0, 25, labour);

        assertEquals(50, farmers);
        assertEquals(25, policy.desiredLandHectares(farmers), 1e-9);
    }

    @Test
    void householdFoodProcessingPreservesTheCropMassAndMaintainsTheReserveAfterTodaysMeal() {
        var result = policy.processFood(10, Map.of("food_matrix", 1.0),
                Map.of("harvested_crops", 100.0), Map.of("food_matrix", 364.0));

        assertEquals(2.5, result.consumedInputsKg().get("harvested_crops"), 1e-9);
        assertEquals(2, result.foodOutputKg().get("food_matrix"), 1e-9);
        assertEquals(0.5, result.residueOutputKg().get("agricultural_biomass"), 1e-9);
        assertEquals(0.1, result.workerDays(), 1e-9);
    }

    @Test
    void foodProcessingDoesNotAssignAFractionOfOneWorkerDay() {
        var result = policy.processFood(1, Map.of("food_matrix", 1.0),
                Map.of("harvested_crops", 100.0), Map.of());

        assertTrue(result.foodOutputKg().isEmpty());
        assertTrue(result.consumedInputsKg().isEmpty());
    }

    @Test
    void processingCannotExceedStoredCropsAndReplenishesTheMealTakenFromAFullReserve() {
        var noStock = policy.processFood(10, Map.of("food_matrix", 1.0), Map.of(), Map.of());
        var fullReserve = policy.processFood(10, Map.of("food_matrix", 1.0),
                Map.of("harvested_crops", 100.0), Map.of("food_matrix", 365.0));

        assertTrue(noStock.consumedInputsKg().isEmpty());
        assertEquals(1, fullReserve.foodOutputKg().get("food_matrix"), 1e-9);
        assertEquals(1.25, fullReserve.consumedInputsKg().get("harvested_crops"), 1e-9);
        assertEquals(365, 365 + fullReserve.foodOutputKg().get("food_matrix") - 1, 1e-9,
                "The pantry retains the configured 365 days after today's meal");
    }

    @Test
    void processingCapacityRequiresInputsAndAnUnfilledFoodReserve() {
        var craftPolicy = ArtisanConsumerGoodsPolicy.load();
        var noInputs = policy.viableProcessingWorkers(20, Map.of("food_matrix", 1.0),
                Map.of(), Map.of(), craftPolicy, 10);
        var pantryFull = policy.viableProcessingWorkers(20, Map.of("food_matrix", 1.0),
                Map.of("harvested_crops", 100.0), Map.of("food_matrix", 366.0), craftPolicy, 10);
        var workAvailable = policy.viableProcessingWorkers(20, Map.of("food_matrix", 1.0),
                Map.of("harvested_crops", 100.0), Map.of(), craftPolicy, 10);

        assertEquals(0, noInputs.get("food_matrix"));
        assertEquals(0, pantryFull.get("food_matrix"));
        assertEquals(4, workAvailable.get("food_matrix"));
    }

    @Test
    void foodProcessingProtectsCraftInputsForTheWholeArtisanCohort() {
        var craftPolicy = ArtisanConsumerGoodsPolicy.load();
        var stock = policy.availableForFoodProcessing(Map.of("harvested_crops", 100.0,
                "industrial_roundwood", 20.0), craftPolicy, 100);

        assertEquals(71.5, stock.get("harvested_crops"), 1e-9);
        assertEquals(20.0, stock.get("industrial_roundwood"), 1e-9,
                "Unrelated stock remains available for its other activity");
    }

    @Test
    void sufficientSeasonalHarvestCanFillAFullYearOfFoodAfterTheCurrentMeal() {
        var result = policy.processFood(1_000, Map.of("food_matrix", 1.0),
                Map.of("harvested_crops", 10_000.0), Map.of());

        assertEquals(366, result.foodOutputKg().get("food_matrix"), 1e-9);
        assertEquals(365, result.foodOutputKg().get("food_matrix") - 1, 1e-9,
                "After the current day's meal, the reserve covers 365 days");
        assertTrue(result.consumedInputsKg().get("harvested_crops") < 10_000);
    }

    @Test
    void farmingAndProcessingWorkerSharesCanCoverTheCohortHarvest() {
        var route = policy.foodProcessingRoutes().getFirst();
        long cohortWorkers = 10;
        long farmers = Math.round(cohortWorkers * policy.farmerWorkerShare());
        double artisanLand = policy.desiredLandHectares(farmers);
        double annualHarvest = java.util.stream.IntStream.range(0, 365)
                .mapToDouble(day -> policy.harvestKg(day, artisanLand)).sum();
        double annualProcessingCapacity = 365 * cohortWorkers * route.workerShare()
                * route.inputKgPerWorkerDay();
        double annualFoodOutput = annualHarvest * route.foodOutputShare();
        double annualBiomass = annualHarvest * route.residueOutputShare();

        assertEquals(4_500, annualHarvest, 1e-9);
        assertTrue(annualProcessingCapacity >= annualHarvest);
        assertEquals(3_600, annualFoodOutput, 1e-9);
        assertTrue(annualFoodOutput >= cohortWorkers * 365
                * HouseholdNeedsPolicy.load().subsistenceFood().kgPerPersonDay());
        assertEquals(annualHarvest, annualFoodOutput + annualBiomass, 1e-9);
    }

    @Test
    void dataDefinedRoutesCanProcessDistinctFoodStocks() {
        var routes = new java.util.ArrayList<>(policy.foodProcessingRoutes());
        routes.add(new ArtisanFarmingPolicy.FoodProcessingRoute("second_food_input", "second_food_output",
                "second_food_residue", 0.9, 0.1, 4, 0.5, 365));
        var policyWithFish = new ArtisanFarmingPolicy(policy.farmingApplicationId(), policy.farmerProfessionId(),
                policy.cropMaterialId(), routes, policy.landHectaresPerArtisanWorker(), policy.farmerWorkerShare(),
                policy.maximumMarginalLandShare(), policy.annualCropYieldKgPerHectare(),
                policy.harvestStartDay(), policy.harvestSeasonDays());

        var result = policyWithFish.processFood(20, Map.of("food_matrix", 1.0, "second_food_output", 5.0),
                Map.of("harvested_crops", 50.0, "second_food_input", 40.0), Map.of());

        assertEquals(40, result.foodOutputKg().get("food_matrix"), 1e-9);
        assertEquals(36, result.foodOutputKg().get("second_food_output"), 1e-9);
        assertEquals(50, result.consumedInputsKg().get("harvested_crops"), 1e-9);
        assertEquals(40, result.consumedInputsKg().get("second_food_input"), 1e-9);
        assertEquals(4, result.residueOutputKg().get("second_food_residue"), 1e-9);
        assertEquals(12, result.workerDays(), 1e-9);
    }

    @Test
    void foodRoutesCannotConsumeTheSameInputStockTwice() {
        var routes = new java.util.ArrayList<>(policy.foodProcessingRoutes());
        routes.add(new ArtisanFarmingPolicy.FoodProcessingRoute("harvested_crops", "second_food_output",
                "second_food_residue", 0.8, 0.2, 25, 0.5, 365));
        var policyWithSharedInput = new ArtisanFarmingPolicy(policy.farmingApplicationId(),
                policy.farmerProfessionId(), policy.cropMaterialId(), routes,
                policy.landHectaresPerArtisanWorker(), policy.farmerWorkerShare(),
                policy.maximumMarginalLandShare(), policy.annualCropYieldKgPerHectare(),
                policy.harvestStartDay(), policy.harvestSeasonDays());

        var result = policyWithSharedInput.processFood(Map.of("food_matrix", 1L, "second_food_output", 1L),
                Map.of("food_matrix", 1.0, "second_food_output", 1.0),
                Map.of("harvested_crops", 10.0), Map.of());

        assertEquals(10.0, result.consumedInputsKg().get("harvested_crops"), 1e-9);
        assertEquals(8.0, result.foodOutputKg().get("food_matrix"), 1e-9);
        assertTrue(!result.foodOutputKg().containsKey("second_food_output"),
                "A later recipe cannot consume input already used by the first recipe");
    }
}
