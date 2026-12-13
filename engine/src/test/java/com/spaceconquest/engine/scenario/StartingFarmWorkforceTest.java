package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StartingFarmWorkforceTest {
    @Test
    void farmStaffingUsesItsApplicationTierCapacity() {
        var setup = StartingEconomySetup.load();
        var farm = setup.facilitiesFor(GameStartScenario.PRE_SPACE_FLIGHT).stream()
                .filter(item -> "farm".equals(item.job())).findFirst().orElseThrow();
        var recipe = IndustryRecipeCatalog.find(farm.application());
        int tier = setup.tier(GameStartScenario.PRE_SPACE_FLIGHT);
        double perWorkerKgPerDay = recipe.outputsKg().get("food_matrix")
                / recipe.farming().growingDays() / recipe.work().equipment().referenceOperators();
        double actualTierCapacity = Math.pow(recipe.infrastructure().tierCapacityMultiplier(), tier - 1);
        int expectedWorkers = (int) Math.ceil(1_000_000_000.0 * setup.workforceSafetyMargin()
                / (perWorkerKgPerDay * actualTierCapacity));

        var jobs = StartingWorkforcePlanner.plan(setup, GameStartScenario.PRE_SPACE_FLIGHT, tier,
                Map.of("food_matrix", 1_000_000_000.0),
                new StartingWorkforcePlanner.HouseholdProduction(Map.of(), Map.of()), List.of(farm));

        assertEquals(expectedWorkers, jobs.get("farm"));
        assertTrue(jobs.get("farm") > Math.ceil(expectedWorkers / setup.tierThroughputMultiplier()),
                "farm jobs must not assume generic tier capacity absent from its recipe data");
    }
}
