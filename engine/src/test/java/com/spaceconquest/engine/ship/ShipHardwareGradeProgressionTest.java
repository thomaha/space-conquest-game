package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShipHardwareGradeProgressionTest {
    @Test
    void batteriesAndEachSensorApplicationHaveIndependentTenGradeLadders() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(application -> switch (application.id()) {
                    case "batteries", "civilian_sensor_arrays", "scanners" -> true;
                    default -> false;
                }).toList();
        var materials = DataModelLoader.loadMaterials();
        assertEquals(3, applications.size());

        for (var application : applications) {
            var base = application.shipModule();
            assertNotNull(base);
            assertEquals(1, base.manufacturingGrade());
            assertEquals(10, application.development().generations().size(), application.id());
            for (int grade = 1; grade <= 10; grade++) {
                String suffix = grade == 1 ? "" : "_l" + grade;
                String moduleId = base.id() + suffix;
                String electronics = grade == 1 ? "electronics" : "electronics_l" + grade;
                String computers = grade == 1 ? "electronic_computers" : "electronic_computers_l" + grade;
                var generation = application.development().generation(grade);
                var module = ShipApplicationProduction.technologyModule(moduleId);

                assertNotNull(module, moduleId);
                assertEquals(grade, module.manufacturingGrade());
                assertTrue(generation.recipe().inputsKg().containsKey(electronics), moduleId);
                if (application.id().equals("batteries")) {
                    assertFalse(generation.recipe().inputsKg().containsKey(computers), moduleId);
                    assertFalse(generation.researchRequirements().containsKey("electronic_computers"), moduleId);
                    assertFalse(generation.constructionRequirements().containsKey("electronic_computers"), moduleId);
                    assertFalse(generation.productRequirements().containsKey("electronic_computers"), moduleId);
                } else {
                    assertTrue(generation.recipe().inputsKg().containsKey(computers), moduleId);
                }
                assertEquals(module.dryMassKg(), generation.recipe().outputsKg().get(moduleId), 1e-6);
                assertEquals(module.dryMassKg(), application.shipComponentMaterialsKg().get(moduleId)
                        .values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
                assertEquals(grade, materials.stream().filter(material -> material.id().equals(moduleId))
                        .findFirst().orElseThrow().grade());
                if (application.id().contains("sensor") || application.id().equals("scanners"))
                    assertNotNull(SensorModuleCatalog.module(moduleId));
            }
        }
        var batteries = applications.stream().filter(application -> application.id().equals("batteries")).findFirst().orElseThrow();
        assertFalse(batteries.requiredMaterials().contains("electronic_computers"));
        assertFalse(batteries.shipModule().materialCostsKg().containsKey("electronic_computers"));
        assertTrue(SensorModuleCatalog.IDS.contains("mod_basic_sensors_l10"));
        assertTrue(SensorModuleCatalog.IDS.contains("mod_advanced_sensors_l10"));
    }
}
