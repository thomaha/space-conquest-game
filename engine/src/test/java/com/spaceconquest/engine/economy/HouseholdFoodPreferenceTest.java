package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HouseholdFoodPreferenceTest {
    @Test
    void basicHouseholdsRetainConfiguredOptionalFoodDemandAlongsideAnimalFood() {
        var policy = HouseholdNeedsPolicy.load();
        var physiology = Map.of(policy.qualityFoodEligibilityMaterial(), 1.0);

        assertEquals(0.09, policy.foodKgForStratum(false, "basic", 1, physiology), 1e-9);
        assertEquals(0.03, policy.foodKgForStratum(true, "basic", 1, physiology), 1e-9);
        assertEquals(0.27, policy.animalSourceKgForStratum("basic", 1, physiology), 1e-9);
    }
}
