package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FerriteMagnetProductionTest {
    private static final String[] ROUTE = {
            "barite_ore_extraction", "barite_beneficiation", "barite_reduction",
            "barium_carbonate_conversion", "ferrite_magnet_manufacturing",
            "celestite_ore_extraction", "celestite_beneficiation",
            "celestite_soda_ash_conversion", "strontium_ferrite_magnet_manufacturing"
    };

    @Test void contemporaryFerriteRouteIsResearchableAndUsesConservedMaterialFlows() throws Exception {
        var materials = DataModelLoader.loadMaterials().stream()
                .collect(Collectors.toMap(material -> material.id(), material -> material));
        var catalog = DataModelLoader.loadTechnologies();
        var group = catalog.stream().filter(technology -> technology.id().equals("ferrite_magnet_production"))
                .findFirst().orElseThrow();
        assertEquals(java.util.List.of(ROUTE), group.baselineApplications());

        for (String id : ROUTE) {
            var recipe = IndustryRecipeCatalog.find(id);
            assertNotNull(recipe, id);
            assertEquals(id, recipe.applicationId());
            assertTrue(recipe.work().energyKwhPerBatch() > 0, id);
            assertConserved(recipe, materials);
        }

        var reduction = IndustryRecipeCatalog.find("barite_reduction");
        assertEquals(72049.12, reduction.inputsKg().get("metallurgical_coke"), 1e-6);
        assertTrue(reduction.outputsKg().containsKey("barium_sulfide"));
        var carbonate = IndustryRecipeCatalog.find("barium_carbonate_conversion");
        assertTrue(carbonate.outputsKg().containsKey("sodium_sulfide"));
        var magnets = IndustryRecipeCatalog.find("ferrite_magnet_manufacturing");
        assertEquals(100000.0, magnets.outputsKg().get("ferrite_magnets"), 1e-6);
        assertTrue(magnets.inputSources().stream().anyMatch(input ->
                input.source() == ProcessInput.Source.AMBIENT_ATMOSPHERE && input.materialId().equals("oxygen_gas")));

        var celestite = IndustryRecipeCatalog.find("celestite_soda_ash_conversion");
        assertEquals(281263.4744524556, celestite.outputsKg().get("strontium_carbonate"), 1e-3);
        assertTrue(celestite.outputsKg().containsKey("sodium_sulfate"));
        var strontiumMagnets = IndustryRecipeCatalog.find("strontium_ferrite_magnet_manufacturing");
        assertEquals(100000.0, strontiumMagnets.outputsKg().get("strontium_ferrite_magnets"), 1e-6);
    }

    private static void assertConserved(IndustryRecipeCatalog.Recipe recipe,
                                       Map<String, com.spaceconquest.engine.Material> materials) {
        double batchMassKg = recipe.inputSources().stream().mapToDouble(ProcessInput::kgPerBatch).sum();
        double toleranceKg = Math.max(10.0, batchMassKg * 2e-4);
        var elementIds = new TreeSet<String>();
        recipe.inputSources().forEach(input -> {
            assertNotNull(materials.get(input.materialId()), recipe.applicationId() + ": " + input.materialId());
            elementIds.addAll(materials.get(input.materialId()).composition().keySet());
        });
        recipe.outputsKg().keySet().forEach(id -> elementIds.addAll(materials.get(id).composition().keySet()));

        for (String element : elementIds) {
            double inputKg = recipe.inputSources().stream().mapToDouble(input -> input.kgPerBatch()
                    * materials.get(input.materialId()).composition().getOrDefault(element, 0.0) / 100.0).sum();
            double outputKg = recipe.outputsKg().entrySet().stream().mapToDouble(output -> output.getValue()
                    * materials.get(output.getKey()).composition().getOrDefault(element, 0.0) / 100.0).sum();
            assertEquals(inputKg, outputKg, toleranceKg, recipe.applicationId() + " element " + element);
        }
    }
}
