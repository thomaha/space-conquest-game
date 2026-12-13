package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;

/** Data-defined up-front prices for currently available sovereign investment projects. */
public record InvestmentProjectPricing(double megastructureConstructionCredits,
                                       double terraformingProjectCredits) {
    private static final InvestmentProjectPricing CURRENT = load();

    public InvestmentProjectPricing {
        if (!positiveFinite(megastructureConstructionCredits) || !positiveFinite(terraformingProjectCredits))
            throw new IllegalArgumentException("Investment project prices must be positive and finite");
    }

    public static InvestmentProjectPricing current() {
        return CURRENT;
    }

    private static InvestmentProjectPricing load() {
        try (var stream = InvestmentProjectPricing.class.getResourceAsStream("/investment_project_pricing.json")) {
            if (stream == null) throw new IllegalStateException("Missing investment project pricing data");
            return new ObjectMapper().readValue(stream, InvestmentProjectPricing.class);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot load investment project pricing data", failure);
        }
    }

    private static boolean positiveFinite(double value) {
        return Double.isFinite(value) && value > 0.0;
    }
}
