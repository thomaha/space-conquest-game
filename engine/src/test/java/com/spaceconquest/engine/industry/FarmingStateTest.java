package com.spaceconquest.engine.industry;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FarmingStateTest {
    @Test
    void legacyUnscheduledStandingCropCanBeHarvested() {
        var state = new FarmingState("industrial_soil_cultivation", 0, 0, 1);

        assertTrue(state.mature(119, IndustryRecipeCatalog.find("industrial_soil_cultivation").farming()));
        assertEquals(1, state.harvestableOutputBatches(119), 1e-9);
    }

    @Test
    void cropInstallmentsMatureAndHarvestIndependently() {
        var definition = IndustryRecipeCatalog.find("industrial_soil_cultivation").farming();
        var state = FarmingState.empty().cultivate("industrial_soil_cultivation", 1, 2, definition.growingDays())
                .cultivate("industrial_soil_cultivation", 2, 1, definition.growingDays());

        assertFalse(state.mature(119, definition));
        assertEquals(2, state.harvestableBatches(120, definition), 1e-9);
        var afterFirstHarvest = state.harvested(120, definition);
        assertEquals(1, afterFirstHarvest.cultivatedBatches(), 1e-9);
        assertFalse(afterFirstHarvest.mature(120, definition));
        assertTrue(afterFirstHarvest.mature(121, definition));
        assertEquals(1, afterFirstHarvest.harvestableBatches(121, definition), 1e-9);
    }

    @Test
    void fertilizerShortageReducesYieldWithoutBlockingCultivation() {
        var recipe = IndustryRecipeCatalog.find("industrial_soil_cultivation");
        var required = recipe.requiredInputsKg();
        assertTrue(required.containsKey("field_crop_seed_stock"));
        assertFalse(required.containsKey("urea_fertilizer"));
        assertFalse(required.containsKey("ammonium_nitrate_fertilizer"));

        var definition = recipe.farming();
        double noFertilizer = definition.yieldMultiplier(recipe.inputsKg(), java.util.Map.of(), 1);
        double partial = definition.yieldMultiplier(recipe.inputsKg(),
                java.util.Map.of("urea_fertilizer", recipe.inputsKg().get("urea_fertilizer")), 1);
        double complete = definition.yieldMultiplier(recipe.inputsKg(), recipe.farming().yieldInputWeights().keySet()
                .stream().collect(java.util.stream.Collectors.toMap(id -> id,
                        id -> recipe.inputsKg().get(id))), 1);
        assertEquals(0.5, noFertilizer, 1e-9);
        assertTrue(partial > noFertilizer && partial < complete);
        assertEquals(1.0, complete, 1e-9);

        var crop = FarmingState.empty().cultivate(recipe.applicationId(), 1, 2,
                definition.growingDays(), noFertilizer);
        assertEquals(1.0, crop.harvestableOutputBatches(definition.growingDays()), 1e-9);
        assertEquals(2.0, crop.harvestableBatches(definition.growingDays(), definition), 1e-9);
    }

    @Test
    void everyFertilizedCropApplicationUsesOptionalYieldInputs() {
        for (String application : java.util.List.of("industrial_soil_cultivation",
                "industrial_biomass_cultivation", "automated_biosphere_macro_farms",
                "hydroponic_growth_arrays", "fully_automated_hydroponic_growth_arrays")) {
            var recipe = IndustryRecipeCatalog.find(application);
            assertTrue(recipe != null && recipe.farming() != null, application);
            assertFalse(recipe.farming().yieldInputWeights().isEmpty(), application);
            for (String nutrient : recipe.farming().yieldInputWeights().keySet()) {
                assertTrue(recipe.inputsKg().containsKey(nutrient), application + " declares " + nutrient);
                assertFalse(recipe.requiredInputsKg().containsKey(nutrient), application + " can operate without " + nutrient);
            }
            assertEquals(0.5, recipe.farming().yieldMultiplier(recipe.inputsKg(), java.util.Map.of(), 1), 1e-9, application);
        }
    }
}
