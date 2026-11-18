package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class StartingEconomySetupTest {
    @Test void facilitiesWithUnavailableLocalProcessInputsAreNotSeeded() throws Exception {
        var earth = DataModelLoader.loadSolarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals("earth")).findFirst().orElseThrow();
        var dryHome = new Planet(earth.id(), earth.name(), earth.description(), earth.mass(), earth.gravity(),
                earth.distance(), earth.inclination(), earth.diameter(), earth.type(), earth.atmosphere(), false, 0,
                earth.resources().stream().filter(resource -> !resource.equals("water_ice")).toList(),
                earth.moons(), earth.populations());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 100_000, 0,
                java.util.List.of("sol"), java.util.List.of(), java.util.Map.of(),
                GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies(), java.util.List.of());

        var assets = new StartingEconomySeeder(DataModelLoader.loadRaces()).createHomeAssets(
                owner, dryHome, GameStartScenario.PRE_SPACE_FLIGHT);

        assertTrue(assets.facilities().stream().noneMatch(f -> f.applicationId().equals("surface_water_treatment")));
        assertTrue(assets.facilities().stream().anyMatch(f -> f.applicationId().equals("ice_water_treatment")));
        assertTrue(assets.facilities().stream().noneMatch(f -> f.applicationId().equals("water_ice_mining")));
    }

    @Test void localIceEnablesTheConfiguredWaterSupplierFallback() throws Exception {
        var earth = DataModelLoader.loadSolarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals("earth")).findFirst().orElseThrow();
        var dryIceHome = new Planet(earth.id(), earth.name(), earth.description(), earth.mass(), earth.gravity(),
                earth.distance(), earth.inclination(), earth.diameter(), earth.type(), earth.atmosphere(), false, 0,
                java.util.stream.Stream.concat(earth.resources().stream(), java.util.stream.Stream.of("water_ice")).distinct().toList(),
                earth.moons(), earth.populations());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 100_000, 0,
                java.util.List.of("sol"), java.util.List.of(), java.util.Map.of(),
                GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies(), java.util.List.of());

        var assets = new StartingEconomySeeder(DataModelLoader.loadRaces()).createHomeAssets(
                owner, dryIceHome, GameStartScenario.PRE_SPACE_FLIGHT);

        assertTrue(assets.facilities().stream().anyMatch(f -> f.applicationId().equals("water_ice_mining")));
        assertTrue(assets.facilities().stream().anyMatch(f -> f.applicationId().equals("ice_water_treatment")));
        assertTrue(assets.facilities().stream().noneMatch(f -> f.applicationId().equals("surface_water_treatment")));
    }

    @Test void configuredSupplierPriorityPrefersSurfaceWaterWhenBothSourcesAreAvailable() throws Exception {
        var earth = DataModelLoader.loadSolarSystems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.id().equals("earth")).findFirst().orElseThrow();
        var owner = new Empire("owner", "Owner", "human", "Individualist", 100_000, 0,
                java.util.List.of("sol"), java.util.List.of(), java.util.Map.of(),
                GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies(), java.util.List.of());

        var assets = new StartingEconomySeeder(DataModelLoader.loadRaces()).createHomeAssets(
                owner, earth, GameStartScenario.PRE_SPACE_FLIGHT);

        assertTrue(assets.facilities().stream().anyMatch(f -> f.applicationId().equals("surface_water_treatment")));
        assertTrue(assets.facilities().stream().noneMatch(f -> f.applicationId().equals("ice_water_treatment")));
    }

    @Test void everyStartingEraHasAUniqueConfiguredLineupAndCorporateOwners() {
        var setup = StartingEconomySetup.load();
        assertEquals(1, setup.materialReserveDays().get("purified_water"));
        for (var scenario : GameStartScenario.values()) assertFalse(setup.startingTechnologies(scenario).isEmpty(), scenario.toString());
        assertTrue(setup.startingTechnologies(GameStartScenario.PRE_SPACE_FLIGHT)
                .containsAll(Set.of("computers", "electronics", "machinery_manufacturing",
                        "machine_tool_manufacturing", "electronic_computers")));
        var groups = setup.corporationGroups().stream().map(StartingEconomySetup.CorporationGroup::role)
                .collect(Collectors.toSet());
        assertEquals(Set.of("transport", "extraction", "agriculture", "manufacturing"), groups);
        for (var scenario : GameStartScenario.values()) {
            var facilities = setup.facilitiesFor(scenario);
            var ids = facilities.stream().map(StartingEconomySetup.Facility::id).toList();
            assertEquals(ids.size(), Set.copyOf(ids).size(), scenario + " has duplicate facility identifiers");
            assertTrue(facilities.stream().allMatch(f -> f.ownerRole().equals("public") || groups.contains(f.ownerRole())),
                    scenario + " has a facility without a configured owner");
            assertTrue(facilities.stream().anyMatch(f -> f.id().equals("methalox"))
                    == (scenario != GameStartScenario.PRE_SPACE_FLIGHT));
            assertTrue(facilities.stream().anyMatch(f -> f.id().equals("hydrolox"))
                    == (scenario == GameStartScenario.BASIC_WARP));
            assertTrue(facilities.stream().anyMatch(f -> f.application().equals("consumer_goods_mfg"))
                    == (scenario != GameStartScenario.ADVANCED_ROCKETRY),
                    scenario + " has an unexpected opening consumer-goods factory");
        }
    }

    @Test void configuredWorkforceSuppliersProduceTheirDeclaredMaterials() {
        var setup = StartingEconomySetup.load();
        for (var scenario : GameStartScenario.values()) for (var facility : setup.facilitiesFor(scenario)) {
            if (facility.job() == null) continue;
            var output = setup.workforceOutputMaterials().get(facility.job());
            assertNotNull(output, facility.job());
            var recipe = DevelopmentKnowledge.definition(facility.application()).generation(1).recipe();
            assertNotNull(recipe, facility.application());
            assertTrue(recipe.outputsKg().containsKey(output), facility.application() + " must produce " + output);
        }
        setup.workforceSupplierPriority().forEach((material, jobs) -> jobs.forEach(job ->
                assertEquals(material, setup.workforceOutputMaterials().get(job), job + " supplier priority output")));
        for (var scenario : GameStartScenario.values())
            assertEquals(java.util.List.of("water", "ice_water"), setup.supplierPriority(scenario, "purified_water"));
    }
}
