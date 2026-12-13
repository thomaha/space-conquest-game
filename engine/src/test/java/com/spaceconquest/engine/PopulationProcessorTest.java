package com.spaceconquest.engine;

import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.TreeMap;
import static org.junit.jupiter.api.Assertions.*;

public class PopulationProcessorTest {

    @Test
    void organicSubsistenceUsesConfiguredDailyStapleRation() {
        PopulationProcessor processor = new PopulationProcessor();
        Race human = new Race("human", "Human", "", 1.0, 1.0, "Individualist", 1.0,
                288.0, "Carbon", "Oxygen", 15, 45, "Organic", "Diverse", 85);

        assertEquals(600.0, processor.calculateDailyNutrientRequirements(1_000, human).get("food_matrix"));
    }

    @Test
    public void testPopulationAging() {
        PopulationProcessor processor = new PopulationProcessor();
        Race human = new Race("human", "Human", "", 1.0, 1.0, "Individualist", 1.0, 288.0, "Carbon", "Oxygen", 15, 45, "Organic", "Diverse", 85);
        
        Map<Integer, Long> ageGroups = new TreeMap<>();
        ageGroups.put(20, 1000L); // 1000 people aged 20
        Population pop = new Population("human", ageGroups);
        
        // Advance 10 years
        Population futurePop = processor.advanceYears(pop, human, 10);
        
        // Age 20 becomes age 30
        assertTrue(futurePop.ageGroups().containsKey(30));
        long agedCount = futurePop.ageGroups().get(30);
        assertTrue(agedCount < 1000 && agedCount > 900, "Should have some deaths but mostly survivors: " + agedCount);
        
        // Should have newborns at age 0
        assertTrue(futurePop.ageGroups().containsKey(0));
        assertTrue(futurePop.ageGroups().get(0) > 0);
    }

    @Test
    public void testMortality() {
        PopulationProcessor processor = new PopulationProcessor();
        Race human = new Race("human", "Human", "", 1.0, 1.0, "Individualist", 1.0, 288.0, "Carbon", "Oxygen", 15, 45, "Organic", "Diverse", 85);
        
        Map<Integer, Long> ageGroups = new TreeMap<>();
        ageGroups.put(160, 1000L); // 1000 people aged 160
        Population pop = new Population("human", ageGroups);
        
        // Advance 20 years
        Population futurePop = processor.advanceYears(pop, human, 20);
        
        // At age 180 (more than 2x natural lifespan of 85 = 170), they should all be dead
        assertNull(futurePop.ageGroups().get(180));
    }

    @Test
    void smallCohortsDoNotLosePeopleToRoundedFractionalAnnualMortality() {
        PopulationProcessor processor = new PopulationProcessor();
        Race human = new Race("human", "Human", "", 1.0, 1.0, "Individualist", 1.0,
                288.0, "Carbon", "Oxygen", 15, 45, "Organic", "Diverse", 85);
        Population crew = new Population("human", Map.of(25, 6L));

        Population afterOneYear = processor.advanceYears(crew, human, 1, 1, java.util.List.of(), 0.0, 0.0);

        assertEquals(6, afterOneYear.totalCount(),
                "annual mortality below one person must not floor away an entire small cohort");
    }

    @Test
    public void sustainedShortageReducesSurvivalAndBirths() {
        PopulationProcessor processor = new PopulationProcessor();
        Race human = new Race("human", "Human", "", 1.0, 1.0, "Individualist", 1.0,
                288.0, "Carbon", "Oxygen", 15, 45, "Organic", "Diverse", 85);
        Population population = new Population("human", Map.of(25, 1_000_000L));

        Population healthy = processor.advanceYears(population, human, 1);
        Population deprived = processor.advanceYears(population, human, 1, 1, java.util.List.of(), 1.0);

        assertTrue(deprived.ageGroups().get(26) < healthy.ageGroups().get(26));
        assertTrue(deprived.ageGroups().get(0) < healthy.ageGroups().get(0));
    }

    @Test
    void absentHealthcareAddsDeathsAndDisabilityAcrossAgeGroups() {
        PopulationProcessor processor = new PopulationProcessor();
        Race human = new Race("human", "Human", "", 1.0, 1.0, "Individualist", 1.0,
                288.0, "Carbon", "Oxygen", 15, 45, "Organic", "Diverse", 85);
        Population population = new Population("human", Map.of(0, 100_000L, 25, 500_000L, 80, 500_000L));

        Population covered = processor.advanceYears(population, human, 1, 1, java.util.List.of(), 0.0, 1.0);
        Population unserved = processor.advanceYears(population, human, 1, 1, java.util.List.of(), 0.0, 0.0);

        assertTrue(unserved.totalCount() < covered.totalCount());
        assertTrue(unserved.disabledCount() > 0);
        assertTrue(unserved.disabledAgeGroups().getOrDefault(1, 0L) > 0);
        assertTrue(unserved.disabledAgeGroups().getOrDefault(26, 0L) > 0);
        assertTrue(unserved.disabledAgeGroups().getOrDefault(81, 0L) > 0);
        assertTrue(covered.disabledCount() > 0);
        assertTrue(unserved.disabledCount() > covered.disabledCount());
    }

    @Test
    void healthcareCoverageScalesAgeWeightedDisabilityIncidence() {
        PopulationProcessor processor = new PopulationProcessor();
        Race human = new Race("human", "Human", "", 1.0, 1.0, "Individualist", 1.0,
                288.0, "Carbon", "Oxygen", 15, 45, "Organic", "Diverse", 85);
        Population population = new Population("human", Map.of(5, 1_000_000L,
                30, 1_000_000L, 70, 1_000_000L));

        Population noCare = processor.advanceYears(population, human, 1, 1, java.util.List.of(), 0, 0);
        Population partialCare = processor.advanceYears(population, human, 1, 1, java.util.List.of(), 0, 0.5);
        Population fullCare = processor.advanceYears(population, human, 1, 1, java.util.List.of(), 0, 1);

        long childNewDisability = noCare.disabledAgeGroups().get(6);
        long workingAgeNewDisability = noCare.disabledAgeGroups().get(31);
        long olderNewDisability = noCare.disabledAgeGroups().get(71);
        assertTrue(childNewDisability < workingAgeNewDisability);
        assertTrue(workingAgeNewDisability < olderNewDisability);
        assertTrue(fullCare.disabledCount() > 0);
        assertTrue(partialCare.disabledCount() > fullCare.disabledCount());
        assertTrue(noCare.disabledCount() > partialCare.disabledCount());
    }

    @Test
    void sustainedSanitationExposureRaisesDisabilityIncidence() {
        PopulationProcessor processor = new PopulationProcessor();
        Race human = new Race("human", "Human", "", 1.0, 1.0, "Individualist", 1.0,
                288.0, "Carbon", "Oxygen", 15, 45, "Organic", "Diverse", 85);
        Population population = new Population("human", Map.of(5, 1_000_000L,
                30, 1_000_000L, 70, 1_000_000L));

        Population clean = processor.advanceYears(population, human, 1, 1, java.util.List.of(), 0, 1, 0);
        Population unsanitary = processor.advanceYears(population, human, 1, 1,
                java.util.List.of(), 0, 1, 0.25);

        assertTrue(unsanitary.totalCount() < clean.totalCount());
        assertTrue(unsanitary.disabledCount() > clean.disabledCount());
    }
}
