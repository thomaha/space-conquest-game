package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;

/** Configurable daily interest on liquid household savings treated as bank deposits. */
public record HouseholdDepositPolicy(double annualInterestRate) {
    private static final double DAYS_PER_YEAR = 365.25;
    private static final HouseholdDepositPolicy CURRENT = loadPolicy();

    public HouseholdDepositPolicy {
        if (!Double.isFinite(annualInterestRate) || annualInterestRate < 0 || annualInterestRate > 1)
            throw new IllegalArgumentException("Deposit interest rate must be between 0 and 1 per year");
    }

    public static HouseholdDepositPolicy current() {
        return CURRENT;
    }

    public double dailyInterestCredits(double depositCredits) {
        if (!Double.isFinite(depositCredits) || depositCredits < 0)
            throw new IllegalArgumentException("Deposit balance must be finite and nonnegative");
        return depositCredits * annualInterestRate / DAYS_PER_YEAR;
    }

    private static HouseholdDepositPolicy loadPolicy() {
        try (var input = HouseholdDepositPolicy.class.getResourceAsStream("/household_deposit_policy.json")) {
            if (input == null) throw new IOException("Missing household deposit policy");
            return new ObjectMapper().readValue(input, HouseholdDepositPolicy.class);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot load household deposit policy", failure);
        }
    }
}
