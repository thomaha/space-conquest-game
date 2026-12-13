package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.TechnicalApplication;
import com.spaceconquest.engine.Technology;
import com.spaceconquest.engine.ship.HullTechnology;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AluminumLithiumStructureRouteDataTest {
    private static final double TOLERANCE_KG = 0.01;
    private static final String[] APPLICATION_IDS = {
            "aluminum_lithium_2195_alloying",
            "aluminum_lithium_2195_machining",
            "aluminum_lithium_2195_near_net_forming",
            "aluminum_lithium_2195_scrap_remelting"
    };

    @Test
    void routeRecipesBalanceAndProvideAlternativeHullStock() throws IOException {
        var technologies = DataModelLoader.loadTechnologies();
        var materials = DataModelLoader.loadMaterials();
        DevelopmentCatalogValidation.validate(technologies, materials);
        var materialById = materials.stream().collect(java.util.stream.Collectors.toMap(Material::id, item -> item));
        for (String applicationId : APPLICATION_IDS) {
            var application = findApplication(technologies, applicationId);
            var recipe = application.productionRecipe();
            assertEquals(recipe, application.development().generation(1).recipe());
            assertBalanced(recipe.inputsKg(), recipe.outputsKg(), materialById, applicationId);
        }

        var alloying = findApplication(technologies, "aluminum_lithium_2195_alloying").productionRecipe();
        var machining = findApplication(technologies, "aluminum_lithium_2195_machining").productionRecipe();
        var forming = findApplication(technologies, "aluminum_lithium_2195_near_net_forming").productionRecipe();
        var remelting = findApplication(technologies, "aluminum_lithium_2195_scrap_remelting").productionRecipe();
        assertEquals(1000, alloying.outputsKg().get("aluminum_lithium_2195_alloy"));
        assertEquals(150, machining.outputsKg().get("formed_aluminum_lithium_2195_structure"));
        assertEquals(850, machining.outputsKg().get("aluminum_lithium_2195_scrap"));
        assertEquals(950, forming.outputsKg().get("formed_aluminum_lithium_2195_structure"));
        assertEquals(50, forming.outputsKg().get("aluminum_lithium_2195_scrap"));
        assertEquals(3000, remelting.inputsKg().get("aluminum_lithium_2195_scrap"));
        assertEquals(1.32, remelting.inputsKg().get("refined_lithium"));
        assertEquals(2.7600000000000002, remelting.inputsKg().get("refined_magnesium"));
        assertEquals(5.46, remelting.inputsKg().get("oxygen_gas"));
        assertEquals(2850, remelting.outputsKg().get("aluminum_lithium_2195_alloy"));
        assertEquals(159.54, remelting.outputsKg().get("aluminum_lithium_2195_remelt_dross"));
        assertEquals(2.71, materialById.get("formed_aluminum_lithium_2195_structure").weightPerUnit());
        assertTrue(HullTechnology.baselineStructuralMaterialIds().contains("formed_aluminum_lithium_2195_structure"));
        var baselineHull = findApplication(technologies, "spacecraft").hullTechnology();
        assertEquals("aluminum_lithium_2195_scrap", baselineHull.retirementTechnology()
                .recoveredMaterialIds().get("formed_aluminum_lithium_2195_structure"));
    }

    @Test
    void machiningAndNearNetFormingProduceTenMatchedStructuralGrades() throws IOException {
        var technologies = DataModelLoader.loadTechnologies();
        var materials = DataModelLoader.loadMaterials().stream()
                .collect(java.util.stream.Collectors.toMap(Material::id, item -> item));
        var hull = findApplication(technologies, "spacecraft").hullTechnology();
        var materialIds = HullTechnology.baselineStructuralMaterialIds();
        for (String applicationId : new String[]{"aluminum_lithium_2195_machining",
                "aluminum_lithium_2195_near_net_forming"}) {
            var application = findApplication(technologies, applicationId);
            assertEquals(10, application.development().generations().size());
            for (int grade = 1; grade <= 10; grade++) {
                var generation = application.development().generation(grade);
                String stockId = grade == 1 ? "formed_aluminum_lithium_2195_structure"
                        : "formed_aluminum_lithium_2195_structure_l" + grade;
                double stockYield = applicationId.endsWith("machining") ? 150 : 950;
                double scrapYield = 1000 - stockYield;
                assertEquals(grade, generation.level());
                assertEquals(Map.of(stockId, stockYield, "aluminum_lithium_2195_scrap", scrapYield),
                        generation.recipe().outputsKg());
                assertEquals("aluminum_lithium_2195_structure", materials.get(stockId).gradeFamily());
                assertEquals(grade, materials.get(stockId).grade());
                assertEquals(2.71, materials.get(stockId).weightPerUnit());
                assertEquals(250, materials.get(stockId).strength());
                assertTrue(materialIds.contains(stockId));
                assertEquals("aluminum_lithium_2195_scrap",
                        hull.retirementTechnology().recoveredMaterialIds().get(stockId));
                assertEquals(Map.of("metalworking_tools_l" + (grade - 1), 175.0),
                        generation.construction().equipmentMaterialsKg());
                assertBalanced(generation.recipe().inputsKg(), generation.recipe().outputsKg(), materials,
                        applicationId + " grade " + grade);
            }
        }
    }

    private static TechnicalApplication findApplication(java.util.List<Technology> technologies, String applicationId) {
        return technologies.stream().flatMap(technology -> technology.applications().stream())
                .filter(application -> application.id().equals(applicationId)).findFirst().orElseThrow();
    }

    private static void assertBalanced(Map<String, Double> inputs, Map<String, Double> outputs,
                                       Map<String, Material> materials, String applicationId) {
        var inputAssay = assay(inputs, materials);
        var outputAssay = assay(outputs, materials);
        var elements = new java.util.HashSet<>(inputAssay.keySet());
        elements.addAll(outputAssay.keySet());
        for (String element : elements) {
            assertEquals(inputAssay.getOrDefault(element, 0.0), outputAssay.getOrDefault(element, 0.0),
                    TOLERANCE_KG, "Element balance for " + applicationId + ": " + element);
        }
    }

    private static Map<String, Double> assay(Map<String, Double> quantities, Map<String, Material> materials) {
        var result = new HashMap<String, Double>();
        quantities.forEach((materialId, kilograms) -> materials.get(materialId).composition()
                .forEach((element, fraction) -> result.merge(element, kilograms * fraction / 100, Double::sum)));
        return result;
    }
}
