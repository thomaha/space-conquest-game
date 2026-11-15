package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SolarArrayGradeProgressionTest {
    @Test
    void spacecraftArrayAssemblyUsesThePanelAndControlGradesFromItsGeneration() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(candidate -> candidate.id().equals("ship_solar_array_assembly"))
                .findFirst().orElseThrow();
        var materials = DataModelLoader.loadMaterials();

        assertEquals(10, application.development().generations().size());
        double[] outputKw = {120, 168, 228, 288, 336, 378, 408, 456, 504, 540};
        for (int grade = 1; grade <= 10; grade++) {
            String suffix = grade == 1 ? "" : "_l" + grade;
            String moduleId = "mod_solar_array" + suffix;
            String panelId = "photovoltaic_panel_stock" + suffix;
            String mountId = "solar_array_mount_equipment_l" + grade;
            int electronicsLevel = (grade + 1) / 2;
            String electronicsId = electronicsLevel == 1 ? "electronics" : "electronics_l" + electronicsLevel;
            var generation = application.development().generation(grade);
            var module = ShipApplicationProduction.technologyModule(moduleId);
            var moduleBill = application.shipComponentMaterialsKg().get(moduleId);
            var resource = materials.stream().filter(material -> material.id().equals(moduleId))
                    .findFirst().orElseThrow();

            assertNotNull(module, moduleId);
            assertEquals(grade, module.manufacturingGrade());
            assertEquals(grade, resource.grade());
            assertEquals("ship_component_mod_solar_array", resource.gradeFamily());
            assertTrue(moduleBill.containsKey(panelId), moduleId);
            assertTrue(moduleBill.containsKey(mountId), moduleId);
            assertEquals(2000, moduleBill.get(panelId), 1e-6);
            assertEquals(500, moduleBill.get(mountId), 1e-6);
            assertEquals(45, generation.recipe().inputsKg().get(electronicsId), 1e-6, moduleId);
            assertFalse(generation.recipe().inputsKg().containsKey("electronic_computers"), moduleId);
            assertEquals(electronicsLevel, generation.researchRequirements().get("electronics"), moduleId);
            assertEquals(electronicsLevel, generation.constructionRequirements().get("electronics"), moduleId);
            assertEquals(electronicsLevel, generation.productRequirements().get("electronics"), moduleId);
            assertFalse(generation.productRequirements().containsKey("electronic_computers"), moduleId);
            assertEquals(grade, generation.productRequirements().get("solar_panel_manufacturing"), moduleId);
            assertEquals(500, generation.recipe().inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                    1e-6, moduleId);
            assertEquals(500, generation.recipe().outputsKg().get(mountId), 1e-6);
            assertEquals(module.dryMassKg(), moduleBill.values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
            assertEquals(outputKw[grade - 1], module.powerOutputKw(), 1e-6);
            assertEquals(outputKw[grade - 1], ShipPowerProfile.capture(java.util.List.of(module)).solarKw(), 1e-6);
        }
    }
}
