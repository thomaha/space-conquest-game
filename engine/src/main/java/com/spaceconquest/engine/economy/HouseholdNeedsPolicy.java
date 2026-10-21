package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.*;
import java.io.*;
import java.util.*;

/** Requirement groups and provisional game coefficients, separate from industrial recipes. */
public record HouseholdNeedsPolicy(Set<String> nutrientMaterials, String waterMaterialId,
        String qualityFoodEligibilityMaterial, Food basicFood, Food luxuryFood, Mortality mortality) {
    public record Food(String materialId, Map<String, Double> kgPerPersonDay) {
        public Food {
            kgPerPersonDay = Map.copyOf(kgPerPersonDay);
            if (materialId == null || materialId.isBlank() || kgPerPersonDay.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0))
                throw new IllegalArgumentException("Invalid household food requirement");
        }
    }
    public record Mortality(double severeCoverageThreshold, int foodGraceDays, int waterGraceDays,
                            double foodDailyDeathFraction, double waterDailyDeathFraction) {
        public Mortality {
            if (!fraction(severeCoverageThreshold) || severeCoverageThreshold == 0 || foodGraceDays < 0 || waterGraceDays < 0
                    || !fraction(foodDailyDeathFraction) || !fraction(waterDailyDeathFraction))
                throw new IllegalArgumentException("Invalid subsistence mortality policy");
        }
    }
    public HouseholdNeedsPolicy {
        nutrientMaterials = Set.copyOf(nutrientMaterials);
        if (nutrientMaterials.isEmpty() || waterMaterialId == null || qualityFoodEligibilityMaterial == null
                || basicFood == null || luxuryFood == null || mortality == null
                || nutrientMaterials.contains(waterMaterialId) || basicFood.materialId().equals(luxuryFood.materialId())
                || nutrientMaterials.contains(basicFood.materialId()) || nutrientMaterials.contains(luxuryFood.materialId()))
            throw new IllegalArgumentException("Invalid household need groups");
    }
    private static boolean fraction(double v) { return Double.isFinite(v) && v >= 0 && v <= 1; }
    public Map<String, Double> subsistence(Map<String, Double> requirements) {
        var result = new TreeMap<String, Double>();
        requirements.forEach((id, kg) -> { if (nutrientMaterials.contains(id) || waterMaterialId.equals(id)) result.put(id, kg); });
        return Map.copyOf(result);
    }
    public double foodKg(boolean luxury, String profession, long people, Map<String, Double> physiology) {
        if (!physiology.containsKey(qualityFoodEligibilityMaterial)) return 0;
        var food = luxury ? luxuryFood : basicFood;
        return Math.max(0, people) * food.kgPerPersonDay().getOrDefault(HouseholdDemandPolicy.load().stratum(profession), 0.0);
    }
    public Map<String, Double> residentFood(String body, List<Population> populations, List<HouseholdAccount> accounts, Map<String, Race> races) {
        var previous = new HashMap<String, HouseholdAccount>(); accounts.forEach(a -> previous.put(a.key(), a));
        var result = new TreeMap<String, Double>(); var processor = new PopulationProcessor();
        for (var cohort : new HouseholdJobMobility().populationCohorts(body, "", populations, previous)) {
            var race = races.get(cohort.raceId());
            var physiology = race == null ? Map.of(qualityFoodEligibilityMaterial, 1.0)
                    : processor.calculateDailyNutrientRequirements(cohort.headcount(), race);
            for (boolean luxury : List.of(false, true)) {
                double kg = foodKg(luxury, cohort.professionId(), cohort.headcount(), physiology);
                if (kg > 0) result.merge((luxury ? luxuryFood : basicFood).materialId(), kg, Double::sum);
            }
        }
        return Map.copyOf(result);
    }
    public static HouseholdNeedsPolicy load() { return Loaded.VALUE; }
    private static final class Loaded {
        static final HouseholdNeedsPolicy VALUE = read();
        private static HouseholdNeedsPolicy read() {
            try (var input = HouseholdNeedsPolicy.class.getResourceAsStream("/household_needs_policy.json")) {
                if (input == null) throw new IOException("Missing household needs policy");
                return new ObjectMapper().readValue(input, HouseholdNeedsPolicy.class);
            } catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
    }
}
