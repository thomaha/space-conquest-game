package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;

/** Data-defined default terms offered for voluntary investment borrowing. */
public record InvestmentCreditPolicy(double standardAnnualInterestRate,
                                     double minimumInitialLoanCredits) {
    private static final InvestmentCreditPolicy CURRENT = load();

    public InvestmentCreditPolicy {
        if (!Double.isFinite(standardAnnualInterestRate) || standardAnnualInterestRate <= 0.0)
            throw new IllegalArgumentException("Investment loan rate must be positive and finite");
        if (!Double.isFinite(minimumInitialLoanCredits) || minimumInitialLoanCredits <= 0.0)
            throw new IllegalArgumentException("Minimum initial loan must be positive and finite");
    }

    public static InvestmentCreditPolicy current() {
        return CURRENT;
    }

    private static InvestmentCreditPolicy load() {
        try (var stream = InvestmentCreditPolicy.class.getResourceAsStream("/investment_credit_policy.json")) {
            if (stream == null) throw new IllegalStateException("Missing investment credit policy");
            return new ObjectMapper().readValue(stream, InvestmentCreditPolicy.class);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot load investment credit policy", failure);
        }
    }
}
