package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.industry.MaterialGradePolicy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TargetingSystemGradeProgressionTest {
    @Test
    void fireControlIsAnIndependentTenGradeShipModule() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(candidate -> candidate.id().equals("ship_targeting_systems"))
                .findFirst().orElseThrow();
        var materials = DataModelLoader.loadMaterials();
        assertEquals(10, application.development().generations().size());
        assertTrue(application.requiredTechnologies().contains("computers"));
        assertTrue(application.requiredTechnologies().contains("electromagnetic_weapons"));

        for (int grade = 1; grade <= 10; grade++) {
            String suffix = grade == 1 ? "" : "_l" + grade;
            String moduleId = "mod_ship_targeting_system" + suffix;
            String electronics = grade == 1 ? "electronics" : "electronics_l" + grade;
            String computers = grade == 1 ? "electronic_computers" : "electronic_computers_l" + grade;
            var generation = application.development().generation(grade);
            var module = ShipComponentCatalog.module(moduleId);

            assertNotNull(module, moduleId);
            assertEquals(grade, module.manufacturingGrade());
            assertEquals(1000, module.dryMassKg(), 1e-9);
            assertEquals(1000, generation.recipe().outputsKg().get(moduleId), 1e-9);
            assertEquals(1000, application.shipComponentMaterialsKg().get(moduleId)
                    .values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
            assertTrue(generation.recipe().inputsKg().containsKey(electronics));
            assertTrue(generation.recipe().inputsKg().containsKey(computers));
            assertEquals(grade, MaterialGradePolicy.minimumGrade(moduleId, materials));
            assertTrue(MaterialGradePolicy.qualifyingMaterialIds(moduleId, materials).contains("mod_ship_targeting_system_l10"));
        }
    }
}
