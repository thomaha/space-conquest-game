package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.scenario.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IndustryResearchAvailabilityTest {
    @Test void contemporaryOpeningHasBundledApplicationsAndDeclaredMatureGenerations() throws Exception {
        var scenario = GameStartScenario.PRE_SPACE_FLIGHT;
        var state = new GalaxyGenerator().generateGameState(1, scenario);
        var empire = state.empires().getFirst();
        var catalog = DataModelLoader.loadTechnologies();
        for (var bundle : catalog.stream().filter(tech -> !tech.baselineApplications().isEmpty()).toList()) {
            assertTrue(empire.unlockedTechIds().contains(bundle.id()), bundle.id());
            for (String id : bundle.baselineApplications()) {
                assertTrue(ApplicationProduction.isAvailable(empire, id), id);
                var definition = DevelopmentKnowledge.definition(id);
                var baseline = definition == null ? null : definition.generation(1);
                if (baseline != null) assertTrue(DevelopmentResearch.requirementsMet(state, empire.id(), baseline), id);
            }
        }
        for (String id : List.of("electronics", "electronic_computers", "machinery_manufacturing",
                "machine_tool_manufacturing", "combustion_power", "nuclear_power_app"))
            assertEquals(2, state.developmentKnowledge().level(state, empire.id(), id), id);
        for (String id : List.of("methalox_rocket_engines", "hydrolox_rocket_engines")) {
            assertTrue(ApplicationProduction.isAvailable(empire, id), id);
            assertEquals(1, state.developmentKnowledge().level(state, empire.id(), id), id);
        }
        for (String id : List.of("hydropower", "wind_power", "wood_chip_biomass_power",
                "photovoltaic_panel_recycling", "methalox_propellant_tanks", "hydrolox_propellant_tanks",
                "rp1_refining", "oxygen_liquefaction", "ship_structure_forming"))
            assertTrue(ApplicationProduction.isAvailable(empire, id), id);
        assertFalse(empire.unlockedTechIds().contains("nuclear_fusion"));
    }

    @Test void contemporaryUtilitiesAndManufacturingHaveReachableBaselineKnowledge() throws Exception {
        var scenario = GameStartScenario.PRE_SPACE_FLIGHT;
        var empire = owner(scenario.startingTechnologies());
        var state = GameState.builder().empires(List.of(empire)).build();
        for (String id : List.of("industrial_soil_cultivation", "hydroponic_growth_arrays", "food_processing",
                "fine_food_preparation", "exclusive_food_preparation", "surface_water_treatment",
                "industrial_surface_water_treatment", "household_wastewater_treatment", "household_water_polishing",
                "consumer_goods_refurbishment", "luxury_goods_refurbishment", "petrochemical_steam_cracking",
                "polyethylene_polymerization", "polypropylene_recycling", "pig_iron_refining",
                "alloy_steel", "electric_arc_steelmaking", "steel_casting_rolling", "bayer_alumina_refining",
                "aluminum_refining", "copper_flotation", "copper_smelting", "copper_refining", "polysilicon_refining",
                "nickel_refining", "austenitic_stainless_steelmaking", "hot_dip_galvanizing",
                "lead_acid_battery_manufacturing", "secondary_lead_smelting", "tin_copper_solder_manufacturing")) {
            assertTrue(ApplicationProduction.isAvailable(empire, id), id);
            assertEquals(1, state.developmentKnowledge().level(state, empire.id(), id), id);
            assertTrue(DevelopmentResearch.requirementsMet(state, empire.id(),
                    DevelopmentKnowledge.definition(id).generation(1)), id);
        }
        assertFalse(empire.unlockedTechIds().contains("automated_biosphere_macro_farms"));
        assertFalse(empire.unlockedTechIds().contains("orbital_electric_arc_steelmaking"));
    }

    @Test void laterStartsHaveHigherIndustrialAndPropulsionGenerations() throws Exception {
        var generator = new GalaxyGenerator();
        var advanced = generator.generateGameState(1, GameStartScenario.ADVANCED_ROCKETRY);
        var warp = generator.generateGameState(1, GameStartScenario.BASIC_WARP);
        for (String id : List.of("electronics", "electronic_computers", "machine_tool_manufacturing",
                "machinery_manufacturing", "nuclear_power_app", "combustion_power", "solar_power", "solar_panel_manufacturing",
                "rocket_engines", "methalox_rocket_engines", "hydrolox_rocket_engines")) {
            assertEquals(3, advanced.developmentKnowledge().level(advanced, advanced.empires().getFirst().id(), id), id);
            assertEquals(4, warp.developmentKnowledge().level(warp, warp.empires().getFirst().id(), id), id);
        }
        assertEquals(0, advanced.developmentKnowledge().level(advanced, advanced.empires().getFirst().id(), "fusion_power_app"));
        assertEquals(2, warp.developmentKnowledge().level(warp, warp.empires().getFirst().id(), "fusion_power_app"));
        for (var state : List.of(advanced, warp)) {
            var empire = state.empires().getFirst();
            assertTrue(ApplicationProduction.isAvailable(empire, "ship_solar_array_assembly"));
            assertEquals(1, state.developmentKnowledge().level(state, empire.id(), "ship_solar_array_assembly"));
        }
    }

    @Test void machineryMachineToolsElectronicsAndComputersHaveSeparateDiscoveries() throws Exception {
        var catalog = DataModelLoader.loadTechnologies();
        var industry = owner(List.of("industrial_production", "electricity"));
        var computing = owner(List.of("industrial_production", "electricity", "computers", "electronics"));
        for (var id : List.of("machinery_manufacturing", "machine_tool_manufacturing", "electronics", "electronic_computers")) {
            var empire = id.equals("electronic_computers") ? computing : industry;
            var state = GameState.builder().empires(List.of(empire)).build();
            var project = new ResearchProject("discovery", empire.id(), id, true, 0, 500, 1, 1);
            assertTrue(DevelopmentResearch.eligible(state, empire, project, catalog), id);
        }
    }

    @Test void eitherCopperCobaltLeachRouteUnlocksElectrowinningResearch() throws Exception {
        var catalog = DataModelLoader.loadTechnologies();
        for (var prerequisites : List.of(List.of("industrial_production", "electricity"),
                List.of("industrial_production", "electricity", "copper_cobalt_leaching"),
                List.of("industrial_production", "electricity", "copper_cobalt_sulfide_pressure_leaching"))) {
            var empire = owner(prerequisites);
            var state = GameState.builder().empires(List.of(empire)).build();
            var project = new ResearchProject("discovery", empire.id(), "copper_cobalt_electrowinning", true, 0, 500, 1, 1);
            assertEquals(prerequisites.size() == 3, DevelopmentResearch.eligible(state, empire, project, catalog),
                    prerequisites.toString());
        }
    }

    @Test void baselineBundlesUnlockTheirFacilitiesAtGenerationOne() throws Exception {
        var catalog = DataModelLoader.loadTechnologies();
        for (var bundle : catalog.stream().filter(tech -> !tech.baselineApplications().isEmpty()).toList()) {
            var prerequisites = baselinePrerequisiteClosure(bundle, catalog);
            var empire = owner(List.copyOf(prerequisites));
            double cost = ResearchPolicy.current().cost(empire, bundle.id(), false, catalog);
            double memberCosts = bundle.baselineApplications().stream()
                    .mapToDouble(id -> ResearchPolicy.current().cost(empire, id, true, catalog)).sum();
            assertEquals(memberCosts, cost, bundle.id());
            var project = new ResearchProject("bundle", empire.id(), bundle.id(), false, cost, cost, 1, 1);
            var state = GameState.builder().empires(List.of(empire)).researchProjects(List.of(project)).build();
            assertTrue(DevelopmentResearch.eligible(state, empire, project, catalog), bundle.id());
            var unprepared = owner(List.of());
            assertFalse(DevelopmentResearch.eligible(state.withEmpires(List.of(unprepared)), unprepared, project, catalog),
                    bundle.id());
            for (String id : bundle.baselineApplications()) {
                var standalone = new ResearchProject("standalone", empire.id(), id, true, 0, 500, 1, 1);
                assertFalse(DevelopmentResearch.eligible(state, empire, standalone, catalog), id);
            }
            var result = new ResearchTickProcessor().process(state, List.of(), new ResearchProcessor());
            var completed = result.empires().getFirst();
            var finished = state.toBuilder().empires(result.empires()).build();
            assertTrue(completed.unlockedTechIds().contains(bundle.id()));
            for (String id : bundle.baselineApplications()) {
                assertTrue(ApplicationProduction.isAvailable(completed, id), id);
                assertEquals(1, result.knowledge().level(finished, completed.id(), id));
            }
        }
    }

    @Test void everyCatalogApplicationAndEngineeringGenerationHasAReachablePath() throws Exception {
        var catalog = DataModelLoader.loadTechnologies();
        DevelopmentCatalogValidation.validate(catalog, DataModelLoader.loadMaterials());
        var prerequisites = new TreeMap<String, Map<String, Integer>>();
        for (var foundation : catalog) {
            add(prerequisites, foundation.id(), null, foundation.requiredTechnologies(), foundation.development());
            for (var app : foundation.applications()) add(prerequisites, app.id(), foundation.id(), app.requiredTechnologies(), app.development());
        }
        var levels = new TreeMap<String, Integer>();
        GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies().forEach(id -> levels.put(id, 1));
        var pending = new TreeSet<>(prerequisites.keySet());
        pending.removeIf(key -> levels.getOrDefault(id(key), 0) >= level(key));
        while (!pending.isEmpty()) {
            var ready = pending.stream().filter(key -> prerequisites.get(key).entrySet().stream()
                    .allMatch(r -> levels.getOrDefault(r.getKey(), 0) >= r.getValue())).toList();
            assertFalse(ready.isEmpty(), "Unreachable research generations: " + pending);
            ready.forEach(key -> levels.merge(id(key), level(key), Math::max)); pending.removeAll(ready);
        }
        assertEquals(1, levels.get("ship_thorium_fuel_systems"));
        assertTrue(levels.containsKey("rare_earth_refining"));
    }

    @Test void legacyStarterAssetsCannotUnlockMissingResearchAndOwnershipStaysConsistent() throws Exception {
        var systems = DataModelLoader.loadSolarSystems();
        var home = systems.stream().flatMap(s -> s.planets().stream()).filter(p -> p.id().equals("earth")).findFirst().orElseThrow();
        var owner = owner(GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies());
        var assets = new StartingEconomySeeder(DataModelLoader.loadRaces()).createHomeAssets(owner, home, GameStartScenario.PRE_SPACE_FLIGHT);
        assertTrue(assets.facilities().stream().noneMatch(f -> f.applicationId().equals("rare_earth_refining")));
        var learned = StartingApplicationKnowledge.forAssets(owner, assets.facilities(), assets.corporations());
        for (String id : List.of("rare_earth_refining", "thorium_refining", "thorium_fuel_preparation", "thorium_power_app", "ship_thorium_fuel_systems"))
            assertFalse(learned.unlockedTechIds().contains(id), id);
        var facilityIds = assets.facilities().stream().map(f -> f.id()).collect(java.util.stream.Collectors.toSet());
        assets.corporations().forEach(c -> assertTrue(facilityIds.containsAll(c.ownedFacilityIds()), c.id()));
        var catalog = DataModelLoader.loadTechnologies();
        var appIds = catalog.stream().flatMap(t -> t.applications().stream()).map(a -> a.id()).collect(java.util.stream.Collectors.toSet());
        for (var facility : assets.facilities()) if (appIds.contains(facility.applicationId()))
            assertTrue(ApplicationProduction.isAvailable(learned, facility.applicationId()), facility.applicationId());
    }

    @Test void fuelEndowmentsFollowEraKnowledgeWithoutGrantingProductionTechnology() throws Exception {
        var seeder = new StartingEconomySeeder(DataModelLoader.loadRaces());
        var current = seeder.createOpeningHub("hub", "earth", "nitrogen_oxygen", List.of(), 10,
                GameStartScenario.PRE_SPACE_FLIGHT.startingTechnologies());
        for (String id : List.of("deuterium_gas", "fusion_fuel_pellets", "refined_thorium")) assertFalse(current.activeOrders().containsKey(id), id);
        var advanced = seeder.createOpeningHub("hub", "earth", "nitrogen_oxygen", List.of(), 10,
                GameStartScenario.BASIC_WARP.startingTechnologies());
        assertTrue(advanced.activeOrders().get("deuterium_gas").supplyKg() > 0);
        assertTrue(advanced.activeOrders().get("fusion_fuel_pellets").supplyKg() > 0);
        assertFalse(advanced.activeOrders().containsKey("refined_thorium"));
        var materials = DataModelLoader.loadMaterials().stream().map(Material::id).collect(java.util.stream.Collectors.toSet());
        assertTrue(materials.containsAll(StartingMaterialEndowment.available(GameStartScenario.BASIC_WARP.startingTechnologies()).keySet()));
    }

    private LinkedHashSet<String> baselinePrerequisiteClosure(Technology bundle, List<Technology> catalog) {
        var known = new LinkedHashSet<>(bundle.requiredTechnologies());
        boolean changed;
        do {
            int previousSize = known.size();
            for (var technology : catalog) {
                if (known.contains(technology.id())) {
                    known.addAll(technology.requiredTechnologies());
                    known.addAll(technology.baselineApplications());
                }
                if (technology.baselineApplications().stream().anyMatch(known::contains)) {
                    known.add(technology.id());
                    known.addAll(technology.requiredTechnologies());
                }
                for (var application : technology.applications()) if (known.contains(application.id())) {
                    known.add(technology.id());
                    known.addAll(application.requiredTechnologies());
                }
            }
            changed = known.size() != previousSize;
        } while (changed);
        return known;
    }

    private void add(Map<String, Map<String, Integer>> graph, String id, String parent, List<String> required, DevelopmentDefinition definition) {
        var base = new TreeMap<String, Integer>(); required.forEach(r -> base.put(r, 1)); if (parent != null) base.put(parent, 1);
        if (definition == null) graph.put(id + "@1", base);
        else for (var generation : definition.generations()) {
            if (generation.level() < 1) continue;
            var requirements = new TreeMap<>(base);
            generation.researchRequirements().forEach((r, n) -> requirements.merge(r, n, Math::max));
            if (generation.level() > 1) requirements.merge(id, generation.level() - 1, Math::max);
            graph.put(id + "@" + generation.level(), requirements);
        }
    }
    private String id(String key) { return key.substring(0, key.lastIndexOf('@')); }
    private int level(String key) { return Integer.parseInt(key.substring(key.lastIndexOf('@') + 1)); }
    private Empire owner(List<String> known) {
        return new Empire("owner", "Owner", "human", "Individualist", 100000, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
    }
}
