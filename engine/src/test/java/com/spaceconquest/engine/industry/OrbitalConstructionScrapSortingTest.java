package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalConstructionScrapSortingTest {
    private static final String APPLICATION = "orbital_construction_scrap_sorting";

    @Test
    void sortingRecipePreservesTheConsumedYardPackageAssay() throws Exception {
        var materials = DataModelLoader.loadMaterials();
        var technologies = DataModelLoader.loadTechnologies();
        DevelopmentCatalogValidation.validate(technologies, materials);

        var recipe = IndustryRecipeCatalog.find(APPLICATION);
        assertNotNull(recipe);
        assertEquals(Map.of("orbital_construction_scrap", 1000.0), recipe.inputsKg());
        assertEquals(1000.0, recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);

        var inputElements = OreAssay.standard("orbital_construction_scrap").elementsKg(1000);
        var outputElements = new HashMap<String, Double>();
        recipe.outputsKg().forEach((materialId, amountKg) ->
                OreAssay.standard(materialId).elementsKg(amountKg)
                        .forEach((element, kg) -> outputElements.merge(element, kg, Double::sum)));
        var elements = new HashSet<>(inputElements.keySet());
        elements.addAll(outputElements.keySet());
        elements.forEach(element -> assertEquals(inputElements.getOrDefault(element, 0.0),
                outputElements.getOrDefault(element, 0.0), 1e-7, element));

        var downstreamRoutes = Map.of(
                "aluminum_scrap", "aluminum_scrap_refining",
                "copper_scrap", "copper_scrap_refining",
                "steel_scrap", "electric_arc_steelmaking",
                "metallurgical_silicon", "polysilicon_refining",
                "titanium_scrap", "titanium_scrap_preparation",
                "zirconium_scrap", "zirconium_scrap_remelting");
        for (var route : downstreamRoutes.entrySet()) {
            var recyclingRecipe = IndustryRecipeCatalog.find(route.getValue());
            assertTrue(recyclingRecipe.inputsKg().containsKey(route.getKey()), route.getValue());
        }
        assertFalse(IndustryRecipeCatalog.allDefinedRecipes().stream()
                .anyMatch(candidate -> candidate.inputsKg().containsKey("orbital_construction_trace_residue")));

        var application = technologies.stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> candidate.id().equals(APPLICATION)).findFirst().orElseThrow();
        assertTrue(application.requiredTechnologies().contains("orbital_station_assembly"));
        assertEquals("MICROGRAVITY_NATIVE", application.productionRecipe().factory().environment());
        assertEquals("ORBITAL_FACTORY", application.productionRecipe().factory().orbitalModuleType());
        assertEquals(1, application.development().generation(1).researchRequirements()
                .get("orbital_station_assembly"));
        var orbitalDesign = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(APPLICATION);
        assertNotNull(orbitalDesign);
        assertEquals(APPLICATION, orbitalDesign.applicationId());

        var generation = application.development().generation(1);
        assertEquals(generation.size(1).materialsKg().get("steel") * FactorySizing.multiplier(10),
                generation.size(10).materialsKg().get("steel"), 1e-6);
    }
}
