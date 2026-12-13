package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Data-defined wellbeing penalties when education or healthcare service is unmet. */
public record PopulationServiceSatisfactionPolicy(double educationWellbeingWeight,
                                                    double healthWellbeingWeight) {

    public PopulationServiceSatisfactionPolicy {
        if (!weight(educationWellbeingWeight) || !weight(healthWellbeingWeight)
                || educationWellbeingWeight + healthWellbeingWeight > 1)
            throw new IllegalArgumentException("Invalid population service satisfaction policy");
    }

    public static PopulationServiceSatisfactionPolicy load() {
        try (var input = PopulationServiceSatisfactionPolicy.class
                .getResourceAsStream("/population_service_satisfaction_policy.json")) {
            if (input == null) throw new IOException("Missing population service satisfaction policy");
            return new ObjectMapper().readValue(input, PopulationServiceSatisfactionPolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static boolean weight(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }
}
