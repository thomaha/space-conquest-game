package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PropellantTankGradeProgressionTest {
    @Test
    void eachPropellantTankFamilyHasTenSelectableGradesAndKeepsItsFuelCompatibility() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(application -> switch (application.id()) {
                    case "rocket_propellant_tanks", "methalox_propellant_tanks", "hydrolox_propellant_tanks" -> true;
                    default -> false;
                }).toList();
        var materials = DataModelLoader.loadMaterials();
        assertEquals(3, applications.size());

        for (var application : applications) {
            String baseId = application.shipModule().id();
            assertEquals(10, application.development().generations().size(), application.id());
            for (int grade = 1; grade <= 10; grade++) {
                String suffix = grade == 1 ? "" : "_l" + grade;
                String moduleId = baseId + suffix;
                var generation = application.development().generation(grade);
                var module = ShipApplicationProduction.technologyModule(moduleId);
                var capability = ShipApplicationProduction.tankCapability(moduleId);
                var material = materials.stream().filter(item -> item.id().equals(moduleId)).findFirst().orElseThrow();

                assertNotNull(module, moduleId);
                assertNotNull(capability, moduleId);
                assertEquals(grade, module.manufacturingGrade());
                assertEquals(grade, material.grade());
                assertEquals("ship_component_" + baseId, material.gradeFamily());
                assertEquals(grade - 1, generation.equipment().getFirst().minimumLevel());
                assertTrue(generation.productRequirements().isEmpty(), application.id());
                var moduleBill = application.shipComponentMaterialsKg().get(moduleId);
                String factoryStock = moduleBill.keySet().stream()
                        .filter(generation.recipe().outputsKg()::containsKey).findFirst().orElseThrow();
                assertEquals(moduleBill.get(factoryStock), generation.recipe().outputsKg().get(factoryStock), 1e-6);
                assertEquals(module.dryMassKg(), moduleBill
                        .values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
                assertFalse(generation.recipe().inputsKg().containsKey("electronics"), application.id());
                assertFalse(generation.recipe().inputsKg().containsKey("electronic_computers"), application.id());
            }
        }

        assertTrue(PropulsionCatalog.validConfiguration(java.util.List.of(
                "mod_methalox_rocket_l4", "mod_methalox_propellant_tank_l9"), 15_000));
        assertTrue(PropulsionCatalog.validConfiguration(java.util.List.of(
                "mod_hydrolox_rocket_l7", "mod_hydrolox_propellant_tank_l10"), 15_000));
        assertFalse(PropulsionCatalog.validConfiguration(java.util.List.of(
                "mod_methalox_rocket_l4", "mod_hydrolox_propellant_tank_l9"), 15_000));
    }
}
