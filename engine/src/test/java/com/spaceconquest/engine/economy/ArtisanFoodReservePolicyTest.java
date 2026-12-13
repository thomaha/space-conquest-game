package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ArtisanFoodReservePolicyTest {
    private final ArtisanFoodReservePolicy policy = ArtisanFoodReservePolicy.load();

    @Test
    void seasonalHarvestFillsYearHouseholdReserveBeforeSale() {
        var plan = policy.allocate(Map.of("food_matrix", 10.0), Map.of("food_matrix", 200.0),
                Map.of("food_matrix", 1.0), Map.of());

        assertEquals(200, plan.retainedForHouseholdKg().get("food_matrix"), 1e-9);
        assertEquals(0, plan.saleableSurplusKg().getOrDefault("food_matrix", 0.0), 1e-9);
    }

    @Test
    void sellsOnlyHarvestAboveHouseholdAndRealProcessingReserves() {
        var plan = policy.allocate(Map.of("food_matrix", 365.0, "harvested_crops", 5.0),
                Map.of("food_matrix", 100.0, "harvested_crops", 30.0),
                Map.of("food_matrix", 1.0), Map.of("harvested_crops", 20.0));

        assertEquals(1, plan.retainedForHouseholdKg().get("food_matrix"), 1e-9);
        assertEquals(99, plan.saleableSurplusKg().get("food_matrix"), 1e-9);
        assertEquals(15, plan.retainedForProcessingKg().get("harvested_crops"), 1e-9);
        assertEquals(15, plan.saleableSurplusKg().get("harvested_crops"), 1e-9);
    }

    @Test
    void processingDemandDoesNotReserveCropWhenThereIsNoPlannedDemand() {
        var plan = policy.allocate(Map.of(), Map.of("harvested_crops", 25.0), Map.of(), Map.of());

        assertEquals(25, plan.saleableSurplusKg().get("harvested_crops"), 1e-9);
        assertEquals(0, plan.retainedForProcessingKg().getOrDefault("harvested_crops", 0.0), 1e-9);
    }

    @Test
    void householdRetentionStopsAtItsAnnualNeedAndHonorsOutputShare() {
        assertEquals(201, policy.householdRetentionKg(300, 1, 165, 1), 1e-9);
        assertEquals(150, policy.householdRetentionKg(300, 1, 165, 0.5), 1e-9);
        assertEquals(1, policy.householdRetentionKg(300, 1, 365, 1), 1e-9);
    }

    @Test
    void retainedCatchReplacesTodaysAnimalFoodAndLeavesTheFullAnnualReserve() {
        double retained = policy.householdRetentionKg(10, 2, 730, 1);

        assertEquals(2, retained, 1e-9);
        assertEquals(730, 730 + retained - 2, 1e-9);
    }
}
