package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HouseholdSavingsCustodyTest {
    @Test
    void professionMovementCarriesSavingsWithTheChangingPopulation() {
        HouseholdAccount farmers = household("farmer", 100, 1_000);
        HouseholdAccount scientists = household("scientist", 100, 2_000);
        Map<String, HouseholdAccount> previous = Map.of(farmers.key(), farmers, scientists.key(), scientists);

        Map<String, Double> moved = HouseholdSavingsCustody.allocate("earth",
                Map.of(farmers.key(), 60L, scientists.key(), 140L), previous);

        assertEquals(600.0, moved.get(farmers.key()), 1e-9);
        assertEquals(2_400.0, moved.get(scientists.key()), 1e-9);
        assertEquals(3_000.0, moved.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
    }

    @Test
    void artisanEntrantsReceiveOnlyConfiguredShareOfTransferredSavings() {
        HouseholdAccount farmers = household("farmer", 100, 1_000);
        Map<String, HouseholdAccount> previous = Map.of(farmers.key(), farmers);
        String artisans = HouseholdAccount.key("earth", "human", "artisan", "artisan");

        Map<String, Double> moved = HouseholdSavingsCustody.allocate("earth",
                Map.of(farmers.key(), 50L, artisans, 50L), previous, 0.10);

        assertEquals(50.0, moved.get(artisans), 1e-9);
        assertEquals(950.0, moved.get(farmers.key()), 1e-9);
        assertEquals(1_000.0, moved.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
    }

    @Test
    void populationLossLeavesRemainingSavingsInTheEstateAccount() {
        HouseholdAccount farmers = household("farmer", 100, 1_000);

        Map<String, Double> retained = HouseholdSavingsCustody.allocate("earth", Map.of(),
                Map.of(farmers.key(), farmers));

        assertEquals(1_000.0, retained.get(farmers.key()), 1e-9);
    }

    @Test
    void financialJournalRecordsTheSameProfessionTransferWithoutCreatingCash() {
        HouseholdAccount farmers = household("farmer", 100, 1_000);
        HouseholdAccount scientists = household("scientist", 100, 2_000);
        Map<String, HouseholdAccount> previous = Map.of(farmers.key(), farmers, scientists.key(), scientists);
        Map<String, Double> allocated = HouseholdSavingsCustody.allocate("earth",
                Map.of(farmers.key(), 60L, scientists.key(), 140L), previous);

        FinancialDebtLedger ledger = FinancialDebtLedger.empty()
                .recordHouseholdSavingsReassignment("earth", previous, allocated, 1);
        var batch = ledger.journal().getFirst();

        assertEquals("HOUSEHOLD_SAVINGS_REASSIGNMENT", batch.eventType());
        assertEquals(400.0, amount(batch, farmers.key(), false), 1e-9);
        assertEquals(400.0, amount(batch, scientists.key(), true), 1e-9);
        assertEquals(batch.postings().stream().mapToDouble(FinancialPosting::debitCredits).sum(),
                batch.postings().stream().mapToDouble(FinancialPosting::creditCredits).sum(), 1e-9);
    }

    @Test
    void largeFractionalReassignmentsRemainBalancedWithinLedgerPrecision() {
        HouseholdAccount farmers = household("farmer", 1_000_000_000L, 9_876_543_210.12);
        HouseholdAccount technicians = household("technician", 800_000_000L, 7_654_321_098.76);
        HouseholdAccount service = household("service_worker", 600_000_000L, 6_543_210_987.65);
        Map<String, HouseholdAccount> previous = Map.of(
                farmers.key(), farmers, technicians.key(), technicians, service.key(), service);
        Map<String, Double> allocated = HouseholdSavingsCustody.allocate("earth", Map.of(
                farmers.key(), 912_345_678L, technicians.key(), 988_765_432L, service.key(), 498_888_890L), previous);

        FinancialDebtLedger ledger = FinancialDebtLedger.empty()
                .recordHouseholdSavingsReassignment("earth", previous, allocated, 1);
        var batch = ledger.journal().getFirst();
        assertEquals(batch.postings().stream().mapToDouble(FinancialPosting::debitCredits).sum(),
                batch.postings().stream().mapToDouble(FinancialPosting::creditCredits).sum(), 1e-6);
    }

    @Test
    void smallSavingsAllocationRemainderIsExplicitlyJournaledAsRounding() {
        HouseholdAccount farmers = household("farmer", 100, 1_000);
        HouseholdAccount technicians = household("technician", 100, 2_000);
        Map<String, HouseholdAccount> previous = Map.of(farmers.key(), farmers, technicians.key(), technicians);
        Map<String, Double> allocated = Map.of(farmers.key(), 1_000.0004, technicians.key(), 1_999.9999);

        var ledger = FinancialDebtLedger.empty()
                .recordHouseholdSavingsReassignment("earth", previous, allocated, 1);
        var batch = ledger.journal().getFirst();

        assertEquals(batch.postings().stream().mapToDouble(FinancialPosting::debitCredits).sum(),
                batch.postings().stream().mapToDouble(FinancialPosting::creditCredits).sum(), 1e-9);
        assertEquals(1, batch.postings().stream()
                .filter(posting -> posting.accountClass().equals("ROUNDING_EQUITY")).count());
    }

    @Test
    void veryLargeFractionalReassignmentsReconcileFloatingPointUlp() {
        HouseholdAccount farmers = household("farmer", 1_000_000_000L, 987_654_321_012.0);
        HouseholdAccount technicians = household("technician", 800_000_000L, 765_432_109_876.0);
        HouseholdAccount service = household("service_worker", 600_000_000L, 654_321_098_765.0);
        Map<String, HouseholdAccount> previous = Map.of(
                farmers.key(), farmers, technicians.key(), technicians, service.key(), service);
        Map<String, Double> allocated = HouseholdSavingsCustody.allocate("earth", Map.of(
                farmers.key(), 912_345_678L, technicians.key(), 988_765_432L, service.key(), 498_888_890L), previous);

        double before = previous.values().stream().mapToDouble(HouseholdAccount::savingsCredits).sum();
        double after = allocated.values().stream().mapToDouble(Double::doubleValue).sum();
        assertEquals(before, after, 0.01);
    }

    private HouseholdAccount household(String profession, long headcount, double savings) {
        return new HouseholdAccount("earth", "sol", "empire", "human", profession,
                headcount, savings, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none());
    }

    private double amount(FinancialPostingBatch batch, String accountId, boolean debit) {
        return batch.postings().stream().filter(posting -> posting.accountType().equals("HOUSEHOLD")
                        && posting.accountId().equals(accountId) && posting.accountClass().equals("CASH"))
                .mapToDouble(posting -> debit ? posting.debitCredits() : posting.creditCredits()).sum();
    }
}
