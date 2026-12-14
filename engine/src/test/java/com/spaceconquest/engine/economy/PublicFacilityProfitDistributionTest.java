package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SaveGameManager;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.util.ArrayList;
import java.util.List;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PublicFacilityProfitDistributionTest {
    @TempDir Path directory;

    @Test
    void remitsCashAboveOperatingReserveAndPaysTerritorialProfitTax() throws Exception {
        GameState initial = fundedPublicFoodFactory();

        var result = PublicFacilityProfitDistribution.settle(initial);

        assertEquals(1_000.0, operatingCash(result.state()), 1e-6,
                "The ten-day reserve keeps this facility's opening operating cash in place");
        assertEquals(100_000_000.0, result.state().empires().getFirst().treasuryCredits(), 1e-6);
        assertEquals(0.0, result.taxCollectedByBody().getOrDefault("site", 0.0), 1e-6);
    }

    @Test
    void retainsWorkingCashOnAnUnprofitableOrIdleDay() throws Exception {
        GameState initial = fundedPublicFoodFactory();
        var account = initial.industryAccounts().stream().filter(value -> "processor".equals(value.facilityId()))
                .findFirst().orElseThrow();
        var loss = new IndustryAccount("processor", java.util.Map.of(), java.util.Map.of(), java.util.Map.of(),
                0, 100, 50, 0, 0, 0);
        var state = initial.toBuilder().industryAccounts(initial.industryAccounts().stream()
                .map(value -> value.facilityId().equals("processor")
                        ? account.withOperatingCash(1_000).withDailyTransactions(loss) : value).toList()).build();

        var result = PublicFacilityProfitDistribution.settle(state);

        assertEquals(1_000.0, operatingCash(result.state()), 1e-6);
        assertEquals(100_000_000.0, result.state().empires().getFirst().treasuryCredits(), 1e-6);
        assertEquals(0.0, result.taxCollectedByBody().getOrDefault("site", 0.0), 1e-6);
    }

    @Test
    void profitableDayDoesNotSweepPreviouslyFundedWorkingCapital() throws Exception {
        GameState initial = fundedPublicFoodFactory();
        var accounts = initial.industryAccounts().stream()
                .map(account -> account.facilityId().equals("processor")
                        ? account.withOperatingCash(5_000) : account).toList();
        var result = PublicFacilityProfitDistribution.settle(initial.withIndustryAccounts(accounts));

        assertEquals(4_100.0, operatingCash(result.state()), 1e-6);
        assertEquals(100_000_675.0, result.state().empires().getFirst().treasuryCredits(), 1e-6);
        assertEquals(225.0, result.taxCollectedByBody().get("site"), 1e-6);
    }

    @Test
    void unpaidProfitTaxCarriesForwardUntilCashIsAvailableAboveTheOperatingReserve() throws Exception {
        GameState initial = fundedPublicFoodFactory();
        var taxShort = initial.withIndustryAccounts(initial.industryAccounts().stream()
                .map(account -> account.facilityId().equals("processor") ? account.withOperatingCash(300) : account)
                .toList());

        var first = PublicFacilityProfitDistribution.settle(taxShort);

        assertEquals(300.0, operatingCash(first.state()), 1e-6);
        assertEquals(225.0, first.state().businessLedger().unpaidPublicProfitTaxByFacility().get("processor"), 1e-6);
        assertEquals(0.0, first.taxCollectedByBody().getOrDefault("site", 0.0), 1e-6);
        var taxBatch = first.state().financialDebtLedger().journal().stream()
                .filter(batch -> batch.eventType().equals("PUBLIC_FACILITY_TAX_SETTLEMENT"))
                .findFirst().orElseThrow();
        assertEquals(225.0, taxBatch.postings().stream()
                .filter(posting -> posting.accountClass().equals("PROFIT_TAX_PAYABLE")
                        && posting.creditCredits() > 0)
                .mapToDouble(com.spaceconquest.engine.economy.FinancialPosting::creditCredits).sum(), 1e-6);

        var saveManager = new SaveGameManager(directory);
        var saveFile = directory.resolve("public-tax-liability.scsave").toFile();
        saveManager.save(saveFile, first.state(), 1, com.spaceconquest.engine.GameClock.START_TIME.toString());
        var restored = saveManager.load(saveFile).toGameState(first.state().turn(), first.state().status());
        assertEquals(first.state().businessLedger().unpaidPublicProfitTaxByFacility(),
                restored.businessLedger().unpaidPublicProfitTaxByFacility());
        assertEquals(first.state().businessLedger().publicProfitTaxOwnerByFacility(),
                restored.businessLedger().publicProfitTaxOwnerByFacility());
        assertEquals(first.state().businessLedger().publicProfitTaxBodyByFacility(),
                restored.businessLedger().publicProfitTaxBodyByFacility());

        var replenished = first.state().withIndustryAccounts(first.state().industryAccounts().stream()
                .map(account -> account.facilityId().equals("processor") ? account.withOperatingCash(1_200)
                        .withDailyTransactions(new IndustryAccount("processor", java.util.Map.of(), java.util.Map.of(),
                                java.util.Map.of(), 0, 100, 1_000, 0, 0, 0)) : account).toList());
        var second = PublicFacilityProfitDistribution.settle(replenished);

        assertEquals(1_000.0, operatingCash(second.state()), 1e-6);
        assertEquals(200.0, second.taxCollectedByBody().get("site"), 1e-6);
        assertEquals(100_000_000.0, second.state().empires().getFirst().treasuryCredits(), 1e-6);
        assertEquals(250.0, second.state().businessLedger().unpaidPublicProfitTaxByFacility().get("processor"), 1e-6);
        second.state().financialDebtLedger().journal().stream()
                .filter(batch -> batch.eventType().equals("PUBLIC_FACILITY_TAX_SETTLEMENT"))
                .forEach(batch -> assertEquals(
                        batch.postings().stream().mapToDouble(com.spaceconquest.engine.economy.FinancialPosting::debitCredits).sum(),
                        batch.postings().stream().mapToDouble(com.spaceconquest.engine.economy.FinancialPosting::creditCredits).sum(),
                        1e-6));
    }

    @Test
    void dismantledFacilityTaxLiabilityIsRecoveredFromItsOwnersTreasury() throws Exception {
        GameState initial = fundedPublicFoodFactory();
        var taxShort = initial.withIndustryAccounts(initial.industryAccounts().stream()
                .map(account -> account.facilityId().equals("processor") ? account.withOperatingCash(300) : account)
                .toList());
        var accrued = PublicFacilityProfitDistribution.settle(taxShort).state();
        assertEquals(225.0, accrued.businessLedger().unpaidPublicProfitTaxByFacility().get("processor"), 1e-6);
        assertEquals(accrued.industrialFacilities().stream().filter(facility -> facility.id().equals("processor"))
                .findFirst().orElseThrow().ownerEntityId(),
                accrued.businessLedger().publicProfitTaxOwnerByFacility().get("processor"));
        var dismantled = accrued.toBuilder()
                .industrialFacilities(accrued.industrialFacilities().stream()
                        .filter(facility -> !facility.id().equals("processor")).toList())
                .industryAccounts(accrued.industryAccounts().stream()
                        .filter(account -> !account.facilityId().equals("processor")).toList())
                .build();

        var recovered = PublicFacilityProfitDistribution.settle(dismantled);

        assertEquals(225.0, recovered.taxCollectedByBody().get("site"), 1e-6);
        assertEquals(99_999_775.0, recovered.state().empires().getFirst().treasuryCredits(), 1e-6);
        assertEquals(java.util.Map.of(), recovered.state().businessLedger().unpaidPublicProfitTaxByFacility());
        assertEquals(1, recovered.state().financialDebtLedger().journal().stream()
                .filter(batch -> batch.eventType().equals("PUBLIC_FACILITY_TAX_RECOVERY")).count(),
                () -> recovered.state().financialDebtLedger().journal().stream()
                        .map(com.spaceconquest.engine.economy.FinancialPostingBatch::eventType).toList().toString());
        assertEquals(225.0, recovered.state().financialDebtLedger().journal().stream()
                .filter(batch -> batch.eventType().equals("PUBLIC_FACILITY_TAX_RECOVERY"))
                .flatMap(batch -> batch.postings().stream())
                .filter(posting -> posting.accountClass().equals("PROFIT_TAX_PAYABLE")
                        && posting.debitCredits() > 0)
                .mapToDouble(com.spaceconquest.engine.economy.FinancialPosting::debitCredits).sum(), 1e-6);
    }

    private GameState fundedPublicFoodFactory() throws Exception {
        GameState state = BusinessTestWorld.create("food_processing");
        var facilities = new ArrayList<>(state.industrialFacilities());
        var old = facilities.stream().filter(facility -> "processor".equals(facility.id())).findFirst().orElseThrow();
        facilities.removeIf(facility -> "processor".equals(facility.id()));
        facilities.add(new IndustrialFacility(old.id(), old.planetId(), old.applicationId(), "owner",
                IndustrialFacility.PUBLIC_STATE, old.tier(), old.allocatedWorkers(), old.workerProfessionId(),
                false, 0, old.productionEquipment()));
        var day = new IndustryAccount("processor", java.util.Map.of(), java.util.Map.of(), java.util.Map.of(),
                0, 100, 1_000, 0, 0, 0);
        var accounts = new ArrayList<>(state.industryAccounts());
        accounts.removeIf(account -> "processor".equals(account.facilityId()));
        accounts.add(IndustryAccount.empty("processor").withOperatingCash(1_000).withDailyTransactions(day));
        var processor = facilities.stream().filter(facility -> "processor".equals(facility.id())).findFirst().orElseThrow();
        var processorAccount = accounts.stream().filter(account -> "processor".equals(account.facilityId()))
                .findFirst().orElseThrow();
        return state.toBuilder().industrialFacilities(List.of(processor)).industryAccounts(List.of(processorAccount)).build();
    }

    private double operatingCash(GameState state) {
        return state.industryAccounts().stream().filter(account -> "processor".equals(account.facilityId()))
                .mapToDouble(IndustryAccount::operatingCashCredits).findFirst().orElseThrow();
    }
}
