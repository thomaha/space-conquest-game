package com.spaceconquest.engine.ecology;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Data-defined biomass stock and recovery assumptions for managed forests. */
public record ForestResourceEcologyPolicy(String resourceId, double biomassKgPerForestSquareKm,
        double initialBiomassFraction, double dailyGrowthRate, double dailyHarvestLimitFraction) {
    public ForestResourceEcologyPolicy {
        if (resourceId == null || resourceId.isBlank()
                || !Double.isFinite(biomassKgPerForestSquareKm) || biomassKgPerForestSquareKm <= 0
                || !fraction(initialBiomassFraction) || initialBiomassFraction <= 0
                || !fraction(dailyGrowthRate) || !fraction(dailyHarvestLimitFraction))
            throw new IllegalArgumentException("Invalid forest ecology policy");
    }

    private static boolean fraction(double value) { return Double.isFinite(value) && value >= 0 && value <= 1; }

    public static ForestResourceEcologyPolicy load() { return Loaded.VALUE; }

    private static final class Loaded {
        private static final ForestResourceEcologyPolicy VALUE = read();

        private static ForestResourceEcologyPolicy read() {
            try (var input = ForestResourceEcologyPolicy.class.getResourceAsStream("/forest_resource_ecology.json")) {
                if (input == null) throw new IOException("Missing forest resource ecology policy");
                return new ObjectMapper().readValue(input, ForestResourceEcologyPolicy.class);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}
