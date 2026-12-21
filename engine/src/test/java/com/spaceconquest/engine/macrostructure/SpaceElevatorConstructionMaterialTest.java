package com.spaceconquest.engine.macrostructure;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SaveGame;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.industry.ConstructionMaterialMaintenance;
import com.spaceconquest.engine.industry.IndustrialFacility;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SpaceElevatorConstructionMaterialTest {
    @Test
    void builtElevatorRetainsActualMaterialGradesForUpkeepAndSaveLoad() throws Exception {
        var required = Map.of("steel", 10_000.0, "refined_copper", 2_000.0);
        var actualSources = Map.of("manganese_alloy_steel", 10_000.0, "refined_copper_l2", 2_000.0);
        var project = new ConstructionDeploymentProject("elevator-build", "", "sol", "earth",
                ConstructionDeploymentProject.TYPE_SPACE_ELEVATOR, 0, 1, "owner", required, required,
                "Space elevator", IndustrialFacility.PUBLIC_STATE, null, null, 0, "steel", 0,
                25_000, false, null, null, actualSources);
        var earth = new Planet("earth", "Earth", "", 5.97e24, 9.81, 149_600_000, 0,
                12_742, "terrestrial", "nitrogen_oxygen", true, 0.71, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.99e30, 1.39e6,
                "yellow", List.of(earth), List.of());
        var state = GameState.builder().solarSystems(List.of(system)).constructionProjects(List.of(project)).build();

        var built = new MacroStructureProcessor().advanceConstructionProjects(state);
        var elevator = built.spaceElevators().getFirst();
        var upkeep = com.spaceconquest.engine.industry.FacilityMaintenancePolicy.dailyMaterialRequirements(
                built, built.industrialFacilities().getFirst());
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var saved = SaveGame.fromGameState(built, "test", 1, "test");
        var restored = mapper.readValue(mapper.writeValueAsString(saved), SaveGame.class)
                .toGameState(built.turn(), built.status()).spaceElevators().getFirst();

        assertEquals(actualSources, elevator.constructionMaterialSourcesKg());
        assertEquals(actualSources.keySet(), upkeep.keySet());
        actualSources.forEach((material, massKg) -> assertEquals(massKg * ConstructionMaterialMaintenance.structuralAnnualReplacementFraction() / ConstructionMaterialMaintenance.daysPerYear(),
                upkeep.get(material), 1e-9));
        assertEquals(actualSources, restored.constructionMaterialSourcesKg());
    }
}
