package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ControlModuleProductionTest {
    @Test void uncrewedControlAndCrewedCommandCapsuleAreFinishedProductsCapturedInShipAssembly() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream()).toList();
        var state = GameState.builder().build();
        var frame = new ShipHullFrame("frame", "Frame", 30, "formed_ship_structure", 15000, 60,
                "spacecraft", 30, 1);
        var specification = new ShipDesignSpecification("control-test", "Control test", "owner", ShipRole.EXPLORER,
                "formed_ship_structure", List.of(), "steel", 0.5, 30);

        for (var entry : Map.of("mod_uncrewed_control_module", "uncrewed_control_module_production",
                "mod_crewed_command_capsule", "crewed_command_capsule_production").entrySet()) {
            var application = applications.stream().filter(item -> entry.getValue().equals(item.id())).findFirst().orElseThrow();
            var recipe = application.productionRecipe();
            var module = ShipComponentCatalog.module(entry.getKey());
            assertNotNull(module);
            assertEquals(Map.of(module.id(), module.dryMassKg()), recipe.outputsKg());
            assertEquals(module.dryMassKg(), recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-8);
            assertTrue(ShipApplicationProduction.controlModuleIds().contains(module.id()));
            if (module.id().equals("mod_crewed_command_capsule")) {
                assertEquals(2220, module.dryMassKg());
                assertEquals(1570, application.productionRecipe().inputsKg().get("formed_ship_structure"));
                assertTrue(module.operationalStats().getOrDefault("crewInterface", 0.0) > 0);
                assertTrue(module.operationalStats().getOrDefault("pressurizedCrewCabin", 0.0) > 0);
                assertTrue(module.operationalStats().getOrDefault("integratedLifeSupport", 0.0) > 0);
            }

            var assembly = ShipBlueprintAssembly.capture(state, specification, frame,
                    frame.frameMassKg() + module.dryMassKg(), List.of(module));
            assertEquals(Map.of(module.id(), module.dryMassKg()),
                    assembly.installations().getFirst().production().materialsKg());
        }
    }

    @Test void autonomousControlHasTenShipAndStationGradesWithoutReplacingCrewedCapsule() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(item -> "uncrewed_control_module_production".equals(item.id())).findFirst().orElseThrow();
        assertEquals(10, application.development().generations().size());
        for (int grade = 1; grade <= 10; grade++) {
            String suffix = grade == 1 ? "" : "_l" + grade;
            String moduleId = "mod_uncrewed_control_module" + suffix;
            var generation = application.development().generations().get(grade - 1);
            assertEquals(grade, generation.level());
            assertEquals(Map.of(moduleId, 100.0), generation.recipe().outputsKg());
            assertEquals(20.0, generation.recipe().inputsKg().get("electronics" + suffix));
            assertEquals(40.0, generation.recipe().inputsKg().get("electronic_computers" + suffix));
            var shipModule = ShipComponentCatalog.module(moduleId);
            assertNotNull(shipModule);
            assertEquals(grade, shipModule.manufacturingGrade());
            assertEquals(1.0, shipModule.operationalStats().get("autonomousControl"));
            assertEquals(0.0, shipModule.operationalStats().get("crewInterface"));
            assertEquals(2_000_000.0, shipModule.operationalStats().get("communicationsRangeKm"));
            assertTrue(ShipApplicationProduction.controlModuleIds().contains(moduleId));

            String stationTemplateId = "automated_control_core" + suffix;
            var stationTemplate = ShipyardTechnology.stationModuleTemplate(stationTemplateId);
            assertNotNull(stationTemplate);
            assertEquals(com.spaceconquest.engine.macrostructure.StationModule.TYPE_CONTROL,
                    stationTemplate.module().type());
            assertEquals(0, stationTemplate.module().requiredWorkers());
            assertEquals(Map.of(moduleId, 100.0), stationTemplate.constructionMaterialsKg());
            assertEquals("uncrewed_control_module_production",
                    ShipyardTechnology.stationModuleApplication(stationTemplateId));
            assertEquals(grade, stationTemplate.minimumApplicationGeneration());
            assertEquals(2_000_000.0, stationTemplate.communicationsRangeKm());
        }
        var crewedCapsule = ShipComponentCatalog.module("mod_crewed_command_capsule");
        assertNotNull(crewedCapsule);
        assertTrue(crewedCapsule.operationalStats().getOrDefault("crewInterface", 0.0) > 0);
        assertTrue(crewedCapsule.operationalStats().getOrDefault("pressurizedCrewCabin", 0.0) > 0);
        assertTrue(crewedCapsule.operationalStats().getOrDefault("integratedLifeSupport", 0.0) > 0);
        assertTrue(crewedCapsule.operationalStats().getOrDefault("communicationsRangeKm", 0.0) > 0);
        assertFalse(crewedCapsule.operationalStats().getOrDefault("autonomousControl", 0.0) > 0);
        assertEquals(2_000_000.0, ShipComponentCatalog.module("mod_basic_sensors")
                .operationalStats().get("communicationsRangeKm"));
        assertEquals(200_000_000.0, ShipComponentCatalog.module("mod_advanced_sensors")
                .operationalStats().get("communicationsRangeKm"));
    }

    @Test void crewedCommandCapsuleHasTenMatchedControlAndStructureGrades() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(item -> "crewed_command_capsule_production".equals(item.id())).findFirst().orElseThrow();
        var materials = DataModelLoader.loadMaterials().stream().collect(java.util.stream.Collectors.toMap(
                com.spaceconquest.engine.Material::id, material -> material));
        assertEquals(10, application.development().generations().size());
        for (int grade = 1; grade <= 10; grade++) {
            String suffix = grade == 1 ? "" : "_l" + grade;
            String moduleId = "mod_crewed_command_capsule" + suffix;
            var generation = application.development().generation(grade);
            assertEquals(grade, generation.researchRequirements().get("electronics"));
            assertEquals(grade, generation.researchRequirements().get("electronic_computers"));
            assertEquals(grade - 1, generation.size(1).equipment().getFirst().minimumLevel());
            assertEquals(Map.of("metalworking_tools_l" + (grade - 1), 50.0),
                    generation.construction().equipmentMaterialsKg());
            assertEquals(Map.of("electronic_computers" + suffix, 250.0, "electronics" + suffix, 120.0,
                    "refined_copper", 80.0, "refined_aluminum", 100.0, "steel", 100.0,
                    "formed_ship_structure" + suffix, 1570.0), generation.recipe().inputsKg());
            assertEquals(Map.of(moduleId, 2220.0), generation.recipe().outputsKg());
            var module = ShipApplicationProduction.technologyModule(moduleId);
            assertNotNull(module);
            assertEquals(grade, module.manufacturingGrade());
            assertEquals(2220.0, module.dryMassKg());
            assertEquals("ship_component_mod_crewed_command_capsule", materials.get(moduleId).gradeFamily());
            assertEquals(grade, materials.get(moduleId).grade());
        }
    }
}
