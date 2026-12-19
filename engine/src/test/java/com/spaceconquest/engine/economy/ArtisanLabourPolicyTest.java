package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArtisanLabourPolicyTest {
    @Test
    void loadsTransitionAndWelfareRatesFromScenarioData() {
        ArtisanLabourPolicy policy = ArtisanLabourPolicy.load();

        assertEquals(0.05, policy.dailyDeindustrializationFraction(), 1e-9);
        assertEquals(0.01, policy.dailyIndustrializationFraction(), 1e-9);
        assertEquals(0.01, policy.dailyActivityEntryFraction(), 1e-9);
        assertEquals(0.05, policy.dailyActivityExitFraction(), 1e-9);
        assertEquals(0.15, policy.fullWelfareSupportParticipationReduction(), 1e-9);
        assertEquals(14.0, policy.artisanExitMinimumWageCreditsPerTurn(), 1e-9);
        assertTrue(policy.isBetterPaidArtisanOpportunity(35.0));
        assertFalse(policy.isBetterPaidArtisanOpportunity(14.0));
    }

    @Test
    void entryMovesGraduallyTowardCapacityWhenThereIsNoWelfareSupport() {
        var policy = policy();

        assertEquals(10, policy.workersForNextDay(0, 1_000, 1_000, 0));
    }

    @Test
    void matureOpeningUsesViableArtisanCapacityWithoutCampaignRampUp() {
        var policy = policy();

        assertEquals(1_000, policy.workersForNextDay(0, 1_000, 1_000, 0,
                "mature-opening", 1));
        assertEquals(850, policy.workersForNextDay(0, 1_000, 1_000, 1,
                "mature-welfare-opening", 1));
        assertEquals(10, policy.workersForNextDay(0, 1_000, 1_000, 0,
                "new-campaign-opportunity", 2));
    }

    @Test
    void fullWelfareSupportReducesTheArtisanParticipationTarget() {
        var policy = policy();

        long participating = policy.workersForNextDay(0, 1_000, 1_000, 1);
        assertTrue(participating >= 8 && participating <= 9);
    }

    @Test
    void existingParticipantsStayWhenWelfareSupportRises() {
        var policy = policy();

        long remaining = policy.workersForNextDay(1_000, 1_000, 1_000, 1);
        assertEquals(1_000, remaining);
    }

    @Test
    void smallActivityGroupsFollowFractionalEntryRateWithoutForcedDailyHiring() {
        var policy = policy();
        long workerDays = 0;

        for (long turn = 0; turn < 200; turn++)
            workerDays += policy.workersForNextDay(0, 10, 10, 0, "small-frontier-farm", turn);

        assertTrue(workerDays >= 10 && workerDays <= 30);
    }

    @Test
    void newFormalJobsDisplaceArtisanParticipationImmediately() {
        var policy = policy();

        assertEquals(200, policy.workersForNextDay(1_000, 1_000, 200, 0));
    }

    private ArtisanLabourPolicy policy() {
        return new ArtisanLabourPolicy(0.05, 0.01, 0.01, 0.05, 0.15);
    }
}
