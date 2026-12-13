package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ArtisanWorkforcePolicyTest {
    @Test
    void startsNewActivityPeriodAtConfiguredBoundary() {
        var policy = new ArtisanWorkforcePolicy(30);

        assertEquals(0, policy.periodStart(0));
        assertEquals(0, policy.periodStart(29));
        assertEquals(30, policy.periodStart(30));
        assertEquals(60, policy.periodStart(89));
    }

    @Test
    void rejectsNegativeTurnsAndInvalidPeriodLengths() {
        var policy = new ArtisanWorkforcePolicy(30);

        assertThrows(IllegalArgumentException.class, () -> policy.periodStart(-1));
        assertThrows(IllegalArgumentException.class, () -> new ArtisanWorkforcePolicy(0));
    }

    @Test
    void seesRecurringSeasonThatStartsLaterInTheReviewPeriod() {
        var policy = new ArtisanWorkforcePolicy(30);

        assertTrue(policy.recurringSeasonOccursInCurrentPeriod(20, 25, 10));
        assertFalse(policy.recurringSeasonOccursInCurrentPeriod(20, 40, 10));
    }

    @Test
    void seesRecurringSeasonAcrossYearBoundary() {
        var policy = new ArtisanWorkforcePolicy(30);

        assertTrue(policy.recurringSeasonOccursInCurrentPeriod(360, 5, 10));
    }
}
