package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HouseholdArtisanCustodyTest {
    @Test
    void artisanStocksMoveProportionallyWithEntrantsAndRemainConserved() {
        var employment = new HouseholdEmployment(100, 0, 0, 0, 50, 0.0,
                Map.of("farming", 30L, "fishing", 20L));
        var household = new HouseholdAccount("world", "system", "empire", "human", "farmer",
                200, 0, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment, HouseholdDurables.empty(), HouseholdWater.empty(),
                new HouseholdSkills(0.5, 0.5), 0, 0, 0,
                new HouseholdFoodPantry(Map.of("basic_food", 200.0)),
                new HouseholdArtisanInventory(Map.of("grain", 1_000.0), 20.0));

        var allocation = HouseholdArtisanCustody.allocate("world", Map.of(household.key(), household),
                Map.of("human/farmer/basic", 10L), Map.of());

        assertEquals(200.0, allocation.artisanInputsByRace().get("human").stockKg().get("grain"));
        assertEquals(4.0, allocation.artisanInputsByRace().get("human").farmlandHectares());
        assertEquals(40.0, allocation.artisanFoodByRace().get("human").stockKg().get("basic_food"));
        assertEquals(Map.of("farming", 6L, "fishing", 4L),
                allocation.artisanActivitiesByRace().get("human"));
        assertEquals(Map.of("farming", 24L, "fishing", 16L),
                allocation.sourceActivitiesByHousehold().get(household.key()));
        assertEquals(800.0, allocation.sourceInputsByHousehold().get(household.key()).stockKg().get("grain"));
        assertEquals(16.0, allocation.sourceInputsByHousehold().get(household.key()).farmlandHectares());
        assertEquals(160.0, allocation.sourceFoodByHousehold().get(household.key()).stockKg().get("basic_food"));
    }

    @Test
    void artisanStocksFollowWorkersReturningToFormalEmployment() {
        var employment = new HouseholdEmployment(100, 0, 0, 0, 50, 0.0,
                Map.of("farming", 30L, "fishing", 20L));
        var artisan = new HouseholdAccount("world", "system", "empire", "human", "artisan",
                100, 0, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), employment, HouseholdDurables.empty(), HouseholdWater.empty(),
                new HouseholdSkills(0.5, 0.5), 0, 0, 0,
                new HouseholdFoodPantry(Map.of("basic_food", 200.0)),
                new HouseholdArtisanInventory(Map.of("grain", 1_000.0), 20.0));

        var allocation = HouseholdArtisanCustody.allocate("world", Map.of(artisan.key(), artisan),
                Map.of(), Map.of("human/artisan/industrial_worker/comfortable", 10L));

        assertEquals(100.0, allocation.transferredInputsByRaceProfession()
                .get("human/industrial_worker/comfortable").stockKg().get("grain"));
        assertEquals(2.0, allocation.transferredInputsByRaceProfession()
                .get("human/industrial_worker/comfortable").farmlandHectares());
        assertEquals(20.0, allocation.transferredFoodByRaceProfession()
                .get("human/industrial_worker/comfortable").stockKg().get("basic_food"));
        assertEquals(Map.of("farming", 3L, "fishing", 2L), allocation.transferredActivitiesByRaceProfession()
                .get("human/industrial_worker/comfortable"));
        assertEquals(Map.of("farming", 27L, "fishing", 18L),
                allocation.sourceActivitiesByHousehold().get(artisan.key()));
        assertEquals(900.0, allocation.sourceInputsByHousehold()
                .get(artisan.key()).stockKg().get("grain"));
        assertEquals(180.0, allocation.sourceFoodByHousehold()
                .get(artisan.key()).stockKg().get("basic_food"));
    }
}
