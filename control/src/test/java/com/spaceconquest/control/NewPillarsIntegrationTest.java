package com.spaceconquest.control;

import com.spaceconquest.control.command.CreateCustomEmpireCommand;
import com.spaceconquest.control.command.PlaceFacilityOnTileCommand;
import com.spaceconquest.control.command.TargetSubsystemCommand;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.TacticalCombatProcessor;
import com.spaceconquest.engine.scenario.CustomEmpireProfile;
import com.spaceconquest.engine.scenario.IdeologicalEthics;
import com.spaceconquest.engine.scenario.SpeciesTrait;
import com.spaceconquest.engine.ship.Fleet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class NewPillarsIntegrationTest {

    private GameState initialState;

    @BeforeEach
    void setUp() {
        Empire terran = new Empire(
                "terran_confederation", "Terran Confederation", "human", "Individualist",
                100000.0, 0.12, List.of("sol"), List.of(), java.util.Map.of(), List.of("electricity", "solar_power"), List.of()
        );

        Fleet testFleet = new Fleet(
                "fleet_alpha", "1st Taskforce", "terran_confederation",
                "sol", "", 0, 0, 0, false, "AGGRESSIVE_BRAWL", List.of()
        );

        initialState = GameState.builder()
                .turn(1)
                .status("RUNNING")
                .empires(List.of(terran))
                .fleets(List.of(testFleet))
                .build();
    }

    @Test
    void testPlaceFacilityOnTileCommand() {
        initialState = ResearchTestWorld.staffed(initialState);
        var empire = initialState.empires().getFirst();
        initialState = initialState.withEmpires(List.of(new Empire(empire.id(), empire.name(), empire.raceId(),
                empire.societyStructure(), empire.treasuryCredits(), empire.corporateTaxRate(), empire.controlledSystemIds(),
                empire.ministries(), empire.systemGovernorAssignments(), List.of("electricity", "industrial_production", "solar_power"), List.of())));
        var orders = new java.util.HashMap<String, com.spaceconquest.engine.MarketOrder>();
        com.spaceconquest.engine.technology.DevelopmentKnowledge.definition("solar_power").generation(1).size(1).materialsKg()
                .forEach((id, kg) -> orders.put(id, new com.spaceconquest.engine.MarketOrder(id, kg, 0, 1, 0)));
        orders.put("metalworking_tools_l0", new com.spaceconquest.engine.MarketOrder("metalworking_tools_l0", 1000, 0, 1, 0));
        initialState = initialState.withCommercialHubs(List.of(new com.spaceconquest.engine.CommercialHub("hub", "research-world", 0,
                1e6, 1e5, 10, orders)));
        PlaceFacilityOnTileCommand cmd = new PlaceFacilityOnTileCommand(
                "research-world", 5, "solar_power", "terran_confederation", "PUBLIC_STATE", 50, "technician"
        );

        assertTrue(cmd.validate(initialState));
        GameState nextState = cmd.apply(initialState);

        assertNotNull(nextState);
        assertEquals(1, nextState.industrialFacilities().size());
        assertEquals("research-world", nextState.industrialFacilities().getFirst().planetId());
        assertEquals("solar_power", nextState.industrialFacilities().getFirst().applicationId());
        assertTrue(nextState.industrialFacilities().getFirst().isUndergoingExpansion());
        assertFalse(nextState.expansionProjects().getFirst().requiredMaterialsKg().isEmpty());
    }

    @Test
    void testTargetSubsystemCommand() {
        TargetSubsystemCommand cmd = new TargetSubsystemCommand(
                "fleet_alpha", TacticalCombatProcessor.TARGET_SUBSYSTEM_WARP
        );

        assertTrue(cmd.validate(initialState));
        GameState nextState = cmd.apply(initialState);
        assertNotNull(nextState);
        assertEquals(TacticalCombatProcessor.TARGET_SUBSYSTEM_WARP, nextState.fleets().stream()
                .filter(fleet -> fleet.id().equals("fleet_alpha")).findFirst().orElseThrow().combatTargetSubsystem());
        assertFalse(new TargetSubsystemCommand("fleet_alpha", "UNKNOWN").validate(initialState));
    }

    @Test
    void testCreateCustomEmpireCommand() {
        CustomEmpireProfile profile = new CustomEmpireProfile(
                "aurora_covenant",
                "Aurora Covenant",
                "#2ecc71",
                "INSIGNIA_AURORA",
                CustomEmpireProfile.GOV_DEMOCRACY,
                "species_auroran",
                "Auroran Avian",
                CustomEmpireProfile.BIO_CARBON_AVIAN,
                295.0,
                1.0,
                0.9,
                List.of(SpeciesTrait.TRAIT_ADAPTIVE, SpeciesTrait.TRAIT_INTELLIGENT),
                new IdeologicalEthics(1, 0, 1, 1),
                30000.0
        );

        CreateCustomEmpireCommand cmd = new CreateCustomEmpireCommand(profile);
        assertTrue(cmd.validate(initialState));

        GameState nextState = cmd.apply(initialState);
        assertNotNull(nextState);
        assertEquals(2, nextState.empires().size());
        assertTrue(nextState.empires().stream().anyMatch(e -> e.id().equals("aurora_covenant")));
    }
}
