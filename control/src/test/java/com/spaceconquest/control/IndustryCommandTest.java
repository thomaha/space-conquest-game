package com.spaceconquest.control;

import com.spaceconquest.control.command.BuildFacilityCommand;
import com.spaceconquest.control.command.CommandQueue;
import com.spaceconquest.control.command.ExpandFacilityCommand;
import com.spaceconquest.control.command.StartProspectingMissionCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.GeologicalDeposit;
import com.spaceconquest.engine.industry.IndustrialFacility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class IndustryCommandTest {

    private CommandQueue commandQueue;
    private GameState initialState;

    @BeforeEach
    public void setUp() throws Exception {
        commandQueue = new CommandQueue();
        GeologicalDeposit hiddenVein = new GeologicalDeposit(
                "dep_hidden_1", "earth", "titanium_ore", 200_000.0, 200_000.0, 1.2, false, ""
        );

        initialState = GameState.builder()
                .turn(1)
                .status("RUNNING")
                .geologicalDeposits(List.of(hiddenVein))
                .solarSystems(com.spaceconquest.engine.DataModelLoader.loadSolarSystems())
                .commercialHubs(List.of(new com.spaceconquest.engine.CommercialHub("hub", "earth", 0, 1e6, 1000, 10,
                        java.util.Map.of("metalworking_tools_l0", new com.spaceconquest.engine.MarketOrder("metalworking_tools_l0", 1000, 0, 1, 0)))))
                .empires(List.of(new com.spaceconquest.engine.Empire("emp_terran", "Terran", "human", "Individualist", 100000, 0,
                        List.of("sol"), List.of(), java.util.Map.of(), List.of("industrial_production", "pyro_iron_smelting"), List.of())))
                .build();
    }

    @Test
    public void testBuildFacilityCommand() {
        BuildFacilityCommand cmd = new BuildFacilityCommand(
                "earth", "pyro_iron_smelting", "emp_terran",
                IndustrialFacility.PUBLIC_STATE, 25, "industrial_worker"
        );
        assertTrue(cmd.validate(initialState));

        GameState stateWithFacility = cmd.apply(initialState);
        assertEquals(1, stateWithFacility.industrialFacilities().size());
        IndustrialFacility fac = stateWithFacility.industrialFacilities().getFirst();
        assertEquals("earth", fac.planetId());
        assertEquals("pyro_iron_smelting", fac.applicationId());
        assertEquals(0, fac.tier());
        assertEquals(100, fac.allocatedWorkers());
        assertTrue(fac.isUndergoingExpansion());
        assertEquals(1, stateWithFacility.expansionProjects().size());
    }

    @Test
    public void testExpandFacilityCommand() {
        BuildFacilityCommand buildCmd = new BuildFacilityCommand(
                "earth", "pyro_iron_smelting", "emp_terran",
                IndustrialFacility.PUBLIC_STATE, 25, "industrial_worker"
        );
        GameState site = buildCmd.apply(initialState);
        IndustrialFacility unfinished = site.industrialFacilities().getFirst();
        IndustrialFacility operational = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(unfinished.id(), unfinished.planetId(),
                unfinished.applicationId(), unfinished.ownerEntityId(), unfinished.ownershipType(),
                1, unfinished.allocatedWorkers(), unfinished.workerProfessionId(), false, 0.0));
        GameState stateWithFacility = site.toBuilder().industrialFacilities(List.of(operational))
                .expansionProjects(List.of()).build();
        String facId = stateWithFacility.industrialFacilities().getFirst().id();

        ExpandFacilityCommand expandCmd = new ExpandFacilityCommand(facId, 2, 200.0, 4000.0);
        assertTrue(expandCmd.validate(stateWithFacility));

        GameState expandingState = expandCmd.apply(stateWithFacility);
        IndustrialFacility fac = expandingState.industrialFacilities().getFirst();
        assertTrue(fac.isUndergoingExpansion(), "Facility must be flagged as undergoing expansion");
        assertEquals(0.50, fac.getEffectiveThroughputMultiplier(), 0.001);
        assertEquals(1, expandingState.expansionProjects().size());
    }

    @Test
    public void testStartProspectingMissionCommand() {
        StartProspectingMissionCommand cmd = new StartProspectingMissionCommand("earth", "emp_terran");
        assertFalse(cmd.validate(initialState), "An unresearched and unequipped survey cannot discover free ore");
        assertSame(initialState, cmd.apply(initialState));
    }
}
