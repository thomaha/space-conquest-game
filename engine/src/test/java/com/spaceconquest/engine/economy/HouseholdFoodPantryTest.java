package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HouseholdFoodPantryTest {
    @Test
    void pantryIsPersistentAcrossUnrelatedHouseholdUpdates() {
        var pantry = new HouseholdFoodPantry(Map.of("food_matrix", 180.0, "animal_source_food", 25.0));
        var account = new HouseholdAccount("world", "system", "empire", "human", "farmer", 100,
                500, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none(), HouseholdDurables.empty())
                .withFoodPantry(pantry);

        assertEquals(pantry, account.withSavingsCredits(450).foodPantry());
        assertEquals(pantry, account.withWater(HouseholdWater.empty()).foodPantry());
    }

    @Test
    void rejectsInvalidPantryQuantities() {
        assertThrows(IllegalArgumentException.class,
                () -> new HouseholdFoodPantry(Map.of("food_matrix", -1.0)));
    }
}
