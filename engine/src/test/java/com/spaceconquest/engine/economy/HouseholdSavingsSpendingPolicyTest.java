package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HouseholdSavingsSpendingPolicyTest {
    @Test
    void discretionarySpendingUsesCurrentCashAfterPrimaryNeedsBeforeLimitedSavings() {
        var policy = new HouseholdSavingsSpendingPolicy(0.01);

        double protectedCredits = policy.protectedCredits(1_000, 200, 150, 1_050);

        assertEquals(990, protectedCredits, 1e-9,
                "Only 50 credits of current cash and 10 credits of savings are discretionary");
    }

    @Test
    void primaryNeedsCanUseSavingsWithoutReducingDiscretionaryCashBelowZero() {
        var policy = new HouseholdSavingsSpendingPolicy(0.01);

        double protectedCredits = policy.protectedCredits(100, 50, 120, 30);

        assertEquals(29, protectedCredits, 1e-9,
                "The remaining savings can fund only the configured fraction for non-primary needs");
    }

    @Test
    void noSavingsMeansCurrentCashLeftAfterPrimaryNeedsRemainsAvailable() {
        var policy = new HouseholdSavingsSpendingPolicy(0.01);

        double protectedCredits = policy.protectedCredits(0, 200, 50, 150);

        assertEquals(0, protectedCredits, 1e-9);
    }
}
