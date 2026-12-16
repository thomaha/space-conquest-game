package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CorporateDividendSettlementTest {
    @Test
    void recordsDividendAsItsOwnHouseholdIncomeComponent() {
        HouseholdAccount account = household("basic", 10).recordIncome(1, 12, 2, 30);

        assertEquals(30, account.dividendIncomeCredits(), 1e-9);
        assertEquals(360, account.incomeStatus().observedThirtyDayIncomeRunRateCredits(), 1e-9);
    }

    @Test
    void distributesConfiguredProfitShareAcrossHouseholdStrataAndBooksCashTransfer() {
        var state = state(366);

        var result = CorporateDividendSettlement.settle(state);

        assertEquals(900, result.corporations().getFirst().liquidCapitalReserves(), 1e-9);
        assertEquals(0.05, result.dailyIncomePerResidentByBodyRaceStratum()
                .get("earth/human/basic"), 1e-9);
        assertEquals(0.30, result.dailyIncomePerResidentByBodyRaceStratum()
                .get("earth/human/comfortable"), 1e-9);
        assertEquals(0.65, result.dailyIncomePerResidentByBodyRaceStratum()
                .get("earth/human/affluent"), 1e-9);
        assertEquals(3, result.financialDebtLedger().journal().size());
        assertEquals(100, result.financialDebtLedger().journal().stream()
                .mapToDouble(batch -> batch.postings().stream()
                        .filter(posting -> "DIVIDEND_INCOME".equals(posting.accountClass()))
                        .mapToDouble(FinancialPosting::creditCredits).sum())
                .sum(), 1e-9);
    }

    @Test
    void doesNotPayDailyBetweenAnnualDividendDates() {
        GameState state = state(365);

        var result = CorporateDividendSettlement.settle(state);

        assertEquals(1_000, result.corporations().getFirst().liquidCapitalReserves(), 1e-9);
        assertEquals(0, result.financialDebtLedger().journal().size());
    }

    private GameState state(long turn) {
        var corporation = new Corporation("corp", "Corp", "empire", "earth", "GENERAL",
                1_000, List.of(), List.of(), List.of());
        var empire = new Empire("empire", "Empire", "human", "Individualist", 0, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var taxAccount = new CorporateTaxAccount("corp", 0, 0, 1_000, 0, 0,
                0, 0, "empire", Map.of(), 0);
        return GameState.builder().turn(turn).corporations(List.of(corporation)).empires(List.of(empire))
                .corporateTaxAccounts(List.of(taxAccount))
                .householdAccounts(List.of(household("basic", 100), household("comfortable", 100),
                        household("affluent", 100)))
                .build();
    }

    private HouseholdAccount household(String stratum, long residents) {
        return new HouseholdAccount("earth", "sol", "empire", "human", stratum, residents,
                0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none())
                .withIncomeStatus(new HouseholdIncomeStatus(stratum, List.of(), -1));
    }
}
