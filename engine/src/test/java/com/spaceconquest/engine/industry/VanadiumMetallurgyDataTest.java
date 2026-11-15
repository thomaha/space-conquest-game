package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VanadiumMetallurgyDataTest {
    @Test
    void magnetiteAssayControlsPentoxideYieldAndRetainsUnrecoveredElements() {
        var recipe = IndustryRecipeCatalog.find("vanadium_oxide_recovery");
        assertNotNull(recipe);
        var reference = OreAssay.standard("vanadium_bearing_magnetite_ore");
        var enriched = new OreAssay(Map.of("V", 0.56, "O", 40.0, "Fe", 30.0, "Si", 29.44));

        var referenceOutputs = recipe.assayProcess().outputs(recipe, reference);
        var enrichedOutputs = recipe.assayProcess().outputs(recipe, enriched);

        assertTrue(totalElements(enrichedOutputs.get("vanadium_pentoxide"))
                > totalElements(referenceOutputs.get("vanadium_pentoxide")));
        assertEquals(totalElements(reference.elementsKg(1000)), totalProducts(referenceOutputs), 1e-6);
        assertEquals(totalElements(enriched.elementsKg(1000)), totalProducts(enrichedOutputs), 1e-6);
        assertTrue(enrichedOutputs.get("vanadium_recovery_tailings").get("V") > 0);
    }

    @Test
    void aluminothermicReductionBalancesMetalAluminaAndReturnedOxide() {
        var recipe = IndustryRecipeCatalog.find("vanadium_pentoxide_aluminothermic_reduction");
        assertNotNull(recipe);
        var outputs = recipe.assayProcess().outputs(recipe, OreAssay.standard("vanadium_pentoxide"));

        assertEquals(554.4, totalElements(outputs.get("refined_vanadium")), 1e-6);
        assertEquals(925.65, totalElements(outputs.get("alumina")), 1e-6);
        assertEquals(4.95, totalElements(outputs.get("refined_aluminum")), 1e-6);
        assertEquals(10, totalElements(outputs.get("vanadium_pentoxide")), 1e-6);
        assertEquals(1495, totalProducts(outputs), 1e-6);
    }

    @Test
    void titaniumAlloyingArmorFormingAndScrapRecoveryPreserveAlloyAssay() {
        var catalog = IndustryRecipeCatalog.all();
        var alloying = catalog.stream().filter(recipe -> "titanium_6al4v_alloying".equals(recipe.applicationId()))
                .findFirst().orElseThrow();
        var alloyOutputs = alloying.assayProcess().outputs(alloying, OreAssay.standard("refined_titanium"));
        assertEquals(1000, totalElements(alloyOutputs.get("titanium_6al4v_alloy")), 1e-6);
        assertEquals(50, totalElements(alloyOutputs.get("titanium_6al4v_clean_scrap")), 1e-6);
        assertEquals(900, alloyOutputs.get("titanium_6al4v_alloy").get("Ti"), 1e-6);
        assertEquals(60, alloyOutputs.get("titanium_6al4v_alloy").get("Al"), 1e-6);
        assertEquals(40, alloyOutputs.get("titanium_6al4v_alloy").get("V"), 1e-6);

        var recycling = catalog.stream().filter(recipe -> "titanium_6al4v_scrap_recycling".equals(recipe.applicationId()))
                .findFirst().orElseThrow();
        var recovered = recycling.assayProcess().outputs(recycling, OreAssay.standard("titanium_6al4v_clean_scrap"));
        assertEquals(855, recovered.get("titanium_6al4v_alloy").get("Ti"), 1e-6);
        assertEquals(57, recovered.get("titanium_6al4v_alloy").get("Al"), 1e-6);
        assertEquals(38, recovered.get("titanium_6al4v_alloy").get("V"), 1e-6);
        assertEquals(950, totalElements(recovered.get("titanium_6al4v_alloy")), 1e-6);

        var plate = catalog.stream().filter(recipe -> "titanium_6al4v_armor_plate_forming".equals(recipe.applicationId()))
                .findFirst().orElseThrow();
        var plateOutputs = plate.assayProcess().outputs(plate, OreAssay.standard("titanium_6al4v_alloy"));
        assertEquals(1000, totalElements(plateOutputs.get("titanium_6al4v_armor_plate")), 1e-6);
        assertEquals(50, totalElements(plateOutputs.get("titanium_6al4v_clean_scrap")), 1e-6);
        assertEquals(1050, totalProducts(plateOutputs), 1e-6);
    }

    @Test
    void titaniumArmorPlateGradesAdvanceStrengthAndProductionEffort() {
        for (int grade = 2; grade <= 10; grade++) {
            var recipe = IndustryRecipeCatalog.find("titanium_6al4v_armor_plate_forming_l" + grade);
            assertNotNull(recipe);
            assertEquals(1000.0, recipe.outputsKg().get("titanium_6al4v_armor_plate_l" + grade));
            assertEquals(50.0, recipe.outputsKg().get("titanium_6al4v_clean_scrap"));
            assertEquals(300 * (1 + 0.05 * (grade - 1)), recipe.work().workPerBatch(), 1e-6);
            assertEquals(12000 * (1 + 0.05 * (grade - 1)), recipe.work().energyKwhPerBatch(), 1e-6);
        }
    }

    @Test
    void titaniumArmorGradeResearchFormsAContinuousApplicationChain() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .collect(java.util.stream.Collectors.toMap(com.spaceconquest.engine.TechnicalApplication::id, application -> application));
        for (int grade = 2; grade <= 10; grade++) {
            String applicationId = "titanium_6al4v_armor_plate_forming_l" + grade;
            String prerequisiteId = grade == 2 ? "titanium_6al4v_armor_plate_forming"
                    : "titanium_6al4v_armor_plate_forming_l" + (grade - 1);
            assertEquals(java.util.List.of(prerequisiteId), applications.get(applicationId).requiredTechnologies());
        }
    }

    private double totalElements(Map<String, Double> elements) {
        return elements.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private double totalProducts(Map<String, Map<String, Double>> products) {
        return products.values().stream().mapToDouble(this::totalElements).sum();
    }
}
