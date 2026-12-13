package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import com.spaceconquest.engine.*;
import java.util.Map;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HouseholdSelfEmploymentIncomeTest {
    @Test
    void recordsArtisanIncomeSeparatelyFromWagesAndPreservesItAcrossAccountUpdates() {
        var account = new HouseholdAccount("world", "system", "empire", "human", "farmer", 100,
                50, 20, 0, 0, 0, 0, Map.of(), 0, 0, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none(), HouseholdDurables.empty(),
                HouseholdWater.empty(), new HouseholdSkills(0, 0), 0, 0, 12.5);

        assertEquals(20, account.wageIncomeCredits(), 1e-9);
        assertEquals(12.5, account.selfEmploymentIncomeCredits(), 1e-9);
        assertEquals(12.5, account.withSavingsCredits(40).selfEmploymentIncomeCredits(), 1e-9);
    }

    @Test
    void recordsProductionLossesWithoutTreatingThemAsTaxableIncome() {
        var account = new HouseholdAccount("world", "system", "empire", "human", "farmer", 100,
                50, 20, 0, 0, 0, 0, Map.of(), 0, 0, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none(), HouseholdDurables.empty(),
                HouseholdWater.empty(), new HouseholdSkills(0, 0), 0, 0, -1);
        assertEquals(-1, account.selfEmploymentIncomeCredits());
        assertThrows(IllegalArgumentException.class, () -> new ArtisanHouseholdIncome(10, -1));
    }

    @Test
    void householdSettlementTaxesArtisanIncomeButKeepsItOutOfWagePayroll() throws Exception {
        assertHouseholdSettlement(75, 7.5);
    }

    @Test
    void householdSettlementDoesNotTaxRetainedOutput() throws Exception {
        assertHouseholdSettlement(0, 0);
    }

    private void assertHouseholdSettlement(double taxableEarnings, double expectedTax) throws Exception {
        var population = new Population("human", Map.of(25, 1_000L));
        var planet = new Planet("world", "World", "", 1, 9.81, 0, 0, 1,
                "TERRESTRIAL", "BREATHABLE", true, 0.5, List.of(), List.of(), List.of(population));
        var system = new SolarSystem("system", "System", "", 0, 0, 0, 1, 1, "Yellow",
                List.of(planet), List.of());
        var empire = new Empire("empire", "Empire", "human", "Individualist", 1_000, 0,
                List.of("system"), List.of(), Map.of(), List.of(), List.of());
        var state = GameState.builder().solarSystems(List.of(system)).empires(List.of(empire)).build();

        var result = new HouseholdEconomyProcessor().processPrepared(state,
                DataModelLoader.loadRaces(), false, null, Map.of(), Map.of("world/human/bureaucrat",
                        new ArtisanHouseholdIncome(100, taxableEarnings)));
        var household = result.householdAccounts().getFirst();

        assertEquals(100, household.selfEmploymentIncomeCredits(), 1e-9);
        assertEquals(0, household.wageIncomeCredits(), 1e-9);
        assertEquals(0, result.grossWagesByBody().getOrDefault("world", 0.0), 1e-9);
        assertEquals(expectedTax, result.incomeTaxByBody().getOrDefault("world", 0.0), 1e-9);
    }
}
