package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.ProductionWork;
import com.spaceconquest.engine.market.FacilitySupplyPricing;
import com.spaceconquest.engine.market.SupplyLeadTimes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpeningFarmSeederTest {
    @Test
    void cropCoproductDemandDoesNotDriveOpeningCultivation() {
        var recipe = IndustryRecipeCatalog.find("industrial_soil_cultivation");

        assertTrue(recipe.primaryOutputMaterials().contains("food_matrix"));
        assertFalse(recipe.primaryOutputMaterials().contains("harvested_crops"),
                "Harvested crops are a coproduct of the fresh-food cultivation route");
        assertFalse(recipe.primaryOutputMaterials().contains("agricultural_biomass"));
    }

    @Test
    void demandedPastureAndForestryHaveOpeningHarvestsWithoutPreseedingLivestock() throws Exception {
        var initial = new GalaxyGenerator(42L).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var engine = new SpaceConquestEngine(42L);
        engine.applyGameState(initial);
        engine.stepTurn();
        var state = engine.getGameState();

        assertTrue(produced(state, "managed_pasture_forage", "pasture_forage") > 0,
                "Established pasture should not wait a full growing cycle for its first harvest");
        assertTrue(produced(state, "managed_forestry", "industrial_roundwood") > 0,
                "Mature forest should not wait a full growing cycle for its first harvest");
        assertTrue(state.industryAccounts().stream().filter(account -> state.industrialFacilities().stream()
                        .anyMatch(facility -> facility.id().equals(account.facilityId())
                                && facility.applicationId().equals("livestock_food_production")))
                        .allMatch(account -> account.farmingState().cultivatedBatches() == 0),
                "Livestock must not receive a year of cost-free standing crop harvests");
    }

    @Test
    void openingStandingCropsDoNotExceedInstalledFarmCapacity() throws Exception {
        var state = new GalaxyGenerator(42L).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);

        for (var farm : state.industrialFacilities()) {
            var recipe = IndustryRecipeCatalog.find(farm.applicationId());
            if (recipe == null || recipe.farming() == null || recipe.work() == null) continue;
            var account = state.industryAccounts().stream()
                    .filter(value -> value.facilityId().equals(farm.id())).findFirst().orElseThrow();
            if (!java.util.Set.of("SOIL_CULTIVATION", "FIBER_CULTIVATION", "FORESTRY")
                    .contains(recipe.work().processType())) continue;
            boolean hasDemandedOutput = state.commercialHubs().stream()
                    .filter(hub -> hub.entityId().equals(farm.planetId()))
                    .flatMap(hub -> recipe.outputsKg().keySet().stream().map(hub.activeOrders()::get))
                    .filter(java.util.Objects::nonNull).anyMatch(order -> order.demandKg() > 0);
            if (hasDemandedOutput) {
                assertTrue(account.farmingState().cultivatedBatches() > 0,
                        farm.applicationId() + " should open with established standing production for demanded output");
            }
            if (account.farmingState().cultivatedBatches() == 0) continue;
            double seededBatchesPerDay = account.farmingState().cultivatedBatches()
                    / recipe.farming().growingDays();
            double ratedBatchesPerDay = ProductionWork.nominalBatches(state, farm, recipe);

            assertTrue(seededBatchesPerDay <= ratedBatchesPerDay + 1e-6,
                    farm.applicationId() + " opening crop rate exceeds installed capacity");
        }
    }

    @Test
    void openingFoodBufferDoesNotDuplicateTheStandingCropCycle() throws Exception {
        var state = new GalaxyGenerator(42L).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var home = state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> !planet.populations().isEmpty())
                .max(java.util.Comparator.comparingLong(planet -> planet.populations().stream()
                        .mapToLong(com.spaceconquest.engine.Population::totalCount).sum())).orElseThrow();
        var hub = state.commercialHubs().stream().filter(value -> value.entityId().equals(home.id())).findFirst().orElseThrow();
        var food = hub.activeOrders().get("food_matrix");

        assertTrue(food.supplyKg() <= food.demandKg()
                * com.spaceconquest.engine.scenario.StartingEconomySetup.load().liveChainReserveDays() + 1e-6,
                "standing crop harvest already covers the growth cycle; market inventory should use its normal reserve");
    }

    @Test
    void staggeredOpeningHarvestsDoNotImposeAFullGrowingCycleMarketLead() throws Exception {
        var state = new GalaxyGenerator(42L).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var home = state.solarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> !planet.populations().isEmpty())
                .max(java.util.Comparator.comparingLong(planet -> planet.populations().stream()
                        .mapToLong(com.spaceconquest.engine.Population::totalCount).sum())).orElseThrow();
        var hub = state.commercialHubs().stream().filter(value -> value.entityId().equals(home.id()))
                .findFirst().orElseThrow();

        var localLeadTimes = SupplyLeadTimes.local(state, hub);
        assertTrue(localLeadTimes.getOrDefault("harvested_crops", 0.0) <= 1,
                "Opening crop cohorts already provide staggered near-term harvests");
        assertTrue(FacilitySupplyPricing.offers(state, hub, .1).stream()
                        .filter(offer -> offer.materialId().equals("harvested_crops"))
                        .allMatch(offer -> offer.deliveryDays() <= 1),
                "Farm quotes should use their next scheduled harvest, not the full crop growth duration");
    }

    @Test
    void openingStandingHarvestsShareTheAvailableRenewableInputQuota() throws Exception {
        var state = new GalaxyGenerator(42L).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var available = new java.util.HashMap<String, Double>();
        state.wildResourceStocks().forEach(stock -> available.merge(stock.bodyId() + "\u0000" + stock.resourceId(),
                stock.dailyHarvestRemainingKg(), Double::sum));
        var reserved = new java.util.HashMap<String, Double>();
        for (var facility : state.industrialFacilities()) {
            var recipe = IndustryRecipeCatalog.find(facility.applicationId());
            if (recipe == null || recipe.farming() == null || recipe.work() == null) continue;
            var account = state.industryAccounts().stream()
                    .filter(value -> value.facilityId().equals(facility.id())).findFirst().orElseThrow();
            if (account.farmingState().cultivatedBatches() <= 0) continue;
            double batchesPerDay = account.farmingState().cultivatedBatches() / recipe.farming().growingDays();
            recipe.inputSources().stream().filter(input -> input.source()
                    == com.spaceconquest.engine.industry.ProcessInput.Source.WILD_RESOURCE_STOCK)
                    .forEach(input -> reserved.merge(facility.planetId() + "\u0000" + input.materialId(),
                            batchesPerDay * input.kgPerBatch(), Double::sum));
        }

        reserved.forEach((key, amount) -> assertTrue(amount <= available.getOrDefault(key, 0.0) + 1e-6,
                "Opening standing harvests exceed the renewable input quota for " + key));
    }

    private double produced(com.spaceconquest.engine.GameState state, String application, String output) {
        return state.industrialFacilities().stream().filter(facility -> facility.applicationId().equals(application))
                .mapToDouble(facility -> state.industryAccounts().stream()
                        .filter(account -> account.facilityId().equals(facility.id())).findFirst()
                        .map(account -> account.producedKg().getOrDefault(output, 0.0)).orElse(0.0))
                .sum();
    }

}
