package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HouseholdAccountAggregationTest {
    @Test
    void mergedIncomeTierPreservesWorkersSavingsAndArtisanStocks() {
        var first = artisanAccount(100, 200, Map.of("farming", 30L), "grain", 1_000, 20)
                .withIncomeStatus(new HouseholdIncomeStatus("basic", List.of(10.0), List.of(), List.of(), 30, 2));
        var second = artisanAccount(100, 100, Map.of("fishing", 20L), "fish", 500, 10)
                .withIncomeStatus(new HouseholdIncomeStatus("basic", List.of(20.0), List.of(), List.of(), 30, 3));

        var merged = HouseholdAccountAggregation.coalesce(List.of(first, second)).getFirst();

        assertEquals(200, merged.headcount());
        assertEquals(300, merged.savingsCredits());
        assertEquals(50, merged.employment().artisanWorkers());
        assertEquals(Map.of("farming", 30L, "fishing", 20L), merged.employment().artisanActivityWorkers());
        assertEquals(Map.of("grain", 1_000.0, "fish", 500.0), merged.artisanInventory().stockKg());
        assertEquals(30, merged.artisanInventory().farmlandHectares());
        assertEquals(15.0, merged.incomeStatus().recentDailyIncomePerResidentCredits().getFirst());
        assertEquals(5.0, merged.incomeStatus().dividendIncomeCredits());
    }

    private HouseholdAccount artisanAccount(long residents, double savings, Map<String, Long> activities,
            String material, double stockKg, double farmland) {
        return new HouseholdAccount("world", "system", "empire", "human", "artisan", residents,
                savings, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(),
                new HouseholdEmployment(residents / 2, 0, 0, 0,
                        activities.values().stream().mapToLong(Long::longValue).sum(), 0, activities),
                HouseholdDurables.empty(), HouseholdWater.empty(), new HouseholdSkills(0.5, 0.5),
                0, 0, 0, new HouseholdFoodPantry(Map.of("food_matrix", 500.0)),
                new HouseholdArtisanInventory(Map.of(material, stockKg), farmland));
    }
}
