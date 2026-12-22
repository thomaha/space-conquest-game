package com.spaceconquest.engine;

import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.economy.SystemEconomyProcessor;
import com.spaceconquest.engine.economy.PublicSectorBudgetRequirements;
import com.spaceconquest.engine.economy.PublicAdministrationCapacity;
import com.spaceconquest.engine.economy.PublicSectorStaffingPolicy;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdEmployment;
import com.spaceconquest.engine.economy.HouseholdFoodPantry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class SystemEconomyProcessorTest {

    private SystemEconomyProcessor processor;

    @BeforeEach
    public void setUp() {
        processor = new SystemEconomyProcessor();
    }

    @Test
    public void testDefaultSystemEconomyCreation() {
        SystemEconomy economy = SystemEconomy.createDefault("sol", "terran_confederation", 10_000_000_000L);
        assertNotNull(economy);
        assertEquals("sol", economy.systemId());
        assertEquals("terran_confederation", economy.empireId());
        assertEquals(0.10, economy.taxRate(), 0.0);
        assertEquals(0.20, economy.middleTaxRate(), 0.0);
        assertEquals(0.30, economy.highTaxRate(), 0.0);
        assertEquals(1.0, economy.educationAllocation(), 0.001);
        assertEquals(1.0, economy.lawAndOrderAllocation(), 0.001);
        assertEquals(1.0, economy.healthAndWelfareAllocation(), 0.001);
        assertEquals(1.0, economy.infrastructureAllocation(), 0.001);
        assertEquals(1.0, economy.planetaryMilitiasAllocation(), 0.001);
        assertTrue(economy.totalBudgetCredits() > 0);
        assertEquals(5000.0, economy.accumulatedMilitiaInvestment(), 0.001);
        assertTrue(economy.employedTeachers() > 0);
        assertTrue(economy.employedPolice() > 0);
        assertTrue(economy.employedSoldiers() > 0);
    }

    @Test
    void defaultBudgetAndStaffingScaleWithCurrentPopulationWithoutCompounding() {
        SystemEconomy initial = SystemEconomy.createDefault("sol", "owner", 1_000_000L);
        assertEquals(PublicSectorBudgetRequirements.forPopulation(1_000_000).total(), initial.totalBudgetCredits(), 0.001);

        SystemEconomy reduced = processor.processSystemEconomy(initial, 500_000L, false);
        assertEquals(PublicSectorBudgetRequirements.forPopulation(500_000).total(), reduced.totalBudgetCredits(), 0.001);
        assertEquals(Math.round(500_000 * com.spaceconquest.engine.economy.WorkforceSkillPolicy.teacherTargetPerResident()),
                reduced.employedTeachers());

        SystemEconomy recovered = processor.processSystemEconomy(reduced, 1_000_000L, false);
        assertEquals(PublicSectorBudgetRequirements.forPopulation(1_000_000).total(), recovered.totalBudgetCredits(), 0.001);
        assertEquals(initial.budgetCreditsPerResident(), recovered.budgetCreditsPerResident(), 0.0);
    }

    @Test
    void systemServiceFundingPolicySurvivesBudgetAndDailyEconomyUpdates() {
        SystemEconomy configured = SystemEconomy.createDefault("sol", "owner", 1_000_000L)
                .withHouseholdServiceRequirementShare(0.63);
        SystemEconomy budgetAdjusted = configured.withBudgetAtPopulation(1_500.0, 1_000_000L);
        SystemEconomy updated = processor.processSystemEconomy(budgetAdjusted, 1_000_000L, false);

        assertEquals(0.63, budgetAdjusted.householdServiceRequirementShare(), 0.0);
        assertEquals(0.63, updated.householdServiceRequirementShare(), 0.0);
        assertThrows(IllegalArgumentException.class,
                () -> configured.withHouseholdServiceRequirementShare(1.01));
    }

    @Test
    void explicitTotalBudgetAdjustsUniformSectorCoverageRatherThanBypassingRequirements() {
        var full = SystemEconomy.createDefault("sol", "owner", 100_000);
        var half = full.withBudgetAtPopulation(full.totalBudgetCredits() * 0.5, 100_000);
        assertEquals(0.5, half.educationAllocation(), 1e-9);
        assertEquals(0.5, half.lawAndOrderAllocation(), 1e-9);
        assertEquals(0.5, half.healthAndWelfareAllocation(), 1e-9);
        assertEquals(full.totalBudgetCredits() * 0.5, half.budgetAtPopulation(100_000), 1e-6);
    }

    @Test
    void emptySystemHasNoPopulationBasedBudgetOrPublicJobTargets() {
        SystemEconomy empty = processor.processSystemEconomy(
                SystemEconomy.createDefault("sol", "owner", 1_000_000L), 0L, false);
        assertEquals(0.0, empty.totalBudgetCredits(), 0.0);
        assertEquals(0, empty.employedTeachers());
        assertEquals(0, empty.employedScientists());
        assertEquals(0, empty.employedPolice());
        assertEquals(0, empty.employedMedicalWorkers());
        assertEquals(0, empty.employedEngineers());
        assertEquals(0, empty.employedTechnicians());
        assertEquals(0, empty.employedSoldiers());
        assertEquals(0, empty.recruitableSoldiers());
    }

    @Test
    public void sectorSlidersAreIndependentCoverageLevels() {
        SystemEconomy economy = SystemEconomy.createDefault("sol", "owner", 1_000_000L);
        var reduced = new SystemEconomy("sol", "owner", 0.5, 1, 1, 1, 1,
                economy.totalBudgetCredits(), 0, 1, 1, 1, 1, 1,
                economy.employedTeachers(), economy.employedScientists(), economy.employedPolice(),
                economy.employedMedicalWorkers(), economy.employedEngineers(), economy.employedTechnicians(),
                economy.employedSoldiers(), economy.recruitableSoldiers(), 0.2, 0.0,
                economy.budgetCreditsPerResident(), economy.householdServiceRequirementShare());
        var updated = processor.processSystemEconomy(reduced, 1_000_000, false);
        assertEquals(0.5, updated.educationLevel(), 1e-12);
        assertEquals(1.0, updated.lawAndOrderLevel(), 1e-12);
        assertEquals(PublicSectorBudgetRequirements.forPopulation(1_000_000).fundedTotal(reduced),
                updated.totalBudgetCredits(), 0.001);
    }

    @Test
    public void testMilitiaCombatEfficiency() {
        // Zero investment -> 0.30 floor
        assertEquals(0.30, processor.calculateMilitiaCombatEfficiency(0.0), 0.001);

        // 5000 investment -> 0.60
        assertEquals(0.60, processor.calculateMilitiaCombatEfficiency(5000.0), 0.001);

        // 10000+ investment -> 0.90 cap
        assertEquals(0.90, processor.calculateMilitiaCombatEfficiency(10000.0), 0.001);
        assertEquals(0.90, processor.calculateMilitiaCombatEfficiency(25000.0), 0.001);
    }

    @Test
    public void testTurnProcessingAndMilitiaInvestmentDecay() {
        long pop = 5_000_000L;
        SystemEconomy initial = new SystemEconomy(
                "sol", "terran_confederation",
                0.20, 0.20, 0.20, 0.20, 0.20,
                60_000_000.0, // legacy field is ignored in favor of modeled requirements
                6000.0,  // initial militia investment
                1.0, 1.0, 1.0, 1.0, 1.0,
                2500, 1500, 4000, 2000, 5000, 7500, 6000, 25000, 0.10
        );

        SystemEconomy updated = processor.processSystemEconomy(initial, pop, false);
        assertNotNull(updated);

        double expectedMilitiaInvestment = 6000 * 0.95
                + updated.sectorBudgetAtPopulation(pop, "militia");
        assertEquals(expectedMilitiaInvestment, updated.accumulatedMilitiaInvestment(), 0.001);
        assertEquals(0.20, updated.educationLevel(), 0.001);
        assertEquals(0.20, updated.planetaryMilitiaLevel(), 0.001);

        assertTrue(updated.employedTeachers() >= 500);
        assertTrue(updated.employedPolice() >= 800);
        assertTrue(updated.employedSoldiers() >= 1200);
    }

    @Test
    public void testHappinessModifierCalculation() {
        // Balanced baseline 1.0 across all 5 sectors -> net 0.0 happiness modifier
        SystemEconomy balanced = SystemEconomy.createDefault("sol", "terran_confederation", 1_000_000L);
        assertEquals(0.0, processor.calculateHappinessModifier(balanced), 0.001);

        // Elevated funding (all sectors at 1.5) -> (0.5 * 5) * 0.05 = +0.125 (+12.5% happiness)
        SystemEconomy elevated = new SystemEconomy(
                "sol", "terran_confederation",
                0.20, 0.20, 0.20, 0.20, 0.20,
                3000.0, 5000.0,
                1.5, 1.5, 1.5, 1.5, 1.5,
                100, 100, 100, 100, 100, 100, 100, 500, 0.10
        );
        assertEquals(0.125, processor.calculateHappinessModifier(elevated), 0.001);

        // Underfunded austerity (all sectors at 0.5) -> (-0.5 * 5) * 0.05 = -0.125 (-12.5% happiness)
        SystemEconomy austerity = new SystemEconomy(
                "sol", "terran_confederation",
                0.20, 0.20, 0.20, 0.20, 0.20,
                1000.0, 5000.0,
                0.5, 0.5, 0.5, 0.5, 0.5,
                100, 100, 100, 100, 100, 100, 100, 500, 0.10
        );
        assertEquals(-0.125, processor.calculateHappinessModifier(austerity), 0.001);
    }

    @Test
    public void testHiveMindSocietyExemption() {
        SystemEconomy hiveEco = new SystemEconomy(
                "hive_cluster", "hive_mind_empire",
                0.50, 0.10, 0.10, 0.10, 0.20,
                10000.0, 5000.0,
                1.5, 0.5, 0.5, 0.5, 1.0,
                100, 100, 100, 100, 100, 100, 100, 500, 0.0
        );

        SystemEconomy result = processor.processSystemEconomy(hiveEco, 2_000_000L, true);
        assertNotNull(result);
        assertEquals(0.0, result.totalBudgetCredits(), 0.001, "Hive Minds bypass currency budgets");
        assertEquals(1.0, result.educationLevel(), 0.001, "Hive Minds maintain uniform 1.0 baseline efficiency");
        assertEquals(1.0, result.lawAndOrderLevel(), 0.001);
        assertEquals(1.0, result.healthAndWelfareLevel(), 0.001);
        assertEquals(1.0, result.infrastructureLevel(), 0.001);
        assertEquals(1.0, result.planetaryMilitiaLevel(), 0.001);
    }

    @Test
    public void testProcessSystemEconomiesGameStateIntegration() {
        Planet earth = new Planet(
                "earth", "Earth", "Homeworld", 5.97e24, 9.81, 1.0, 0.0, 12742.0, "TERRESTRIAL",
                "BREATHABLE", true, 0.70, List.of("iron_ore"), List.of(),
                List.of(new Population("human", Map.of(25, 1_000_000L)))
        );
        SolarSystem sol = new SolarSystem("sol", "Sol", "G-Type", 0.0, 0.0, 0.0, 1.0, 1392700.0, "#fff5f0", List.of(earth), List.of());

        Empire empire = new Empire(
                "terran_confederation", "Terran Confederation", "human", "Individualist",
                50_000.0, 0.15, List.of("sol"), List.of(), Map.of(), List.of(), List.of()
        );

        SystemEconomy economy = SystemEconomy.createDefault("sol", "terran_confederation", 1_000_000L);

        GameState state = GameState.builder()
                .turn(1)
                .status("RUNNING")
                .solarSystems(List.of(sol))
                .empires(List.of(empire))
                .systemEconomies(List.of(economy))
                .build();

        SystemEconomyProcessor.SystemEconomyTurnResult result = processor.processSystemEconomies(state);
        assertNotNull(result);
        assertEquals(1, result.updatedEconomies().size());
        assertEquals(1, result.updatedEmpires().size());

        var ownership = com.spaceconquest.engine.scenario.SocietalEconomicOwnershipPolicy.load()
                .forSociety(empire.societyStructure());
        assertEquals(Math.round(1_000_000
                        * PublicSectorStaffingPolicy.load().techniciansPerResident()
                        * ownership.publicServiceDeliveryShare()),
                result.updatedEconomies().getFirst().employedTechnicians());

        Empire updatedEmpire = result.updatedEmpires().getFirst();
        assertEquals(50_000.0, updatedEmpire.treasuryCredits(), 0.001,
                "Budget spending is recorded by municipal balance sheets, not deducted from the empire here");
    }

    @Test
    void publicServicesAllocationScalesBureaucratTargetsAndPaidStaffingImprovesPublicCapacity() {
        long population = 1_000_000L;
        SystemEconomy economy = SystemEconomy.createDefault("sol", "terran_confederation", population);
        long fullTarget = PublicAdministrationCapacity.targetWorkers(population, 1.0);
        assertEquals((long) Math.floor(population
                * PublicSectorStaffingPolicy.load().bureaucratsPerResident()), fullTarget);
        assertEquals((long) Math.floor(fullTarget * 0.5),
                PublicAdministrationCapacity.targetWorkers(population, 0.5));

        long paidBureaucrats = fullTarget / 2;
        HouseholdAccount bureaucrats = new HouseholdAccount("earth", "sol", "terran_confederation",
                "human", "bureaucrat", paidBureaucrats, 0, 0, 0, 0, 0, 0, Map.of(),
                1, 1, 0, 0, null,
                new HouseholdEmployment(paidBureaucrats, paidBureaucrats, 0, 0, 0, 0),
                null, null, null, 0, 0, 0, HouseholdFoodPantry.empty());
        Planet earth = new Planet("earth", "Earth", "Homeworld", 5.97e24, 9.81, 1.0, 0.0,
                12742.0, "TERRESTRIAL", "BREATHABLE", true, 0.70, List.of("iron_ore"), List.of(),
                List.of(new Population("human", Map.of(25, population))));
        SolarSystem sol = new SolarSystem("sol", "Sol", "G-Type", 0, 0, 0, 1, 1392700,
                "#fff5f0", List.of(earth), List.of());
        Empire empire = new Empire("terran_confederation", "Terran Confederation", "human", "Individualist",
                50_000.0, 0.15, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        GameState state = GameState.builder().turn(1).status("RUNNING").solarSystems(List.of(sol))
                .empires(List.of(empire)).systemEconomies(List.of(economy))
                .householdAccounts(List.of(bureaucrats)).build();

        var result = processor.processSystemEconomies(state);
        SystemEconomy updated = result.updatedEconomies().getFirst();
        double expectedEfficiency = PublicAdministrationCapacity.efficiencyMultiplier(paidBureaucrats, fullTarget);
        assertTrue(expectedEfficiency < 1.0);
        assertEquals(expectedEfficiency, updated.educationLevel(), 1e-9);
        assertEquals(expectedEfficiency, updated.lawAndOrderLevel(), 1e-9);
        assertEquals(expectedEfficiency, updated.healthAndWelfareLevel(), 1e-9);
        assertEquals(expectedEfficiency, updated.infrastructureLevel(), 1e-9);
        assertEquals(expectedEfficiency, updated.planetaryMilitiaLevel(), 1e-9);
        assertTrue(updated.employedPolice() < economy.employedPolice());
    }

    @Test
    void publicInfrastructureStaffingFollowsSocietyServiceDeliveryShare() {
        long population = 1_000_000L;
        SystemEconomy economy = SystemEconomy.createDefault("sol", "terran_confederation", population);
        var individualist = processor.processSystemEconomy(economy, population, -1, false, 0.40);
        var collectivist = processor.processSystemEconomy(economy, population, -1, false, 0.70);

        assertEquals(Math.round(population * PublicSectorStaffingPolicy.load().engineersPerResident() * 0.40),
                individualist.employedEngineers());
        assertEquals(Math.round(population * PublicSectorStaffingPolicy.load().techniciansPerResident() * 0.40),
                individualist.employedTechnicians());
        assertEquals(Math.round(population * PublicSectorStaffingPolicy.load().techniciansPerResident() * 0.70),
                collectivist.employedTechnicians());
    }
}
