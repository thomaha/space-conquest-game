package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.scenario.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IndustryResearchAvailabilityTest {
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
