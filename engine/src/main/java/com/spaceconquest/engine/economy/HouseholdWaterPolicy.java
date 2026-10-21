package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.Race;
import java.io.*;
import java.util.*;

/** Domestic water coefficients are game policy, independent of industrial process bills. */
public record HouseholdWaterPolicy(String potableMaterialId, String wastewaterMaterialId,
        Map<String, Double> nutrientKgPerPersonDay, Map<String, Double> raceKgPerPersonDay,
        double wastewaterFraction, double backlogBufferDays, double sanitationWellbeingPenalty,
        double sanitationHealthStress) {
    public HouseholdWaterPolicy {
        nutrientKgPerPersonDay = Map.copyOf(nutrientKgPerPersonDay); raceKgPerPersonDay = Map.copyOf(raceKgPerPersonDay);
        if (potableMaterialId == null || wastewaterMaterialId == null
                || nutrientKgPerPersonDay.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0)
                || raceKgPerPersonDay.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0)
                || !fraction(wastewaterFraction) || wastewaterFraction == 0
                || !Double.isFinite(backlogBufferDays) || backlogBufferDays <= 0
                || !fraction(sanitationWellbeingPenalty) || !fraction(sanitationHealthStress))
            throw new IllegalArgumentException("Invalid household water policy");
    }
    private static boolean fraction(double v) { return Double.isFinite(v) && v >= 0 && v <= 1; }
    public double requiredKg(long headcount, Race race) {
        if (race == null || headcount <= 0) return 0;
        String nutrient = race.nutrientType() == null ? "ORGANIC" : race.nutrientType().toUpperCase(Locale.ROOT);
        if (race.chemicalComposition() != null && race.chemicalComposition().toLowerCase(Locale.ROOT).contains("carbon")) nutrient = "ORGANIC";
        return headcount * raceKgPerPersonDay.getOrDefault(race.id(), nutrientKgPerPersonDay.getOrDefault(nutrient, 0.0));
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
