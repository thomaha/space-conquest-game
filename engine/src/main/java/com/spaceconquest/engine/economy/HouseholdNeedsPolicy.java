package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.*;
import java.io.*;
import java.util.*;

/** Requirement groups and provisional game coefficients, separate from industrial recipes. */
public record HouseholdNeedsPolicy(Set<String> nutrientMaterials, String waterMaterialId,
        String qualityFoodEligibilityMaterial, StapleFood subsistenceFood,
        Food basicFood, Food luxuryFood, Map<String, FoodPreference> foodPreferences,
        FoodSource animalSourceFood, Mortality mortality) {
    public record StapleFood(String materialId, double kgPerPersonDay, double kilocaloriesPerKg) {
        public StapleFood {
            if (materialId == null || materialId.isBlank() || !Double.isFinite(kgPerPersonDay) || kgPerPersonDay < 0
                    || !Double.isFinite(kilocaloriesPerKg) || kilocaloriesPerKg <= 0)
                throw new IllegalArgumentException("Invalid household subsistence food requirement");
        }
        public double requiredKg(long people) { return Math.max(0, people) * kgPerPersonDay; }
    }
    public record FoodPreference(double dailyEnergyKcal, double basicFoodShare, double exclusiveFoodShare,
                                 double unmetPreferencePenalty, double extraExclusiveFoodKgPerPersonDay,
                                 double extraExclusiveFoodHappinessBonus) {
        public FoodPreference {
            if (!Double.isFinite(dailyEnergyKcal) || dailyEnergyKcal < 0
                    || !fraction(basicFoodShare) || !fraction(exclusiveFoodShare)
                    || basicFoodShare + exclusiveFoodShare > 1.0 + 1e-9
                    || !fraction(unmetPreferencePenalty)
                    || !Double.isFinite(extraExclusiveFoodKgPerPersonDay) || extraExclusiveFoodKgPerPersonDay < 0
                    || !fraction(extraExclusiveFoodHappinessBonus))
                throw new IllegalArgumentException("Invalid household food preference");
        }
    }
    public record FoodSource(String materialId, double kilocaloriesPerKg,
                             Map<String, Double> dailyEnergyShare) {
        public FoodSource {
            dailyEnergyShare = dailyEnergyShare == null ? Map.of() : Map.copyOf(dailyEnergyShare);
            if (materialId == null || materialId.isBlank() || !Double.isFinite(kilocaloriesPerKg)
                    || kilocaloriesPerKg <= 0 || dailyEnergyShare.isEmpty()
                    || dailyEnergyShare.values().stream().anyMatch(v -> !fraction(v)))
                throw new IllegalArgumentException("Invalid household food source definition");
        }
    }
    public record Food(String materialId, Map<String, Double> kgPerPersonDay,
                       Map<String, Double> dietaryEnergyKcalPerPersonDay, double kilocaloriesPerKg,
                       double calorieRetentionFromPreviousTier) {
        public Food {
            kgPerPersonDay = kgPerPersonDay == null ? Map.of() : Map.copyOf(kgPerPersonDay);
            dietaryEnergyKcalPerPersonDay = dietaryEnergyKcalPerPersonDay == null
                    ? Map.of() : Map.copyOf(dietaryEnergyKcalPerPersonDay);
            if (!dietaryEnergyKcalPerPersonDay.isEmpty()) {
                if (!Double.isFinite(kilocaloriesPerKg) || kilocaloriesPerKg <= 0 || !kgPerPersonDay.isEmpty())
                    throw new IllegalArgumentException("Invalid household food energy definition");
                kgPerPersonDay = dietaryEnergyKcalPerPersonDay.entrySet().stream().collect(
                        java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey,
                                entry -> entry.getValue() / kilocaloriesPerKg));
            }
            if (materialId == null || materialId.isBlank() || !Double.isFinite(kilocaloriesPerKg)
                    || kilocaloriesPerKg <= 0
                    || !fraction(calorieRetentionFromPreviousTier) || calorieRetentionFromPreviousTier == 0
                    || kgPerPersonDay.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0)
                    || dietaryEnergyKcalPerPersonDay.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0))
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
        foodPreferences = foodPreferences == null ? Map.of() : Map.copyOf(foodPreferences);
        if (nutrientMaterials.isEmpty() || waterMaterialId == null || qualityFoodEligibilityMaterial == null
                || subsistenceFood == null || basicFood == null || luxuryFood == null || mortality == null
                || animalSourceFood == null
                || foodPreferences.isEmpty()
                || nutrientMaterials.contains(waterMaterialId) || basicFood.materialId().equals(luxuryFood.materialId())
                || nutrientMaterials.contains(basicFood.materialId()) || nutrientMaterials.contains(luxuryFood.materialId()))
            throw new IllegalArgumentException("Invalid household need groups");
        if (!retainedEnergyMatches(subsistenceFood.kilocaloriesPerKg(), basicFood)
                || !retainedEnergyMatches(basicFood.kilocaloriesPerKg(), luxuryFood))
            throw new IllegalArgumentException("Food energy density must match its configured refinement retention");
    }
    private static boolean retainedEnergyMatches(double inputKcalPerKg, Food output) {
        return Math.abs(inputKcalPerKg * output.calorieRetentionFromPreviousTier()
                - output.kilocaloriesPerKg()) <= 1e-6;
    }
    private static boolean fraction(double v) { return Double.isFinite(v) && v >= 0 && v <= 1; }
    public Map<String, Double> subsistence(Map<String, Double> requirements) {
        var result = new TreeMap<String, Double>();
        requirements.forEach((id, kg) -> { if (nutrientMaterials.contains(id) || waterMaterialId.equals(id)) result.put(id, kg); });
        return Map.copyOf(result);
    }
    public Map<String, Double> stapleFoodRequirement(long people) {
        if (people <= 0) return Map.of();
        return Map.of(subsistenceFood.materialId(), subsistenceFood.requiredKg(people));
    }
    public FoodPreference preference(String profession) {
        return preferenceForStratum(HouseholdDemandPolicy.load().stratum(profession));
    }
    public FoodPreference preferenceForStratum(String stratum) {
        return foodPreferences.getOrDefault(stratum, foodPreferences.get("basic"));
    }
    public double foodKg(boolean luxury, String profession, long people, Map<String, Double> physiology) {
        return foodKgForStratum(luxury, HouseholdDemandPolicy.load().stratum(profession), people, physiology);
    }
    public double foodKgForStratum(boolean luxury, String stratum, long people,
                                   Map<String, Double> physiology) {
        if (!physiology.containsKey(qualityFoodEligibilityMaterial)) return 0;
        var food = luxury ? luxuryFood : basicFood;
        var preference = preferenceForStratum(stratum);
        double share = luxury ? preference.exclusiveFoodShare() : preference.basicFoodShare();
        if (preference.basicFoodShare() + preference.exclusiveFoodShare() <= 0)
            return Math.max(0, people) * food.kgPerPersonDay().getOrDefault(stratum, 0.0);
        double requestedKcal = share > 0 ? preference.dailyEnergyKcal() * share
                : food.kgPerPersonDay().getOrDefault(stratum, 0.0) * food.kilocaloriesPerKg();
        double tierKcal = preferredTierCaloriesForStratum(stratum);
        double sourceKcal = animalSourceKcalForStratum(stratum);
        double remainingTierKcal = Math.max(0, tierKcal - Math.min(tierKcal, sourceKcal));
        return Math.max(0, people) * (tierKcal <= 0 ? 0 : requestedKcal * remainingTierKcal / tierKcal)
                / food.kilocaloriesPerKg();
    }
    public double animalSourceKg(String profession, long people, Map<String, Double> physiology) {
        return animalSourceKgForStratum(HouseholdDemandPolicy.load().stratum(profession), people, physiology);
    }
    public double animalSourceKgForStratum(String stratum, long people, Map<String, Double> physiology) {
        if (!physiology.containsKey(qualityFoodEligibilityMaterial)) return 0;
        return Math.max(0, people) * animalSourceKcalForStratum(stratum) / animalSourceFood.kilocaloriesPerKg();
    }
    private double animalSourceKcalForStratum(String stratum) {
        return preferenceForStratum(stratum).dailyEnergyKcal()
                * animalSourceFood.dailyEnergyShare().getOrDefault(stratum, 0.0);
    }
    private double preferredTierCaloriesForStratum(String stratum) {
        var preference = preferenceForStratum(stratum);
        if (preference.basicFoodShare() + preference.exclusiveFoodShare() > 0)
            return preference.dailyEnergyKcal() * (preference.basicFoodShare() + preference.exclusiveFoodShare());
        return basicFood.kgPerPersonDay().getOrDefault(stratum, 0.0) * basicFood.kilocaloriesPerKg()
                + luxuryFood.kgPerPersonDay().getOrDefault(stratum, 0.0) * luxuryFood.kilocaloriesPerKg();
    }
    public double extraExclusiveFoodKg(String profession, long people, Map<String, Double> physiology) {
        return extraExclusiveFoodKgForStratum(HouseholdDemandPolicy.load().stratum(profession), people, physiology);
    }
    public double extraExclusiveFoodKgForStratum(String stratum, long people, Map<String, Double> physiology) {
        return physiology.containsKey(qualityFoodEligibilityMaterial)
                ? Math.max(0, people) * preferenceForStratum(stratum).extraExclusiveFoodKgPerPersonDay() : 0;
    }
    public double fallbackStapleKg(long people, Map<String, Double> physiology,
                                   double basicBoughtKg, double exclusiveBoughtKg, double animalSourceBoughtKg) {
        if (!physiology.containsKey(qualityFoodEligibilityMaterial)) return 0;
        double survivalKcal = subsistenceFood.requiredKg(people) * subsistenceFood.kilocaloriesPerKg();
        double preferredKcal = Math.max(0, basicBoughtKg) * basicFood.kilocaloriesPerKg()
                + Math.max(0, exclusiveBoughtKg) * luxuryFood.kilocaloriesPerKg()
                + Math.max(0, animalSourceBoughtKg) * animalSourceFood.kilocaloriesPerKg();
        return Math.max(0, survivalKcal - preferredKcal) / subsistenceFood.kilocaloriesPerKg();
    }
    public double fallbackStapleKg(long people, Map<String, Double> physiology,
                                   double basicBoughtKg, double exclusiveBoughtKg) {
        return fallbackStapleKg(people, physiology, basicBoughtKg, exclusiveBoughtKg, 0);
    }
    public double expectedStapleDemandOffset(String profession, long people, Map<String, Double> physiology) {
        return expectedStapleDemandOffsetForStratum(HouseholdDemandPolicy.load().stratum(profession), people,
                physiology);
    }
    public double expectedStapleDemandOffsetForStratum(String stratum, long people,
                                                        Map<String, Double> physiology) {
        if (!physiology.containsKey(qualityFoodEligibilityMaterial)) return 0;
        var preference = preferenceForStratum(stratum);
        double preferredShare = preference.basicFoodShare() + preference.exclusiveFoodShare();
        double preferredKcal = (preferredShare > 0 ? preference.dailyEnergyKcal() * preferredShare
                : preferredTierCaloriesForStratum(stratum)) + animalSourceKcalForStratum(stratum);
        if (preferredKcal <= 0) return 0;
        preferredKcal *= Math.max(0, people);
        return Math.min(subsistenceFood.requiredKg(people), preferredKcal / subsistenceFood.kilocaloriesPerKg());
    }
    public double preferenceHappinessModifier(String profession, Map<String, Double> fulfillment) {
        return preferenceHappinessModifierForStratum(HouseholdDemandPolicy.load().stratum(profession), fulfillment);
    }
    public double preferenceHappinessModifierForStratum(String stratum, Map<String, Double> fulfillment) {
        var preference = preferenceForStratum(stratum);
        double basic = fulfillment.getOrDefault(basicFood.materialId(), 0.0);
        double exclusive = fulfillment.getOrDefault(luxuryFood.materialId(), 0.0);
        double extraExclusive = fulfillment.getOrDefault(luxuryFood.materialId() + ".bonus", 0.0);
        double animalShare = animalSourceFood.dailyEnergyShare().getOrDefault(
                stratum, 0.0);
        if (preference.basicFoodShare() + preference.exclusiveFoodShare() <= 0)
            return HouseholdWellbeingPolicy.load().basicFoodHappinessBonus() * basic
                    + HouseholdWellbeingPolicy.load().exclusiveFoodHappinessBonus() * exclusive;
        double animal = fulfillment.getOrDefault(animalSourceFood.materialId(), 0.0);
        double tierScale = Math.max(0, 1.0 - animalShare);
        double preferredCoverage = tierScale * (preference.basicFoodShare() * basic
                + preference.exclusiveFoodShare() * exclusive) + animalShare * animal;
        return -preference.unmetPreferencePenalty() * (1.0 - preferredCoverage)
                + preference.extraExclusiveFoodHappinessBonus() * extraExclusive;
    }
    public Map<String, Double> residentFood(String body, List<Population> populations, List<HouseholdAccount> accounts, Map<String, Race> races) {
        var previous = new HashMap<String, HouseholdAccount>(); accounts.forEach(a -> previous.put(a.key(), a));
        var result = new TreeMap<String, Double>(); var processor = new PopulationProcessor();
        for (var cohort : new HouseholdJobMobility().populationCohorts(body, "", populations, previous)) {
            var race = races.get(cohort.raceId());
            var account = previous.get(HouseholdAccount.key(body, cohort.raceId(), cohort.professionId(),
                    cohort.incomeStratumId()));
            String stratum = account == null ? cohort.incomeStratumId()
                    : account.incomeStratum();
            var physiology = race == null ? Map.of(qualityFoodEligibilityMaterial, 1.0)
                    : processor.calculateDailyNutrientRequirements(cohort.headcount(), race);
            for (boolean luxury : List.of(false, true)) {
                double kg = foodKgForStratum(luxury, stratum, cohort.headcount(), physiology);
                if (kg > 0) result.merge((luxury ? luxuryFood : basicFood).materialId(), kg, Double::sum);
            }
            double animal = animalSourceKgForStratum(stratum, cohort.headcount(), physiology);
            if (animal > 0) result.merge(animalSourceFood.materialId(), animal, Double::sum);
            double extra = extraExclusiveFoodKgForStratum(stratum, cohort.headcount(), physiology);
            if (extra > 0) result.merge(luxuryFood.materialId(), extra, Double::sum);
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
