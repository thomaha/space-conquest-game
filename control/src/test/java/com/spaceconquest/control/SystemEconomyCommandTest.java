package com.spaceconquest.control;

import com.spaceconquest.control.command.SetSystemEconomyBudgetCommand;
import com.spaceconquest.control.command.SetSystemServiceFundingPolicyCommand;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.economy.PublicSectorBudgetRequirements;
import com.spaceconquest.engine.economy.PlanetaryBalanceSheet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class SystemEconomyCommandTest {

    private GameState baseState;
    private SolarSystem sol;
    private Empire empire;

    @BeforeEach
    public void setUp() {
        Planet earth = new Planet(
                "earth", "Earth", "Homeworld", 5.97e24, 9.81, 1.0, 0.0, 12742.0, "TERRESTRIAL",
                "BREATHABLE", true, 0.70, List.of("iron_ore"), List.of(),
                List.of(new Population("human", Map.of(25, 2_000_000L)))
        );
        sol = new SolarSystem("sol", "Sol", "G-Type", 0.0, 0.0, 0.0, 1.0, 1392700.0, "#fff5f0", List.of(earth), List.of());

        empire = new Empire(
                "terran_confederation", "Terran Confederation", "human", "Individualist",
                50_000.0, 0.15, List.of("sol"), List.of(), Map.of(), List.of(), List.of()
        );

        SystemEconomy economy = SystemEconomy.createDefault("sol", "terran_confederation", 2_000_000L);

        baseState = GameState.builder()
                .turn(1)
                .status("RUNNING")
                .solarSystems(List.of(sol))
                .empires(List.of(empire))
                .systemEconomies(List.of(economy))
                .build();
    }

    @Test
    public void testCommandValidation() {
        SetSystemEconomyBudgetCommand valid = new SetSystemEconomyBudgetCommand(
                "terran_confederation", "sol", 0.40, 0.15, 0.15, 0.15, 0.15, 0.12
        );
        assertTrue(valid.validate(baseState));

        // Unknown empire
        SetSystemEconomyBudgetCommand invalidEmpire = new SetSystemEconomyBudgetCommand(
                "unknown_empire", "sol", 0.20, 0.20, 0.20, 0.20, 0.20, 0.10
        );
        assertFalse(invalidEmpire.validate(baseState));

        // Funding share outside its range
        SetSystemEconomyBudgetCommand invalidShare = new SetSystemEconomyBudgetCommand(
                "terran_confederation", "sol", -0.01, 0.20, 0.20, 0.20, 0.20, 0.10
        );
        assertFalse(invalidShare.validate(baseState));

        // System not owned by empire
        SetSystemEconomyBudgetCommand unownedSystem = new SetSystemEconomyBudgetCommand(
                "terran_confederation", "alpha_centauri", 0.20, 0.20, 0.20, 0.20, 0.20, 0.10
        );
        assertFalse(unownedSystem.validate(baseState));

        SetSystemEconomyBudgetCommand subsidy = new SetSystemEconomyBudgetCommand(
                "terran_confederation", "sol", 0.20, 0.20, 0.20, 0.20, 0.20,
                0.10, -0.50
        );
        assertTrue(subsidy.validate(baseState));
        assertFalse(new SetSystemEconomyBudgetCommand(
                "terran_confederation", "sol", 0.20, 0.20, 0.20, 0.20, 0.20,
                0.10, 1.01).validate(baseState));
        assertFalse(new SetSystemEconomyBudgetCommand(
                "terran_confederation", "sol", Double.NaN, 0.20, 0.20, 0.20, 0.20,
                0.10, 0.0).validate(baseState));
        assertFalse(new SetSystemEconomyBudgetCommand(
                "terran_confederation", "sol", 0.20, 0.20, 0.20, 0.20, 0.20,
                Double.POSITIVE_INFINITY, 0.0).validate(baseState));
    }

    @Test
    public void testCommandApplyUpdatesAllocationsAndIndices() {
        // The sector sliders fund 40% of education need and 15% of each other sector need.
        SetSystemEconomyBudgetCommand cmd = new SetSystemEconomyBudgetCommand(
                "terran_confederation", "sol", 0.40, 0.15, 0.15, 0.15, 0.15, 0.25, -0.50
        );

        GameState updatedState = cmd.apply(baseState);
        assertNotNull(updatedState);

        SystemEconomy updatedEconomy = updatedState.systemEconomies().stream()
                .filter(se -> se.systemId().equals("sol"))
                .findFirst()
                .orElse(null);

        assertNotNull(updatedEconomy);
        assertEquals(0.40, updatedEconomy.educationAllocation(), 0.001);
        assertEquals(0.15, updatedEconomy.lawAndOrderAllocation(), 0.001);
        assertEquals(0.15, updatedEconomy.healthAndWelfareAllocation(), 0.001);
        assertEquals(0.15, updatedEconomy.infrastructureAllocation(), 0.001);
        assertEquals(0.15, updatedEconomy.planetaryMilitiasAllocation(), 0.001);
        assertEquals(PublicSectorBudgetRequirements.forSystem(updatedState, "sol", "terran_confederation", 2_000_000,
                updatedEconomy.householdServiceRequirementShare())
                .fundedTotal(updatedEconomy), updatedEconomy.totalBudgetCredits(), 0.001);
        assertEquals(updatedEconomy.totalBudgetCredits() / 2_000_000,
                updatedEconomy.budgetCreditsPerResident(), 0.000001,
                "The stored reporting rate reflects the calculated requirement");
        assertEquals(0.25, updatedEconomy.taxRate(), 0.001);
        assertEquals(-0.50, updatedEconomy.empireContributionRate(), 0.001);

        assertEquals(0.40, updatedEconomy.educationLevel(), 0.001);
        assertEquals(0.15, updatedEconomy.lawAndOrderLevel(), 0.001);
    }

    @Test
    public void healthAndWelfareAllocationsCanBeSetIndependently() {
        var command = new SetSystemEconomyBudgetCommand(empire.id(), "sol",
                0.4, 0.2, 0.8, 0.3, 0.6, 0.2, 0.2, 0.1, 0.0);

        var updated = command.apply(baseState).systemEconomies().getFirst();

        assertEquals(0.8, updated.healthAndWelfareAllocation(), 1e-9);
        assertEquals(0.3, updated.welfareAllocation(), 1e-9);
        assertEquals(0.6, updated.publicServicesAllocation(), 1e-9);
        assertEquals(PublicSectorBudgetRequirements.forSystem(baseState, "sol", empire.id(), 2_000_000,
                updated.householdServiceRequirementShare()).fundedTotal(updated), updated.totalBudgetCredits(), 1e-6);
    }

    @Test
    public void testCommandPreservesPlanetaryBalanceSheets() {
        PlanetaryBalanceSheet sheet = PlanetaryBalanceSheet.createEmpty("earth", "sol", empire.id());
        GameState stateWithSheets = baseState.withPlanetaryBalanceSheets(List.of(sheet));
        SetSystemEconomyBudgetCommand cmd = new SetSystemEconomyBudgetCommand(
                empire.id(), "sol", 0.20, 0.20, 0.20, 0.20, 0.20, 0.10
        );

        assertEquals(List.of(sheet), cmd.apply(stateWithSheets).planetaryBalanceSheets());
    }

    @Test
    public void serviceFundingSplitIsValidatedAppliedAndPreservedByBudgetChanges() {
        var policy = new SetSystemServiceFundingPolicyCommand(empire.id(), "sol", 0.60);
        assertTrue(policy.validate(baseState));
        assertFalse(new SetSystemServiceFundingPolicyCommand(empire.id(), "sol", 1.01).validate(baseState));
        assertFalse(new SetSystemServiceFundingPolicyCommand("missing", "sol", 0.60).validate(baseState));

        GameState configured = policy.apply(baseState);
        assertEquals(0.60, configured.systemEconomies().getFirst().householdServiceRequirementShare(), 1e-9);

        GameState budgetUpdated = new SetSystemEconomyBudgetCommand(
                empire.id(), "sol", 0.20, 0.20, 0.20, 0.20, 0.20, 0.10
        ).apply(configured);
        assertEquals(0.60, budgetUpdated.systemEconomies().getFirst().householdServiceRequirementShare(), 1e-9);

        GameState missingEconomy = baseState.withSystemEconomies(List.of());
        GameState initialized = policy.apply(missingEconomy);
        assertEquals(PublicSectorBudgetRequirements.forPopulation(2_000_000).total(),
                initialized.systemEconomies().getFirst().totalBudgetCredits(), 1e-6);
    }
}
