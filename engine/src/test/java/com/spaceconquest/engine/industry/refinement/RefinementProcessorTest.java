package com.spaceconquest.engine.industry.refinement;

import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.Race;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RefinementProcessorTest {

    private RefinementProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new RefinementProcessor();
    }

    @Test
    void testPyrometallurgicalSmeltingGravityConstraint() {
        RefinementRecipe pyroSmelting = refinement("pyro_iron_smelting");
        assertNotNull(pyroSmelting);

        Map<String, Double> mats = pyroSmelting.inputMaterialsKg();

        // Fails in microgravity (0.01 m/s² < 1.0 m/s²)
        RefinementProcessor.RefinementExecutionResult failRes = processor.processRecipeExecution(
                pyroSmelting, mats, pyroSmelting.powerDrawKw(), 0.01, 1
        );
        assertFalse(failRes.isSuccessful());

        // Succeeds on planet (9.81 m/s² > 1.0 m/s²)
        RefinementProcessor.RefinementExecutionResult successRes = processor.processRecipeExecution(
                pyroSmelting, mats, pyroSmelting.powerDrawKw(), 9.81, 1
        );
        assertTrue(successRes.isSuccessful());
        assertEquals(pyroSmelting.outputMaterialsKg(), successRes.producedOutputsKg());
    }

    @Test
    void testMicrogravityNativePlatinumRefiningConstraint() {
        RefinementRecipe zeroGRecipe = refinement("zero_g_platinum");
        assertNotNull(zeroGRecipe);

        Map<String, Double> mats = zeroGRecipe.inputMaterialsKg();

        // The application is restricted to microgravity and fails on a high-gravity world.
        RefinementProcessor.RefinementExecutionResult failRes = processor.processRecipeExecution(
                zeroGRecipe, mats, zeroGRecipe.powerDrawKw(), 9.81, 2
        );
        assertFalse(failRes.isSuccessful());

        // Succeeds in microgravity (0.1 m/s² < 0.5 m/s²).
        RefinementProcessor.RefinementExecutionResult successRes = processor.processRecipeExecution(
                zeroGRecipe, mats, zeroGRecipe.powerDrawKw(), 0.1, 2
        );
        assertTrue(successRes.isSuccessful());
        assertEquals(zeroGRecipe.outputMaterialsKg(), successRes.producedOutputsKg());
    }

    @Test
    void partialWorkforcePowerAndInputsProduceTheAttainableBatchFraction() {
        RefinementRecipe recipe = refinement("alloy_steel");
        var stock = new java.util.HashMap<>(recipe.inputMaterialsKg());
        String primary = recipe.outputMaterialsKg().keySet().iterator().next();
        String limitingInput = stock.keySet().iterator().next();
        var partialPower = processor.processRecipeExecution(recipe, stock,
                recipe.powerDrawKw() * 0.75, 0.8, 9.81, 1);
        var partialCrew = processor.processRecipeExecution(recipe, stock,
                recipe.powerDrawKw() * 0.8, 0.5, 9.81, 1);
        stock.put(limitingInput, stock.get(limitingInput) * 0.5);
        var partialInputs = processor.processRecipeExecution(recipe, stock,
                recipe.powerDrawKw() * 0.8, 0.8, 9.81, 1);

        assertPartialFraction(recipe, primary, partialPower, 0.75);
        assertPartialFraction(recipe, primary, partialCrew, 0.5);
        assertPartialFraction(recipe, primary, partialInputs, 0.5);
        assertEquals(0.5, partialInputs.consumedInputsKg().get(limitingInput)
                / recipe.inputMaterialsKg().get(limitingInput), 1e-9);
    }

    private void assertPartialFraction(RefinementRecipe recipe, String output,
                                      RefinementProcessor.RefinementExecutionResult result, double fraction) {
        assertTrue(result.isSuccessful());
        assertEquals(recipe.outputMaterialsKg().get(output) * fraction, result.producedOutputsKg().get(output), 1e-9);
        assertEquals(recipe.powerDrawKw() * fraction, result.powerConsumedKw(), 1e-9);
    }

    private RefinementRecipe refinement(String applicationId) {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(applicationId);
        assertNotNull(recipe);
        return recipe.factory().refinement(applicationId, recipe);
    }

    @Test
    void testStandardOfLivingSatisfactionAndHiveMindImmunity() {
        Race human = new Race(
                "human", "Human", "Carbon-based humanoid", 1.0, 1.0, "Individualist",
                9.81, 293.15, "Carbon", "Oxygen", 18, 50, "Organic", "Diverse", 80
        );
        Population pop = new Population("human", Map.of(30, 100000L)); // 100k pop

        // 100k pop needs 5,000 kg consumer goods (50kg per 1,000 citizens)
        RefinementProcessor.StandardOfLivingResult goodResult = processor.evaluateStandardOfLiving(pop, human, 5000.0);
        assertTrue(goodResult.satisfactionIndex() >= 1.0);
        assertTrue(goodResult.happinessModifier() > 0.0);
        assertTrue(goodResult.crimeModifier() < 0.0);

        // Hive mind society has 0 consumer goods demand and neutral modifiers
        Race hiveRace = new Race(
                "hive_insect", "Chitinous Hive", "Insectoid hive mind", 0.8, 1.5, "Hive mind",
                9.81, 298.15, "Carbon", "Oxygen", 1, 100, "Organic", "Simple", 50
        );
        RefinementProcessor.StandardOfLivingResult hiveResult = processor.evaluateStandardOfLiving(pop, hiveRace, 0.0);
        assertEquals(1.0, hiveResult.satisfactionIndex());
        assertEquals(0.0, hiveResult.happinessModifier());
        assertEquals(0.0, hiveResult.crimeModifier());
    }
}
