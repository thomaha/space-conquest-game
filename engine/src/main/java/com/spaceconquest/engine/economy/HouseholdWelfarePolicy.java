package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;

/** Means-test threshold for household welfare, independent of consumption stratum boundaries. */
public record HouseholdWelfarePolicy(double maximumMonthlyIncomeCreditsPerResident,
                                     double incomeDisregardFraction,
                                     double savingsDisregardMonthsAtMaximumIncome,
                                     double savingsIneligibleMonthsAtMaximumIncome) {
    public HouseholdWelfarePolicy {
        if (!Double.isFinite(maximumMonthlyIncomeCreditsPerResident)
                || maximumMonthlyIncomeCreditsPerResident <= 0
                || !Double.isFinite(savingsDisregardMonthsAtMaximumIncome)
                || savingsDisregardMonthsAtMaximumIncome < 0
                || !Double.isFinite(incomeDisregardFraction) || incomeDisregardFraction < 0
                || incomeDisregardFraction >= 1
                || !Double.isFinite(savingsIneligibleMonthsAtMaximumIncome)
                || savingsIneligibleMonthsAtMaximumIncome <= savingsDisregardMonthsAtMaximumIncome)
            throw new IllegalArgumentException("Invalid household welfare income threshold");
    }

    public double supportFactor(double monthlyIncomeCreditsPerResident, double savingsCreditsPerResident) {
        if (!Double.isFinite(monthlyIncomeCreditsPerResident) || monthlyIncomeCreditsPerResident < 0
                || !Double.isFinite(savingsCreditsPerResident) || savingsCreditsPerResident < 0) return 0;
        double taperStart = maximumMonthlyIncomeCreditsPerResident * incomeDisregardFraction;
        double incomeFactor = Math.clamp((maximumMonthlyIncomeCreditsPerResident
                - Math.max(taperStart, monthlyIncomeCreditsPerResident))
                / (maximumMonthlyIncomeCreditsPerResident - taperStart), 0, 1);
        double savingsDisregard = maximumMonthlyIncomeCreditsPerResident * savingsDisregardMonthsAtMaximumIncome;
        double savingsCutoff = maximumMonthlyIncomeCreditsPerResident * savingsIneligibleMonthsAtMaximumIncome;
        double savingsFactor = Math.clamp((savingsCutoff - savingsCreditsPerResident)
                / (savingsCutoff - savingsDisregard), 0, 1);
        return incomeFactor * savingsFactor;
    }

    public static HouseholdWelfarePolicy load() { return Loaded.VALUE; }

    private static final class Loaded {
        private static final HouseholdWelfarePolicy VALUE = read();

        private static HouseholdWelfarePolicy read() {
            try (var input = HouseholdWelfarePolicy.class.getResourceAsStream("/household_welfare_policy.json")) {
                if (input == null) throw new IOException("Missing household welfare policy");
                return new ObjectMapper().readValue(input, HouseholdWelfarePolicy.class);
            } catch (IOException exception) {
                throw new IllegalStateException("Cannot load household welfare policy", exception);
            }
        }
    }
}
