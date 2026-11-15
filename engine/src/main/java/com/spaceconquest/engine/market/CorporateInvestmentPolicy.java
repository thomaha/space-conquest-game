package com.spaceconquest.engine.market;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Data-defined demand-severity gates for autonomous corporate investment. */
public record CorporateInvestmentPolicy(double infrastructureShortcomingThreshold) {
    private static final CorporateInvestmentPolicy CURRENT = load();

    public CorporateInvestmentPolicy {
        if (!Double.isFinite(infrastructureShortcomingThreshold)
                || infrastructureShortcomingThreshold < 0.0) {
            throw new IllegalArgumentException("Invalid corporate investment policy");
        }
    }

    public static CorporateInvestmentPolicy current() {
        return CURRENT;
    }

    public boolean qualifiesForInfrastructure(double shortcomingScore) {
        return Double.isFinite(shortcomingScore)
                && shortcomingScore >= infrastructureShortcomingThreshold;
    }

    private static CorporateInvestmentPolicy load() {
        try (var input = CorporateInvestmentPolicy.class
                .getResourceAsStream("/corporate_investment_policy.json")) {
            if (input == null) throw new IOException("Missing corporate investment policy");
            return new ObjectMapper().readValue(input, CorporateInvestmentPolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
