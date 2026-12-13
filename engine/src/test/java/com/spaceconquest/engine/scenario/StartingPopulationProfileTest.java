package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.Population;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StartingPopulationProfileTest {
    @Test
    void openingPopulationUsesEverySingleYearAgeAndPreservesTotal() {
        StartingPopulationProfile profile = StartingPopulationProfile.load();
        long total = 8_300_000_000L;

        Population population = profile.createPopulation("human", total);

        assertEquals(total, population.totalCount());
        assertEquals(101, population.ageGroups().size());
        assertEquals(0, population.ageGroups().keySet().stream().min(Integer::compareTo).orElseThrow());
        assertEquals(100, population.ageGroups().keySet().stream().max(Integer::compareTo).orElseThrow());
        assertTrue(population.ageGroups().get(8) > population.ageGroups().get(80));
        double age70DisabilityRate = (double) population.disabledAgeGroups().get(70) / population.ageGroups().get(70);
        double age20DisabilityRate = (double) population.disabledAgeGroups().get(20) / population.ageGroups().get(20);
        assertTrue(age70DisabilityRate > age20DisabilityRate);
        long children = population.ageGroups().entrySet().stream().filter(entry -> entry.getKey() <= 14)
                .mapToLong(java.util.Map.Entry::getValue).sum();
        long workingAge = population.ageGroups().entrySet().stream()
                .filter(entry -> entry.getKey() >= 15 && entry.getKey() <= 59)
                .mapToLong(java.util.Map.Entry::getValue).sum();
        long olderAdults = population.ageGroups().entrySet().stream().filter(entry -> entry.getKey() >= 60)
                .mapToLong(java.util.Map.Entry::getValue).sum();
        assertEquals(Math.round(total * 0.247), children);
        assertEquals(Math.round(total * 0.605), workingAge);
        assertEquals(total - children - workingAge, olderAdults);
    }

    @Test
    void disabilityIncidenceWeightsFollowAgeBandsAgainstWeightedBaseline() {
        StartingPopulationProfile profile = StartingPopulationProfile.load();

        assertTrue(profile.disabilityIncidenceWeight(70) > profile.disabilityIncidenceWeight(20));
        assertTrue(profile.disabilityIncidenceWeight(20) > profile.disabilityIncidenceWeight(8));
    }
}
