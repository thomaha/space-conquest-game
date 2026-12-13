package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArtisanWorkdayAllocationTest {
    @Test
    void allocatesWholeWorkersWithoutSplittingSameDayActivities() {
        var allocation = new ArtisanWorkdayAllocation(Map.of(
                "smallholder_farming", 0.7,
                "artisanal_fishing", 0.2));

        assertEquals(700, allocation.workersByActivity(1_000).get("smallholder_farming"));
        assertEquals(200, allocation.workersByActivity(1_000).get("artisanal_fishing"));
        assertEquals(0.1, allocation.unallocatedWorkerShare(), 1e-9);
    }

    @Test
    void largestRemainderNeverAssignsMorePeopleThanTheAvailablePool() {
        var allocation = new ArtisanWorkdayAllocation(Map.of("fishing", 0.15, "forestry", 0.25,
                "hunting", 0.15, "mining", 0.05, "farming", 0.4));
        var workers = allocation.workersByActivity(7);

        assertEquals(7, workers.values().stream().mapToLong(Long::longValue).sum());
        assertEquals(2, workers.get("forestry"));
        assertEquals(1, workers.get("fishing"));
    }

    @Test
    void rejectsActivitySharesThatExceedTheAvailableCohort() {
        assertThrows(IllegalArgumentException.class, () -> new ArtisanWorkdayAllocation(Map.of(
                "smallholder_farming", 0.8,
                "artisanal_fishing", 0.3)));
    }

    @Test
    void combinesConfiguredHouseholdProductionSharesWithinOneWorkday() {
        var allocation = ArtisanWorkdayAllocation.householdProduction(
                ArtisanFarmingPolicy.load(), ArtisanConsumerGoodsPolicy.load());

        assertEquals(0.5, allocation.workerShareByActivity().get("farming"), 1e-9);
        assertEquals(0.1, allocation.workerShareByActivity().get("food_processing:food_matrix"), 1e-9);
        assertEquals(0.1, allocation.workerShareByActivity().get("consumer_goods"), 1e-9);
        assertEquals(0.25, allocation.workerShareByActivity().get("forestry"), 1e-9);
        assertEquals(0.05, allocation.unallocatedWorkerShare(), 1e-9);
    }

    @Test
    void includesMiningSideWorkWithoutExceedingTheDailyWorkday() {
        var allocation = ArtisanWorkdayAllocation.householdProduction(
                ArtisanFarmingPolicy.load(), ArtisanConsumerGoodsPolicy.load(),
                ArtisanForestryPolicy.load(), ArtisanMiningPolicy.load());

        assertEquals(0.05, allocation.workerShareByActivity().get("mining"), 1e-9);
        assertEquals(0, allocation.unallocatedWorkerShare(), 1e-9);
    }

    @Test
    void mixedHarvestActivitiesAllocateDistinctWorkerCohortsWithoutOverbooking() {
        var allocation = ArtisanWorkdayAllocation.mixedHousehold(ArtisanFarmingPolicy.load(),
                ArtisanConsumerGoodsPolicy.load(), ArtisanForestryPolicy.load(), ArtisanHuntingPolicy.load(),
                ArtisanMiningPolicy.load(), ArtisanFishingPolicy.load(), true, true, true, true, true);

        assertEquals(1, allocation.workerShareByActivity().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertTrue(allocation.workerShare("fishing") > 0);
        assertTrue(allocation.workerShare("forestry") < ArtisanForestryPolicy.load().workerShare());
        assertTrue(allocation.workerShare("mining") < ArtisanMiningPolicy.load().workerShare());
    }

    @Test
    void redistributesWorkersFromCappedActivityToOtherEligibleActivities() {
        var allocation = new ArtisanWorkdayAllocation(Map.of("farming", 0.5, "fishing", 0.5));

        var workers = allocation.workersByActivity(8, Map.of("farming", 1L, "fishing", 8L));

        assertEquals(1, workers.get("farming"));
        assertEquals(7, workers.get("fishing"));
        assertEquals(8, workers.values().stream().mapToLong(Long::longValue).sum());
    }

    @Test
    void leavesWorkersUnassignedWhenAllEligibleActivitiesAreAtCapacity() {
        var allocation = new ArtisanWorkdayAllocation(Map.of("farming", 0.5, "fishing", 0.5));

        var workers = allocation.workersByActivity(8, Map.of("farming", 1L, "fishing", 2L));

        assertEquals(1, workers.get("farming"));
        assertEquals(2, workers.get("fishing"));
        assertEquals(3, workers.values().stream().mapToLong(Long::longValue).sum());
    }
}
