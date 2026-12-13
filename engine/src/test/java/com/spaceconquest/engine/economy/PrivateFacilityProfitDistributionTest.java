package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustryAccount;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PrivateFacilityProfitDistributionTest {
    @Test
    void dailyBusinessSettlementRemitsProfitBeforeAssessingCorporateTax() throws Exception {
        GameState state = BusinessTestWorld.create("industrial_soil_cultivation");
        IndustryAccount day = new IndustryAccount("producer", Map.of(), Map.of(), Map.of(),
                100, 100, 1_200, 0, 0, 0);
        IndustryAccount funded = IndustryAccount.empty("producer").withOperatingCash(5_000)
                .withDailyTransactions(day);
        state = state.toBuilder().industryAccounts(List.of(funded, state.industryAccounts().get(1),
                state.industryAccounts().get(2))).build();

        GameState settled = BusinessSettlement.closeDay(state).state();

        double remitted = settled.financialDebtLedger().journal().stream()
                .filter(batch -> batch.eventType().equals("PRIVATE_FACILITY_PROFIT_REMITTANCE"))
                .flatMap(batch -> batch.postings().stream())
                .filter(posting -> posting.accountType().equals("CORPORATION")
                        && posting.accountId().equals("producer-owner")
                        && posting.accountClass().equals("CASH"))
                .mapToDouble(posting -> posting.debitCredits()).sum();
        assertEquals(920.0, remitted, 1e-9);
        double taxPaid = settled.corporateTaxAccounts().stream()
                .filter(account -> account.corporationId().equals("producer-owner"))
                .findFirst().orElseThrow().paidTaxCredits();
        org.junit.jupiter.api.Assertions.assertTrue(taxPaid > 0.0,
                "the daily settlement can collect corporate tax after the remittance");
    }

    @Test
    void remitsOnlyRealizedProfitAboveTheFactoryWorkingReserve() throws Exception {
        GameState state = BusinessTestWorld.create("industrial_soil_cultivation");
        IndustryAccount day = new IndustryAccount("producer", Map.of(), Map.of(), Map.of(),
                100, 100, 1_100, 0, 0, 0);
        IndustryAccount funded = IndustryAccount.empty("producer").withOperatingCash(5_000)
                .withDailyTransactions(day).withMaintenanceCost(100);
        state = state.withIndustryAccounts(List.of(funded, state.industryAccounts().get(1),
                state.industryAccounts().get(2)));

        GameState settled = PrivateFacilityProfitDistribution.settle(state);

        double remitted = settled.financialDebtLedger().journal().stream()
                .filter(batch -> batch.eventType().equals("PRIVATE_FACILITY_PROFIT_REMITTANCE"))
                .flatMap(batch -> batch.postings().stream())
                .filter(posting -> posting.accountType().equals("CORPORATION")
                        && posting.accountId().equals("producer-owner")
                        && posting.accountClass().equals("CASH"))
                .mapToDouble(posting -> posting.debitCredits()).sum();
        IndustryAccount closing = settled.industryAccounts().stream()
                .filter(account -> account.facilityId().equals("producer")).findFirst().orElseThrow();

        assertEquals(800.0, remitted, 1e-9, "profit remittance is capped by cash above the reserve");
        assertEquals(4_200.0, closing.operatingCashCredits(), 1e-9);
        assertEquals(10_000_800.0, settled.corporations().stream()
                .filter(corporation -> corporation.id().equals("producer-owner"))
                .findFirst().orElseThrow().liquidCapitalReserves(), 1e-9);
    }

    @Test
    void doesNotTransferIdleCashOrLosses() throws Exception {
        GameState state = BusinessTestWorld.create("industrial_soil_cultivation");
        IndustryAccount idle = IndustryAccount.empty("producer").withOperatingCash(5_000);
        state = state.withIndustryAccounts(List.of(idle, state.industryAccounts().get(1),
                state.industryAccounts().get(2)));

        GameState settled = PrivateFacilityProfitDistribution.settle(state);

        assertEquals(5_000.0, settled.industryAccounts().getFirst().operatingCashCredits(), 1e-9);
        assertEquals(10_000_000.0, settled.corporations().stream()
                .filter(corporation -> corporation.id().equals("producer-owner"))
                .findFirst().orElseThrow().liquidCapitalReserves(), 1e-9);
    }
}
