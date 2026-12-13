package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.industry.ProductionWork;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArtisanOutputCompensationTest {
    @Test
    void artisanalCaptureFisheryUsesOutputShareDefinedByApplicationData() {
        var work = ProductionWork.definition("artisanal_capture_fisheries");

        assertTrue(work != null);
        assertEquals(ProductionWork.Definition.OUTPUT_SHARE, work.compensationMode());
        assertTrue(work.populationInitiated());
        assertEquals(1.0, work.householdRetentionShareByOutput().get("animal_source_food"), 1e-9);
    }

    @Test
    void artisanalMiningRoutesUseOutputShareInsteadOfFormalPayroll() {
        for (String application : List.of("artisanal_gold_mining", "artisanal_copper_cobalt_mining",
                "artisanal_tin_ore_extraction", "artisanal_construction_aggregate_quarrying",
                "artisanal_sand_gravel_extraction", "artisanal_tungsten_ore_extraction")) {
            var work = ProductionWork.definition(application);

            assertTrue(work != null, application);
            assertEquals(ProductionWork.Definition.OUTPUT_SHARE, work.compensationMode(), application);
            assertTrue(work.populationInitiated(), application);
        }
    }

    @Test
    void populationLedArtisanRecipesAreNotRunAsFacilityProduction() {
        var application = "artisanal_gold_mining";
        var equipment = ProductionWork.initialEquipment(application);
        var facility = new com.spaceconquest.engine.industry.IndustrialFacility("artisan-mine", "body",
                application, "empire", com.spaceconquest.engine.industry.IndustrialFacility.PUBLIC_STATE,
                1, 100, equipment.operatorProfession(), false, 0, equipment);

        assertNull(com.spaceconquest.engine.industry.DevelopedFactory.recipe(facility));
        assertNull(ProductionWork.definition(com.spaceconquest.engine.GameState.builder().build(), facility));
    }

    @Test
    void consumerGoodsInputsCanBeRetainedFromArtisanalOreProduction() {
        assertEquals(1.0, ProductionWork.definition("artisanal_gold_mining")
                .householdRetentionShareByOutput().get("gold_ore"), 1e-9);
        assertEquals(1.0, ProductionWork.definition("artisanal_copper_cobalt_mining")
                .householdRetentionShareByOutput().get("copper_cobalt_ore"), 1e-9);
        assertEquals(1.0, ProductionWork.definition("artisanal_tin_ore_extraction")
                .householdRetentionShareByOutput().get("tin_ore"), 1e-9);
    }

    @Test
    void artisanCapacityRequiresRealizedOutputAndIsBoundedByOpenJobsAndStaff() {
        assertEquals(0, ArtisanProductionCapacity.viableWorkers(100, 80, java.util.Map.of()));
        assertEquals(0, ArtisanProductionCapacity.viableWorkers(100, 80, java.util.Map.of("ore", 0.0)));
        assertEquals(35, ArtisanProductionCapacity.viableWorkers(100, 35, java.util.Map.of("ore", 1.0)));
        assertEquals(20, ArtisanProductionCapacity.viableWorkers(20, 35, java.util.Map.of("ore", 1.0)));
    }

    @Test
    void retainedOutputSurvivesDailyFinancialAndPayrollUpdatesUntilHouseholdSettlement() {
        var day = com.spaceconquest.engine.industry.IndustryAccount.empty("fishery")
                .withHouseholdRetainedKg(java.util.Map.of("animal_source_food", 15.0));

        var settled = com.spaceconquest.engine.industry.IndustryAccount.empty("fishery")
                .withDailyTransactions(day).withOperatingCash(100).withPowerSale(3)
                .withDailyPayroll(2, 1);

        assertEquals(15, settled.householdRetainedKg().get("animal_source_food"), 1e-9);
    }

    @Test
    void outputSharePaymentDebitsSellerAndCreditsHouseholdInBalancedBatch() {
        var ledger = FinancialDebtLedger.empty().recordArtisanPayments(List.of(
                new HouseholdEconomyProcessor.ArtisanPayment("body/race/farmer", "INDUSTRY_ACCOUNT",
                        "fishery-1", "OPERATING_CASH", "fishery-1", 12.5)), 4);

        var batch = ledger.journal().getLast();
        assertEquals("ARTISAN_OUTPUT_SETTLEMENT", batch.eventType());
        assertEquals(4, batch.turn());
        assertEquals(25, batch.postings().stream().mapToDouble(FinancialPosting::debitCredits).sum(), 1e-9);
        assertEquals(25, batch.postings().stream().mapToDouble(FinancialPosting::creditCredits).sum(), 1e-9);
        assertTrue(batch.postings().stream().anyMatch(posting -> posting.accountType().equals("HOUSEHOLD")
                && posting.accountClass().equals("SELF_EMPLOYMENT_INCOME")
                && posting.creditCredits() == 12.5));
    }
}
