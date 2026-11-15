package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class CargoHoldGradeProgressionTest {
    @Test
    void pressurizedCargoHoldHasTenGradesWithoutChangingItsReferenceCapacityOrMass() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(candidate -> candidate.id().equals("pressurized_cargo_holds"))
                .findFirst().orElseThrow();
        var materials = DataModelLoader.loadMaterials();
        assertEquals(10, application.development().generations().size());

        for (int grade = 1; grade <= 10; grade++) {
            String suffix = grade == 1 ? "" : "_l" + grade;
            String moduleId = "mod_cargo_vault" + suffix;
            var generation = application.development().generation(grade);
            var module = ShipApplicationProduction.technologyModule(moduleId);
            var material = materials.stream().filter(item -> item.id().equals(moduleId)).findFirst().orElseThrow();

            assertNotNull(module, moduleId);
            assertEquals(grade, module.manufacturingGrade());
            assertEquals(grade, material.grade());
            assertEquals("ship_component_mod_cargo_vault", material.gradeFamily());
            assertEquals(grade - 1, generation.equipment().getFirst().minimumLevel());
            assertEquals(4440, generation.recipe().outputsKg().get(moduleId), 1e-6);
            assertEquals(4440, application.shipComponentMaterialsKg().get(moduleId)
                    .values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
            assertEquals(9000, module.operationalStats().get("cargoCapacityKg"), 1e-6);
            assertEquals(1, generation.productRequirements().get("electronics"));
            assertEquals(1, generation.productRequirements().get("electronic_computers"));
        }
    }
}
