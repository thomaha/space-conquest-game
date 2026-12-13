package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HouseholdWellbeingTest {
    @Test
    void prolongedShortageAccumulatesStressAndRecoveryTakesTime() {
        HouseholdWellbeing state = HouseholdWellbeing.healthy();
        for (int day = 0; day < 30; day++) {
            state = state.withMaterialCoverage(0.0).settle(0.0, 0.0, 0.0, 0.0);
        }
        assertEquals(30.0 / 365.0, state.annualAverageShortfall(), 0.000001);
        assertTrue(state.wellbeingIndex() < 0.3);

        HouseholdWellbeing recovered = state.withMaterialCoverage(1.0).settle(1.0, 1.0, 1.0, 0.0);
        assertTrue(recovered.wellbeingIndex() > state.wellbeingIndex());
        assertTrue(recovered.wellbeingIndex() < 1.0);
        assertEquals(30.0 / 365.0, recovered.annualAverageShortfall(), 0.000001);
        assertEquals(0.0, recovered.resetAnnualShortfall().annualAverageShortfall(), 0.000001);
    }

    @Test
    void luxuryShortageReducesWellbeingWithoutCausingMortalityStress() {
        HouseholdWellbeing result = HouseholdWellbeing.healthy()
                .withMaterialCoverage(1.0).settle(1.0, 1.0, 0.0, 0.0);
        assertTrue(result.wellbeingIndex() < 1.0);
        assertEquals(0.0, result.annualAverageShortfall(), 0.000001);
    }

    @Test
    void unmetEducationAndHealthcareNeedsReduceWellbeingIndependently() {
        var served = HouseholdWellbeing.healthy().withServiceSatisfaction(1, 1);
        var noEducation = HouseholdWellbeing.healthy().withServiceSatisfaction(0, 1);
        var noHealthcare = HouseholdWellbeing.healthy().withServiceSatisfaction(1, 0);
        for (int day = 0; day < 100; day++) {
            served = served.settle(1, 1, 1, 0);
            noEducation = noEducation.settle(1, 1, 1, 0);
            noHealthcare = noHealthcare.settle(1, 1, 1, 0);
        }
        assertTrue(noEducation.wellbeingIndex() < served.wellbeingIndex());
        assertTrue(noHealthcare.wellbeingIndex() < served.wellbeingIndex());
        assertEquals(noEducation.wellbeingIndex(), noHealthcare.wellbeingIndex(), 0.000001);
    }

    @Test
    void generalServiceCoverageHasItsOwnHappinessEffect() {
        var served = HouseholdWellbeing.healthy().withGeneralServiceSatisfaction(1.0)
                .withServiceSatisfaction(1.0, 1.0).settle(1, 1, 1, 0);
        var unserved = HouseholdWellbeing.healthy().withGeneralServiceSatisfaction(0.0)
                .withServiceSatisfaction(1.0, 1.0).settle(1, 1, 1, 0);

        assertEquals(1.0, served.wellbeingIndex(), 1e-9);
        assertEquals(0.995, unserved.wellbeingIndex(), 1e-9);
        assertEquals(0.0, unserved.annualAverageShortfall(), 1e-9);
        assertEquals(0.0, unserved.generalServiceSatisfaction(), 1e-9);
    }

    @Test
    void oneDayServiceInterruptionHasGradualEffectAndCanRecover() {
        var wellbeing = HouseholdWellbeing.healthy().withGeneralServiceSatisfaction(0.0)
                .withServiceSatisfaction(1.0, 1.0).settle(1, 1, 1, 0);

        assertEquals(0.995, wellbeing.wellbeingIndex(), 1e-9);
        var recovered = wellbeing.withGeneralServiceSatisfaction(1.0).settle(1, 1, 1, 0);

        assertTrue(recovered.wellbeingIndex() > wellbeing.wellbeingIndex());
        assertTrue(recovered.wellbeingIndex() < 1.0);
    }

    @Test
    void satisfactionSurvivesNeedUpdatesAndAnnualReset() {
        var state = HouseholdWellbeing.healthy().withServiceSatisfaction(0.4, 0.7)
                .withNeedGroups(HouseholdSubsistence.healthy(), java.util.Map.of());
        assertEquals(0.4, state.resetAnnualShortfall().educationServiceSatisfaction(), 0.000001);
        assertEquals(0.7, state.resetAnnualShortfall().healthServiceSatisfaction(), 0.000001);
    }

    @Test
    void annualHealthcareCoverageUsesObservedDailyServiceLevels() {
        var state = HouseholdWellbeing.healthy().withServiceSatisfaction(1.0, 0.2)
                .settle(1, 1, 1, 0);
        state = state.withServiceSatisfaction(1.0, 0.8).settle(1, 1, 1, 0);
        assertEquals(0.5, state.annualAverageHealthServiceSatisfaction(), 0.000001);
        assertEquals(0.8, state.resetAnnualShortfall().annualAverageHealthServiceSatisfaction(), 0.000001);
    }
}
