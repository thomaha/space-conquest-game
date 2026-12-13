package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;

/** Limits how much accumulated household savings can fund non-primary consumption each day. */
public record HouseholdSavingsSpendingPolicy(double maximumSavingsSharePerDay) {
    public HouseholdSavingsSpendingPolicy {
        if (!Double.isFinite(maximumSavingsSharePerDay)
                || maximumSavingsSharePerDay < 0 || maximumSavingsSharePerDay > 1)
            throw new IllegalArgumentException("Invalid daily household savings spending limit");
    }

    public static HouseholdSavingsSpendingPolicy load() {
        try (var input = HouseholdSavingsSpendingPolicy.class
                .getResourceAsStream("/household_savings_spending_policy.json")) {
            if (input == null) throw new IOException("Missing household savings spending policy");
            return new ObjectMapper().readValue(input, HouseholdSavingsSpendingPolicy.class);
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot load household savings spending policy", exception);
        }
    }

    /** Keeps current after-tax cash flow spendable after primary needs and caps savings draw for other needs. */
    public double protectedCredits(double openingSavings, double currentCashFlow,
                                   double primarySpending, double remainingCredits) {
        double currentCashAfterPrimary = Math.max(0, currentCashFlow - primarySpending);
        double savingsAllowance = Math.max(0, openingSavings) * maximumSavingsSharePerDay;
        double nonPrimaryBudget = currentCashAfterPrimary + savingsAllowance;
        return Math.max(0, Math.max(0, remainingCredits) - nonPrimaryBudget);
    }
}
