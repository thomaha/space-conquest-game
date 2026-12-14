package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.Race;
import java.io.*;
import java.util.*;

/** Domestic water coefficients are game policy, independent of industrial process bills.
 * Surface organic demand represents the per-capita municipal water allocation; orbital demand
 * represents potable water in a closed habitat and is configured separately.
 */
public record HouseholdWaterPolicy(String potableMaterialId, String wastewaterMaterialId,
        Map<String, Double> nutrientKgPerPersonDay, Map<String, Double> raceKgPerPersonDay,
        double wastewaterFraction, double orbitalWastewaterFraction, double orbitalWaterKgPerPersonDay,
        double backlogBufferDays, double sanitationWellbeingPenalty,
        double sanitationHealthStress, double orbitalSanitationWellbeingPenalty,
        double orbitalSanitationHealthStress, double monthlySanitationBurdenRecoveryFraction,
        double monthlyUnmanagedWastewaterDisposalFraction) {
    public HouseholdWaterPolicy(String potableMaterialId, String wastewaterMaterialId,
            Map<String, Double> nutrientKgPerPersonDay, Map<String, Double> raceKgPerPersonDay,
            double wastewaterFraction, double orbitalWastewaterFraction, double orbitalWaterKgPerPersonDay,
            double backlogBufferDays, double sanitationWellbeingPenalty, double sanitationHealthStress) {
        this(potableMaterialId, wastewaterMaterialId, nutrientKgPerPersonDay, raceKgPerPersonDay,
                wastewaterFraction, orbitalWastewaterFraction, orbitalWaterKgPerPersonDay, backlogBufferDays,
                sanitationWellbeingPenalty, sanitationHealthStress,
                sanitationWellbeingPenalty, sanitationHealthStress, 0.05, 0.05);
    }

    public HouseholdWaterPolicy(String potableMaterialId, String wastewaterMaterialId,
            Map<String, Double> nutrientKgPerPersonDay, Map<String, Double> raceKgPerPersonDay,
            double wastewaterFraction, double orbitalWastewaterFraction, double orbitalWaterKgPerPersonDay,
            double backlogBufferDays, double sanitationWellbeingPenalty, double sanitationHealthStress,
            double orbitalSanitationWellbeingPenalty, double orbitalSanitationHealthStress) {
        this(potableMaterialId, wastewaterMaterialId, nutrientKgPerPersonDay, raceKgPerPersonDay,
                wastewaterFraction, orbitalWastewaterFraction, orbitalWaterKgPerPersonDay, backlogBufferDays,
                sanitationWellbeingPenalty, sanitationHealthStress, orbitalSanitationWellbeingPenalty,
                orbitalSanitationHealthStress, 0.05, 0.05);
    }

    public HouseholdWaterPolicy {
        nutrientKgPerPersonDay = Map.copyOf(nutrientKgPerPersonDay); raceKgPerPersonDay = Map.copyOf(raceKgPerPersonDay);
        if (potableMaterialId == null || wastewaterMaterialId == null
                || nutrientKgPerPersonDay.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0)
                || raceKgPerPersonDay.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0)
                || !fraction(wastewaterFraction) || wastewaterFraction == 0
                || !fraction(orbitalWastewaterFraction) || orbitalWastewaterFraction == 0
                || !Double.isFinite(orbitalWaterKgPerPersonDay) || orbitalWaterKgPerPersonDay < 0
                || !Double.isFinite(backlogBufferDays) || backlogBufferDays <= 0
                || !fraction(sanitationWellbeingPenalty) || !fraction(sanitationHealthStress)
                || !fraction(orbitalSanitationWellbeingPenalty) || !fraction(orbitalSanitationHealthStress)
                || !fraction(monthlySanitationBurdenRecoveryFraction)
                || !fraction(monthlyUnmanagedWastewaterDisposalFraction))
            throw new IllegalArgumentException("Invalid household water policy");
    }
    private static boolean fraction(double v) { return Double.isFinite(v) && v >= 0 && v <= 1; }
    public double requiredKg(long headcount, Race race) {
        if (race == null || headcount <= 0) return 0;
        return headcount * raceKgPerPersonDay.getOrDefault(race.id(), nutrientKgPerPersonDay.getOrDefault(nutrientType(race), 0.0));
    }
    public double requiredOrbitalKg(long headcount, Race race) {
        if (race == null || headcount <= 0) return 0;
        double perPerson = raceKgPerPersonDay.getOrDefault(race.id(),
                "ORGANIC".equals(nutrientType(race)) ? orbitalWaterKgPerPersonDay : 0.0);
        return headcount * perPerson;
    }
    private static String nutrientType(Race race) {
        String nutrient = race.nutrientType() == null ? "ORGANIC" : race.nutrientType().toUpperCase(Locale.ROOT);
        return race.chemicalComposition() != null
                && race.chemicalComposition().toLowerCase(Locale.ROOT).contains("carbon") ? "ORGANIC" : nutrient;
    }
    public static HouseholdWaterPolicy load() { return Loaded.VALUE; }
    private static final class Loaded {
        static final HouseholdWaterPolicy VALUE = read();
        private static HouseholdWaterPolicy read() {
            try (var input = HouseholdWaterPolicy.class.getResourceAsStream("/household_water_policy.json")) {
                if (input == null) throw new IOException("Missing household water policy");
                return new ObjectMapper().readValue(input, HouseholdWaterPolicy.class);
            } catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
    }
}
