package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HouseholdIncomeStatusInheritanceTest {
    @Test
    void newProfessionKeepsMatchingIncomeStratumAndHistory() {
        var basic = new HouseholdIncomeStatus("basic", List.of(4.0), List.of(), List.of(4.0), 9, 0);
        var affluent = new HouseholdIncomeStatus("affluent", List.of(40.0), List.of(), List.of(45.0), 9, 20);

        var inherited = HouseholdIncomeStatusInheritance.forNewProfession("engineer", "affluent",
                Map.of("basic_worker|basic", 30L, "engineer|affluent", 70L),
                Map.of("basic_worker|basic", basic, "engineer|affluent", affluent));

        assertEquals(affluent, inherited);
    }

    @Test
    void newProfessionFallsBackToItsScenarioStratumWithoutAnIncomeSource() {
        var inherited = HouseholdIncomeStatusInheritance.forNewProfession("artisan", "basic", Map.of(), Map.of());

        assertEquals("artisan", inherited.stratumId());
        assertEquals(-1, inherited.lastRecordedTurn());
    }

    @Test
    void artisanEntryKeepsIncomeHistoryWithoutKeepingAnIncomeTier() {
        var comfortable = new HouseholdIncomeStatus("comfortable", List.of(10.0, 11.0), List.of(),
                List.of(12.0, 13.0), 19, 4);
        var affluent = new HouseholdIncomeStatus("affluent", List.of(30.0, 31.0), List.of(),
                List.of(32.0, 33.0), 19, 8);

        var artisan = HouseholdIncomeStatusInheritance.forNewProfession("artisan", "artisan",
                Map.of("comfort_worker|comfortable", 3L, "high_worker|affluent", 1L),
                Map.of("comfort_worker|comfortable", comfortable, "high_worker|affluent", affluent));

        assertEquals("artisan", artisan.stratumId());
        assertEquals(List.of(15.0, 16.0), artisan.recentDailyIncomePerResidentCredits());
        assertEquals(List.of(17.0, 18.0), artisan.recentDailyPreWelfareIncomePerResidentCredits());
        assertEquals(19, artisan.lastRecordedTurn());
    }

    @Test
    void artisanExitRetainsHistoryAndRejoinsTargetProfessionsNormalTier() {
        var artisan = new HouseholdIncomeStatus("artisan", List.of(2.0, 3.0), List.of(),
                List.of(4.0, 5.0), 19, 0);

        var worker = HouseholdIncomeStatusInheritance.forNewProfession("industrial_worker", "comfortable",
                Map.of("artisan|artisan", 20L), Map.of("artisan|artisan", artisan));

        assertEquals("comfortable", worker.stratumId());
        assertEquals(artisan.recentDailyIncomePerResidentCredits(), worker.recentDailyIncomePerResidentCredits());
        assertEquals(artisan.lastRecordedTurn(), worker.lastRecordedTurn());
    }

    @Test
    void artisanRetainsArtisanClassEvenWithHighIncomeAndSavingsUntilLeavingArtisanWork() {
        var status = HouseholdIncomeStatus.starting("artisan");
        for (int turn = 1; turn <= 30; turn++)
            status = status.record(turn, 100_000, 50_000, 1_000, 100_000, 1_000_000_000);

        assertEquals("artisan", status.stratumId());
    }

    @Test
    void artisansHaveHalfTheBasicConsumerGoodsPackageAndBasicPublicServiceAccess() {
        var demand = HouseholdDemandPolicy.load();
        double basicNeed = demand.needsForProfessionAndStratum("service_worker", "basic", 100).consumerKg();
        double artisanNeed = demand.needsForProfessionAndStratum("artisan", "artisan", 100).consumerKg();

        assertEquals(basicNeed * 0.5, artisanNeed, 1e-9);
        assertEquals(ServiceCategoryPolicy.load().residentRequirementCredits(100, "basic"),
                ServiceCategoryPolicy.load().residentRequirementCredits(100, "artisan"), 1e-9);
    }

    @Test
    void mixedProfessionSourcesKeepHighestExistingTierUntilIncomeReview() {
        var basic = new HouseholdIncomeStatus("basic", List.of(2.0), List.of(), List.of(2.0), 9, 0);
        var comfortable = new HouseholdIncomeStatus("comfortable", List.of(12.0), List.of(), List.of(12.0), 9, 0);
        var affluent = new HouseholdIncomeStatus("affluent", List.of(30.0), List.of(), List.of(30.0), 9, 20);

        var inherited = HouseholdIncomeStatusInheritance.forNewProfession("professional_service_worker", "affluent",
                Map.of("basic_source|basic", 900L, "comfortable_source|comfortable", 80L,
                        "affluent_source|affluent", 20L),
                Map.of("basic_source|basic", basic, "comfortable_source|comfortable", comfortable,
                        "affluent_source|affluent", affluent));

        assertEquals(affluent, inherited);
    }
}
