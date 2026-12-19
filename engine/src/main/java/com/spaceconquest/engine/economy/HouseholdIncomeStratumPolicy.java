package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;

/** Scenario-tunable monthly income bands with a separately calibrated credit conversion. */
public record HouseholdIncomeStratumPolicy(double basicMaximumPppDollarsPerResidentMonth,
                                           double comfortableMaximumPppDollarsPerResidentMonth,
                                           double creditsPerPppDollar,
                                           int incomeWindowDays,
                                           double wealthQualificationMonths,
                                           double wealthRetentionMonths) {
    public HouseholdIncomeStratumPolicy {
        if (!Double.isFinite(basicMaximumPppDollarsPerResidentMonth)
                || basicMaximumPppDollarsPerResidentMonth <= 0
                || !Double.isFinite(comfortableMaximumPppDollarsPerResidentMonth)
                || comfortableMaximumPppDollarsPerResidentMonth <= basicMaximumPppDollarsPerResidentMonth
                || !Double.isFinite(creditsPerPppDollar) || creditsPerPppDollar <= 0
                || incomeWindowDays < 1
                || !Double.isFinite(wealthQualificationMonths) || wealthQualificationMonths <= 0
                || !Double.isFinite(wealthRetentionMonths) || wealthRetentionMonths <= 0
                || wealthRetentionMonths >= wealthQualificationMonths)
            throw new IllegalArgumentException("Invalid household income strata policy");
    }

    public double basicMaximumIncomeCreditsPerResidentMonth() {
        return basicMaximumPppDollarsPerResidentMonth * creditsPerPppDollar;
    }

    public double comfortableMaximumIncomeCreditsPerResidentMonth() {
        return comfortableMaximumPppDollarsPerResidentMonth * creditsPerPppDollar;
    }

    public static HouseholdIncomeStratumPolicy load() { return Loaded.VALUE; }

    private static final class Loaded {
        private static final HouseholdIncomeStratumPolicy VALUE = read();

        private static HouseholdIncomeStratumPolicy read() {
            try (var input = HouseholdIncomeStratumPolicy.class
                    .getResourceAsStream("/household_income_strata_policy.json")) {
                if (input == null) throw new IOException("Missing household income strata policy");
                return new ObjectMapper().readValue(input, HouseholdIncomeStratumPolicy.class);
            } catch (IOException exception) {
                throw new IllegalStateException("Cannot load household income strata policy", exception);
            }
        }
    }
}
