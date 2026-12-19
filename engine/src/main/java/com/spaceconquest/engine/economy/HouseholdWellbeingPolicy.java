package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Data-defined weights and response speed for the household wellbeing index. */
public record HouseholdWellbeingPolicy(double dailyAdjustmentRate, double materialCoverageWeight,
                                       double electricityCoverageWeight, double consumerGoodsBaselineWeight,
                                       double luxuryCoverageWeight, double unemploymentPressurePenalty,
                                       double basicFoodHappinessBonus, double exclusiveFoodHappinessBonus) {
    public HouseholdWellbeingPolicy {
        if (!fraction(dailyAdjustmentRate) || dailyAdjustmentRate <= 0
                || !fraction(materialCoverageWeight) || !fraction(electricityCoverageWeight)
                || !fraction(consumerGoodsBaselineWeight) || !fraction(luxuryCoverageWeight)
                || !fraction(unemploymentPressurePenalty) || !fraction(basicFoodHappinessBonus)
                || !fraction(exclusiveFoodHappinessBonus)
                || Math.abs(materialCoverageWeight + electricityCoverageWeight
                + consumerGoodsBaselineWeight + luxuryCoverageWeight - 1.0) > 1e-9) {
            throw new IllegalArgumentException("Invalid household wellbeing policy");
        }
    }

    public static HouseholdWellbeingPolicy load() {
        return Loaded.VALUE;
    }

    private static final class Loaded {
        private static final HouseholdWellbeingPolicy VALUE = read();
    }

    private static HouseholdWellbeingPolicy read() {
        try (var input = HouseholdWellbeingPolicy.class.getResourceAsStream("/household_wellbeing_policy.json")) {
            if (input == null) throw new IOException("Missing household wellbeing policy");
            return new ObjectMapper().readValue(input, HouseholdWellbeingPolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static boolean fraction(double value) {
        return Double.isFinite(value) && value >= 0.0 && value <= 1.0;
    }
}
