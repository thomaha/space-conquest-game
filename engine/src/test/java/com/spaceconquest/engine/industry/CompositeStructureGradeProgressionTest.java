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

class CompositeStructureGradeProgressionTest {
    private static final Map<String, String> ROUTES = Map.of(
            "carbon_fiber_composite_forming", "formed_carbon_fiber_structure",
            "carbon_fiber_cnt_composite_forming", "formed_carbon_fiber_cnt_structure");

    @Test
    void compositeFormingRoutesProduceTenGradeMatchedHullStocks() throws IOException {
        var technologies = DataModelLoader.loadTechnologies();
        var catalog = DataModelLoader.loadMaterials();
        var materials = catalog.stream().collect(java.util.stream.Collectors.toMap(Material::id, item -> item));
        DevelopmentCatalogValidation.validate(technologies, catalog);
        var hull = findApplication(technologies, "spacecraft").hullTechnology();
        var hullStocks = HullTechnology.baselineStructuralMaterialIds();

        for (var route : ROUTES.entrySet()) {
            var application = findApplication(technologies, route.getKey());
            assertEquals(10, application.development().generations().size(), route.getKey());
            for (int grade = 1; grade <= 10; grade++) {
                verifyGrade(application, route.getValue(), grade, materials, hull, hullStocks);
            }
        }
    }

    private static void verifyGrade(TechnicalApplication application, String baseId, int grade,
                                    Map<String, Material> materials,
                                    com.spaceconquest.engine.ship.HullTechnology hull,
                                    java.util.List<String> hullStocks) {
        var generation = application.development().generation(grade);
        String stockId = grade == 1 ? baseId : baseId + "_l" + grade;
        String scrapId = application.id().equals("carbon_fiber_composite_forming")
                ? "carbon_fiber_composite_trim_scrap" : "carbon_fiber_cnt_composite_trim_scrap";

        assertEquals(grade - 1, generation.sizes().get(1).equipment().getFirst().minimumLevel());
        assertEquals(950.0, generation.recipe().outputsKg().get(stockId));
        assertEquals(50.0, generation.recipe().outputsKg().get(scrapId));
        String expectedFamily = application.id().equals("carbon_fiber_composite_forming")
                ? "carbon_fiber_composite_structure" : "carbon_fiber_cnt_composite_structure";
        assertEquals(expectedFamily, materials.get(stockId).gradeFamily());
        assertEquals(grade, materials.get(stockId).grade());
        assertEquals(materials.get(baseId).composition(), materials.get(stockId).composition());
        assertEquals(materials.get(baseId).weightPerUnit(), materials.get(stockId).weightPerUnit());
        assertEquals(materials.get(baseId).strength(), materials.get(stockId).strength());
        assertTrue(hullStocks.contains(stockId));
        assertEquals(scrapId, hull.retirementTechnology().recoveredMaterialIds().get(stockId));
        assertBalanced(generation.recipe().inputsKg(), generation.recipe().outputsKg(), materials, application.id());
    }

    private static TechnicalApplication findApplication(java.util.List<Technology> technologies, String id) {
        return technologies.stream().flatMap(technology -> technology.applications().stream())
                .filter(application -> application.id().equals(id)).findFirst().orElseThrow();
    }

    private static void assertBalanced(Map<String, Double> inputs, Map<String, Double> outputs,
                                       Map<String, Material> materials, String process) {
        var inputElements = assay(inputs, materials);
        var outputElements = assay(outputs, materials);
        var elements = new java.util.HashSet<>(inputElements.keySet());
        elements.addAll(outputElements.keySet());
        for (String element : elements) {
            assertEquals(inputElements.getOrDefault(element, 0.0), outputElements.getOrDefault(element, 0.0),
                    0.01, "Element balance for " + process + ": " + element);
        }
    }

    private static Map<String, Double> assay(Map<String, Double> quantities, Map<String, Material> materials) {
        var elements = new HashMap<String, Double>();
        quantities.forEach((id, kg) -> materials.get(id).composition().forEach((element, fraction) ->
                elements.merge(element, kg * fraction / 100, Double::sum)));
        return elements;
    }
}
