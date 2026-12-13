package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.PowerGenerationProcessor;
import com.spaceconquest.engine.industry.PowerPlantCatalog;
import com.spaceconquest.engine.industry.ElectricityDemandReference;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpeningPowerSourcePolicyTest {
    @Test
    void contemporaryOpeningGenerationSourcesHaveTheirRequiredApplicationsAvailable() throws Exception {
        var state = new GalaxyGenerator(42).generateGameState(2, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        var generators = state.industrialFacilities().stream()
                .filter(facility -> PowerPlantCatalog.forFacility(facility) != null)
                .filter(facility -> facility.ownerEntityId().equals(state.empires().getFirst().id()))
                .filter(facility -> facility.planetId().equals(state.solarSystems().getFirst().planets().stream()
                        .filter(planet -> !planet.populations().isEmpty()).findFirst().orElseThrow().id()))
                .toList();
        var unavailable = generators.stream().filter(facility -> !PowerGenerationProcessor.researchAllows(
                state, facility, PowerPlantCatalog.forFacility(facility)))
                .map(facility -> facility.applicationId() + " ("
                        + PowerPlantCatalog.forFacility(facility).requiredTechnology() + ")").toList();

        assertTrue(!generators.isEmpty(), "the contemporary homeworld should have opening generation plants");
        assertTrue(unavailable.isEmpty(), "opening plants must have researched and available applications: " + unavailable);
        var openingSources = ElectricityDemandReference.load().generationShares().keySet();
        var retainedLegacyGenerators = generators.stream().filter(facility -> openingSources.contains(facility.applicationId()))
                .filter(facility -> !facility.id().startsWith("opening:"))
                .map(IndustrialFacility::id).toList();
        assertTrue(retainedLegacyGenerators.isEmpty(), "data-driven opening capacity must replace legacy generators: "
                + retainedLegacyGenerators);
    }

    @Test
    void volcanicallyActivePlanetRetainsItsGeothermalShareWhenFilteringLocalSources() {
        var activeWorld = new Planet("world", "Active world", "", 1, 1, 149_600_000, 0, 12_742,
                "terrestrial", "nitrogen_oxygen", false, 0.0, List.of(), List.of(), List.of(), 5.0);
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30, 1.0,
                "Yellow", List.of(activeWorld), List.of());
        var owner = new Empire("empire", "Empire", "human", "Individualist", 0,
                0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var state = GameState.builder().solarSystems(List.of(system)).build();

        var available = OpeningIndustryPlan.locallyAvailablePowerShares(
                Map.of("geothermal_power", 0.003, "hydropower", 0.14), state, owner, activeWorld);

        assertEquals(Map.of("geothermal_power", 0.003), available);
    }
}
