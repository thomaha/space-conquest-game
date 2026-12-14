package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HouseholdEmploymentTest {
    @Test
    void artisanHelpersContributeMarginalProductionWithoutAddingEmployment() {
        var policy = new LabourForceParticipationPolicy(0.70, 0.15, 0.049, 0.10);

        assertEquals(37, policy.availableArtisanWorkers(100, 30));
        assertEquals(0, policy.availableArtisanWorkers(100, 80));
        assertEquals(1, policy.artisanHelperWorkerDays(100, 20, 30));
        assertEquals(89, policy.activeLaborForce(100, 85));
    }

    @Test
    void helperProductionDaysDoNotInflateReportedArtisanEmployment() {
        Map<String, Long> productionDays = Map.of("farming", 54L, "fishing", 6L);
        Map<String, Long> employedArtisans = ArtisanWorkdayAllocation.limitToWorkers(productionDays, 50);

        assertEquals(50, employedArtisans.values().stream().mapToLong(Long::longValue).sum());
        HouseholdEmployment employment = HouseholdEmployment.none().settle(
                100, 0, 0, 0, 50, employedArtisans);
        assertEquals(50, employment.employedWorkers());
        assertEquals(100, employment.employedWorkers() + employment.unemployedWorkers()
                + employment.outsideLaborForceWorkers());
    }

    @Test
    void unemploymentPressurePersistsAndFallsWhenJobsReturn() {
        HouseholdEmployment first = HouseholdEmployment.none().settle(100, 10, 20);
        assertEquals(40, first.unemployedWorkers());
        assertEquals(30, first.outsideLaborForceWorkers());
        assertEquals(15, first.unpaidDomesticWorkers());
        assertEquals(15, first.otherOutsideLaborForceWorkers());
        assertEquals(0.0285714286, first.unemploymentPressure(), 0.000001);

        HouseholdEmployment second = first.settle(100, 50, 50);
        assertEquals(0, second.unemployedWorkers());
        assertEquals(0, second.outsideLaborForceWorkers());
        assertTrue(second.unemploymentPressure() > 0.0);
        assertTrue(second.unemploymentPressure() < first.unemploymentPressure());
    }

    @Test
    void serviceWorkersAreTrackedSeparatelyFromPublicAndIndustrialJobs() {
        HouseholdEmployment employment = HouseholdEmployment.none().settle(100, 10, 20, 30);

        assertEquals(30, employment.serviceWorkers());
        assertEquals(10, employment.unemployedWorkers());
        assertEquals(30, employment.outsideLaborForceWorkers());
    }

    @Test
    void artisanWorkIsTrackedOutsideFormalIndustryAndReducesUnemployment() {
        HouseholdEmployment employment = HouseholdEmployment.none().settle(100, 10, 20, 30, 25);

        assertEquals(20, employment.industryWorkers());
        assertEquals(25, employment.artisanWorkers());
        assertEquals(4, employment.unemployedWorkers());
        assertEquals(11, employment.outsideLaborForceWorkers());
    }

    @Test
    void artisanWorkIsLastWhenReportedJobsExceedAvailableWorkers() {
        HouseholdEmployment employment = HouseholdEmployment.none().settle(100, 20, 50, 20, 30);

        assertEquals(100, employment.publicWorkers() + employment.industryWorkers()
                + employment.serviceWorkers() + employment.artisanWorkers());
        assertEquals(10, employment.artisanWorkers());
        assertEquals(0, employment.unemployedWorkers());
    }

    @Test
    void activitySubgroupsPersistInsideTheSharedArtisanEmploymentRecord() {
        HouseholdEmployment employment = HouseholdEmployment.none().settle(
                100, 0, 0, 0, 20, Map.of("farming", 12L, "fishing", 8L));

        assertEquals(20, employment.artisanWorkers());
        assertEquals(Map.of("farming", 12L, "fishing", 8L), employment.artisanActivityWorkers());
    }

    @Test
    void artisanWorkdayUtilizationTracksMaterialLimitedWorkAndScalesWithPopulation() {
        HouseholdEmployment employment = HouseholdEmployment.none().settle(
                100, 0, 0, 0, 20, Map.of("farming", 10L, "consumer_goods", 10L), 15.0);

        assertEquals(20, employment.artisanWorkers());
        assertEquals(15.0, employment.artisanEffectiveWorkerDays(), 1e-9);
        assertEquals(0.75, employment.artisanWorkdayUtilization(), 1e-9);
        assertEquals(7.5, employment.scaledToPopulation(0.5).artisanEffectiveWorkerDays(), 1e-9);
        assertEquals(0.75, employment.scaledToPopulation(0.5).artisanWorkdayUtilization(), 1e-9);
        HouseholdEmployment oneWorker = HouseholdEmployment.none().settle(
                3, 0, 0, 0, 1, Map.of("consumer_goods", 1L), 0.5);
        assertEquals(0, oneWorker.scaledToPopulation(0.5).artisanWorkers());
        assertEquals(0, oneWorker.scaledToPopulation(0.5).artisanEffectiveWorkerDays(), 1e-9);
    }

    @Test
    void activitySubgroupsCanChangeWithoutCreatingAnotherEmploymentAccount() {
        HouseholdEmployment yesterday = HouseholdEmployment.none().settle(
                100, 0, 0, 0, 20, Map.of("farming", 12L, "fishing", 8L));
        HouseholdEmployment today = yesterday.settle(
                100, 0, 0, 0, 20, Map.of("farming", 8L, "fishing", 12L));

        assertEquals(20, today.artisanWorkers());
        assertEquals(Map.of("farming", 8L, "fishing", 12L), today.artisanActivityWorkers());
    }

    @Test
    void activitySubgroupsSurviveEmploymentSaveSerialization() throws Exception {
        HouseholdEmployment employment = HouseholdEmployment.none().settle(
                100, 0, 0, 0, 20, Map.of("farming", 12L, "fishing", 8L), 17.5);
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();

        HouseholdEmployment restored = mapper.readValue(mapper.writeValueAsString(employment),
                HouseholdEmployment.class);

        assertEquals(employment, restored);
        assertEquals(0.875, restored.artisanWorkdayUtilization(), 1e-9);
    }
}
