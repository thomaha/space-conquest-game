package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ControlledCultivationTest {
    @Test void forestryUsesLocalEnvironmentAndOnlyHasAvailableLandInCompatibleConditions() throws Exception {
        var recipe = IndustryRecipeCatalog.find("managed_forestry");
        var site = recipe.farming();
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build();

        assertTrue(recipe.inputsKg().isEmpty());
        assertTrue(ProcessInput.purchased(recipe.inputSources()).isEmpty());
        assertTrue(recipe.inputSources().stream().anyMatch(input -> input.source() == ProcessInput.Source.SURFACE_LIQUID_WATER));
        assertTrue(recipe.inputSources().stream().anyMatch(input -> input.source() == ProcessInput.Source.AMBIENT_ATMOSPHERE));
        assertTrue(site.requiresLiquidWater());
        assertEquals(List.of("nitrogen_oxygen"), site.allowedAtmospheres());
        assertEquals(List.of("terrestrial", "dwarf_planet", "moon"), site.allowedBodyTypes());
        assertEquals(List.of("TEMPERATE_PLAINS"), site.allowedSurfaceBiomes());
        assertTrue(site.availableHectares(state, "earth") > 0);
        assertEquals(0, site.availableHectares(state, "mars"));
        assertEquals(0, site.availableHectares(state, "moon"));
        assertEquals(0, site.availableHectares(state, "jupiter"));
        assertFalse(FarmingDefinition.canInstall(state, "managed_forestry", "jupiter", "forest", 1, null));
        var incompatibleFacility = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                new IndustrialFacility("forest", "mars", "managed_forestry", "", "PUBLIC_STATE",
                        1, 10, "farmer", false, 0));
        var quote = ProductionWork.quote(state, incompatibleFacility, 10);
        assertEquals(0, quote.batchesPerDay());
        assertEquals("Cultivation site or land unavailable", quote.blocker());
    }

    @Test void terrainCompatibilityCountsOnlyExposedUnlockedBiomeArea() {
        var grid = new com.spaceconquest.engine.biome.PlanetBiomeGrid("body", 2, 2, List.of(
                new com.spaceconquest.engine.biome.SurfaceTile(0, 0, 0, "TEMPERATE_PLAINS", null, null, false, false),
                new com.spaceconquest.engine.biome.SurfaceTile(1, 0, 1, "OCEANIC_SHELF", null, null, true, false),
                new com.spaceconquest.engine.biome.SurfaceTile(2, 1, 0, "MOUNTAIN_RANGE", null, null, false, false),
                new com.spaceconquest.engine.biome.SurfaceTile(3, 1, 1, "TEMPERATE_PLAINS", null, null, false, true)));
        var biomes = new com.spaceconquest.engine.biome.BiomeAdjacencyProcessor();

        assertEquals(0.5, biomes.compatibleLandFraction(grid, List.of("TEMPERATE_PLAINS")), 1e-12);
        assertEquals(0, biomes.compatibleLandFraction(grid, List.of("OCEANIC_SHELF")), 1e-12);
    }

    @Test void fullHydroponicAutomationIsAResearchGatedApplication() throws Exception {
        var technologies = DataModelLoader.loadTechnologies();
        var automation = technologies.stream().filter(t -> t.id().equals("supply_chain_automation")).findFirst().orElseThrow();
        var automated = automation.applications().stream()
                .filter(a -> a.id().equals("fully_automated_hydroponic_growth_arrays")).findFirst().orElseThrow();
        var baseline = IndustryRecipeCatalog.find("hydroponic_growth_arrays");
        var advanced = IndustryRecipeCatalog.find(automated.id());

        assertTrue(automated.requiredTechnologies().contains("hydroponic_growth_arrays"));
        assertTrue(automated.requiredTechnologies().contains("supply_chain_automation"));
        assertEquals(0.25, baseline.work().equipment().autonomousFraction());
        assertEquals(1, advanced.work().equipment().autonomousFraction());
        assertEquals(baseline.inputsKg(), advanced.inputsKg());
        assertEquals(baseline.outputsKg(), advanced.outputsKg());
        assertEquals(baseline.farming().controlled(), advanced.farming().controlled());
        assertTrue(automation.requiredTechnologies().containsAll(List.of("robotics", "electricity")));
    }

    @Test void purchasedUtilitiesHarvestsAndDeclaredLossesConserveAllCatalogElements() throws Exception {
        var materials = new HashMap<String, Material>(); DataModelLoader.loadMaterials().forEach(m -> materials.put(m.id(), m));
        for (String id : List.of("hydroponic_growth_arrays", "automated_biosphere_macro_farms")) {
            var recipe = IndustryRecipeCatalog.find(id); var controlled = recipe.farming().controlled();
            assertNull(recipe.factory()); controlled.validateRecipe(recipe);
            assertTrue(materials.keySet().containsAll(recipe.infrastructure().constructionMaterialsKg().keySet()));
            var balance = new TreeMap<String, Double>();
            recipe.inputsKg().forEach((m, kg) -> materials.get(m).composition().forEach((e, pct) -> balance.merge(e, kg * pct / 100, Double::sum)));
            var outputs = new HashMap<>(recipe.outputsKg()); controlled.environmentalLossesKg().forEach((m, kg) -> outputs.merge(m, kg, Double::sum));
            outputs.forEach((m, kg) -> materials.get(m).composition().forEach((e, pct) -> balance.merge(e, -kg * pct / 100, Double::sum)));
            balance.forEach((element, kg) -> assertEquals(0, kg, 1e-7, id + ": " + element));
            assertEquals(controlled.makeupWaterKgPerBatch(), recipe.inputsKg().get(controlled.waterMaterialId()), 1e-7);
        }
        var hydro = IndustryRecipeCatalog.find("hydroponic_growth_arrays").farming().controlled();
        var advanced = IndustryRecipeCatalog.find("automated_biosphere_macro_farms").farming().controlled();
        assertEquals(2000, hydro.makeupWaterKgPerBatch(), 1e-7);
        assertEquals(1500, advanced.makeupWaterKgPerBatch() / 4, 1e-7);
    }

    @Test void hydroponicsRequiresDeliveredWorkingWaterAndRecurringMakeupWater() {
        var recipe = IndustryRecipeCatalog.find("hydroponic_growth_arrays");
        var water = recipe.farming().controlled();
        assertEquals(2_000, water.workingWaterKgPerLine(), 1e-9);
        assertEquals(100_000, water.circulatedWaterKgPerBatch(), 1e-9);
        assertEquals(0.98, water.waterRecoveryFraction(), 1e-9);
        assertEquals(2_000, recipe.infrastructure().constructionMaterialsKg().get(water.waterMaterialId()), 1e-9);
        assertEquals(2_000, recipe.inputsKg().get(water.waterMaterialId()), 1e-9);
        assertEquals(6_000, 3 * water.workingWaterKgPerLine(), 1e-9);
        assertEquals(6_000, 3 * water.makeupWaterKgPerBatch(), 1e-9);
    }

    @Test void sealedCultivationUsesSolidGroundWithoutOutdoorClimateAndRejectsUnknownSites() throws Exception {
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build();
        assertFalse(FarmingDefinition.canInstall(state, "industrial_soil_cultivation", "moon", "farm", 1, null));
        for (String id : List.of("hydroponic_growth_arrays", "automated_biosphere_macro_farms")) {
            assertTrue(FarmingDefinition.canInstall(state, id, "moon", "farm", 1, null));
            assertFalse(FarmingDefinition.canInstall(state, id, "unknown", "farm", 1, null));
            assertFalse(FarmingDefinition.canInstall(state, id, "jupiter", "farm", 1, null));
        }
    }

    @Test void orbitalSpaceIsFiniteAcrossPooledLinesTiersAndPendingFarms() {
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner", "PUBLIC_STATE", 8,
                List.of(), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 1, true);
        var state = GameState.builder().orbitalStations(List.of(station)).build();
        assertTrue(FarmingDefinition.canInstall(state, "hydroponic_growth_arrays", "station", "a", 1, null));
        assertFalse(FarmingDefinition.canInstall(state, "automated_biosphere_macro_farms", "station", "a", 1, null));
        var first = new IndustrialFacility("a", "station", "hydroponic_growth_arrays", "owner", "PUBLIC_STATE", 0, 4, "farmer", true, 0);
        state = state.toBuilder().industrialFacilities(List.of(first)).build();
        assertTrue(FarmingDefinition.canInstall(state, first.applicationId(), "station", "b", 1, null));
        var e = first.productionEquipment();
        assertTrue(FarmingDefinition.canInstall(state, first.applicationId(), "station", "a", 1,
                e.withInstallation(new FactoryInstallation(1, 2, List.of(), List.of()))));
        assertFalse(FarmingDefinition.canInstall(state, first.applicationId(), "station", "a", 1,
                e.withInstallation(new FactoryInstallation(1, 3, List.of(), List.of()))));
        var twoLines = new ProductionEquipment(e.id(), e.processType(), e.workUnitsPerDay(), e.referenceOperators(), e.operatorProfession(), e.autonomousFraction(), 1, 2);
        assertTrue(FarmingDefinition.canInstall(state, first.applicationId(), "station", "a", 1, twoLines));
    }

    @Test void orbitalFoodModuleHousesCultivationFacilitiesInsideItsAllocatedSlots() {
        var habitation = new com.spaceconquest.engine.macrostructure.StationModule("hab", "Habitation",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_HABITATION,
                6, 15_000, 0, 0, Map.of(), "technician", 0, true);
        var food = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleTemplate("orbital_food_production").module();
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner", "PUBLIC_STATE", 18,
                List.of(habitation, food), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 1, true);
        var farm = new IndustrialFacility("farm", "station", "hydroponic_growth_arrays", "owner",
                "PUBLIC_STATE", 1, 4, "farmer", false, 0);
        var state = GameState.builder().orbitalStations(List.of(station)).industrialFacilities(List.of(farm)).build();

        assertEquals(0, CultivationSpace.farmSlots(state, "station", ""));
        assertTrue(FarmingDefinition.canInstall(state, farm.applicationId(), "station", "second-farm", 1, null));
    }
    @Test void declaredAutomationRunsOnlyItsShareOfAStillTimedAndPoweredGrowingCycle() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e8, 0, List.of(), List.of(), Map.of(),
                List.of("industrial_production", "electricity", "computers", "robotics", "hydroponic_growth_arrays",
                        "automated_biosphere_macro_farms", "supply_chain_automation", "fully_automated_hydroponic_growth_arrays"), List.of());
        var state = GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems()).build();
        for (String id : List.of("hydroponic_growth_arrays", "automated_biosphere_macro_farms", "fully_automated_hydroponic_growth_arrays")) {
            var recipe = IndustryRecipeCatalog.find(id);
            var farm = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("farm", "moon", id, "owner", "PUBLIC_STATE", 1, 4, "farmer", false, 0));
            var automatic = ProductionWork.quote(state, farm, 0); var staffed = ProductionWork.quote(state, farm, 4);
            assertEquals(recipe.work().equipment().autonomousFraction() / recipe.farming().growingDays(), automatic.batchesPerDay(), 1e-12);
            assertEquals(1.0 / recipe.farming().growingDays(), staffed.batchesPerDay(), 1e-12);
            assertEquals(automatic.batchesPerDay() * recipe.work().energyKwhPerBatch(), automatic.energyKwh(), 1e-8);
        }
    }

    @Test void legacyStationModuleCannotCreateFoodWithoutPaidCultivation() {
        var control = new com.spaceconquest.engine.macrostructure.StationModule("control", "Control", com.spaceconquest.engine.macrostructure.StationModule.TYPE_CONTROL,
                1, 1, 0, 0, Map.of(), "bureaucrat", 0, true);
        var ring = new com.spaceconquest.engine.macrostructure.StationModule("ring", "Old ring",
                com.spaceconquest.engine.macrostructure.StationModule.TYPE_HYDROPONIC_FOOD,
                4, 1, 0, 0, Map.of(), "farmer", 0, true);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner", "PUBLIC_STATE", 6,
                List.of(control, ring), Map.of(), 0, 0, 0, 0, 100, 100, "steel", 1, true);
        var result = new com.spaceconquest.engine.macrostructure.MacroStructureProcessor().processOrbitalStation(station, 0);
        assertTrue(result.updatedStation().isOperational());
        assertTrue(result.producedMaterialsKg().isEmpty());
    }
}

