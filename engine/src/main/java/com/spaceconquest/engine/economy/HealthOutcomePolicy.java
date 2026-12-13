package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Annual population outcomes associated with unmet healthcare coverage. */
public record HealthOutcomePolicy(double annualExcessMortalityFractionAtZeroCoverage,
                                 double annualDisabilityIncidenceFractionAtZeroCoverage,
                                 double annualDisabilityIncidenceFractionAtFullCoverage,
                                 double unobservedHealthServiceCoverage) {
    public HealthOutcomePolicy {
        if (!fraction(annualExcessMortalityFractionAtZeroCoverage)
                || !fraction(annualDisabilityIncidenceFractionAtZeroCoverage)
                || !fraction(annualDisabilityIncidenceFractionAtFullCoverage)
                || !fraction(unobservedHealthServiceCoverage)
                || annualDisabilityIncidenceFractionAtFullCoverage
                        > annualDisabilityIncidenceFractionAtZeroCoverage)
            throw new IllegalArgumentException("Invalid health outcome policy");
    }

    public static HealthOutcomePolicy load() {
        try (var input = HealthOutcomePolicy.class.getResourceAsStream("/health_outcome_policy.json")) {
            if (input == null) throw new IOException("Missing health outcome policy");
            return new ObjectMapper().readValue(input, HealthOutcomePolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    private static boolean fraction(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }
}
