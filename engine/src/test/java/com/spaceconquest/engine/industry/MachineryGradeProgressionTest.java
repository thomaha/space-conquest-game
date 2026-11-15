package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MachineryGradeProgressionTest {
    @Test
    void machineryHasTenMassBalancedGradesWithoutComputerInputs() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(candidate -> candidate.id().equals("machinery_manufacturing"))
                .findFirst().orElseThrow();
        var materials = DataModelLoader.loadMaterials();

        assertEquals(10, application.development().generations().size());
        for (int grade = 1; grade <= 10; grade++) {
            String productId = grade == 1 ? "machinery" : "machinery_l" + grade;
            var generation = application.development().generation(grade);
            var recipe = generation.recipe();

            assertEquals(1000, recipe.outputsKg().get(productId), 1e-9);
            assertEquals(1000, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
            assertFalse(recipe.inputsKg().keySet().stream().anyMatch(id -> id.startsWith("electronic_computers")));
            assertEquals(grade - 1, generation.equipment().getFirst().minimumLevel());
            assertEquals(grade, MaterialGradePolicy.minimumGrade(productId, materials));
            if (grade < 10) {
                var qualifying = MaterialGradePolicy.qualifyingMaterialIds(productId, materials);
                assertEquals(productId, qualifying.getFirst());
                assertEquals("machinery_l10", qualifying.getLast());
            }
        }
    }
}
