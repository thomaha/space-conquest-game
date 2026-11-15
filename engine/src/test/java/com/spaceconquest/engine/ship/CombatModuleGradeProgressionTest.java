package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.industry.MaterialGradePolicy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CombatModuleGradeProgressionTest {
    @Test
    void combatApplicationsProduceTenGradesWithMatchingElectronicsAndComputers() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(application -> application.combatModule() != null).toList();
        var materials = DataModelLoader.loadMaterials();
        assertEquals(12, applications.size());

        for (var application : applications) {
            assertEquals(10, application.development().generations().size(), application.id());
            var base = application.combatModule();
            for (int grade = 1; grade <= 10; grade++) {
                String suffix = grade == 1 ? "" : "_l" + grade;
                String moduleId = base.id() + suffix;
                String electronics = grade == 1 ? "electronics" : "electronics_l" + grade;
                String computers = grade == 1 ? "electronic_computers" : "electronic_computers_l" + grade;
                var generation = application.development().generation(grade);
                var manufactured = CombatModuleCatalog.module(moduleId);

                assertNotNull(generation, application.id() + " level " + grade);
                assertNotNull(manufactured, moduleId);
                assertEquals(grade, manufactured.manufacturingGrade());
                assertEquals(base.operationalStats(), manufactured.operationalStats());
                assertEquals(base.powerDrawKw(), manufactured.powerDrawKw(), 1e-9);
                assertEquals(base.slotCost(), manufactured.slotCost());
                assertTrue(generation.recipe().inputsKg().containsKey(electronics), moduleId);
                assertTrue(generation.recipe().inputsKg().containsKey(computers), moduleId);
                assertEquals(moduleId, generation.recipe().outputsKg().keySet().iterator().next());
                assertEquals(manufactured.dryMassKg(), generation.recipe().outputsKg().get(moduleId), 1e-6);
                assertEquals(manufactured.dryMassKg(), application.shipComponentMaterialsKg().get(moduleId)
                        .values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
                assertEquals(grade, MaterialGradePolicy.minimumGrade(moduleId, materials));
                assertTrue(CombatModuleCatalog.IDS.contains(moduleId));
                if (grade < 10) {
                    String topGradeId = base.id() + "_l10";
                    assertTrue(MaterialGradePolicy.qualifyingMaterialIds(moduleId, materials).contains(topGradeId));
                }
            }
        }
    }

    @Test
    void laserElectronicsGradeFollowsTheManufacturingGrade() throws Exception {
        for (String applicationId : new String[]{"laser_weapons", "pd_lasers"}) {
            var application = DataModelLoader.loadTechnologies().stream()
                    .flatMap(technology -> technology.applications().stream())
                    .filter(candidate -> candidate.id().equals(applicationId)).findFirst().orElseThrow();
            for (int grade = 1; grade <= 10; grade++) {
                var recipe = application.development().generation(grade).recipe();
                String electronics = grade == 1 ? "electronics" : "electronics_l" + grade;
                assertTrue(recipe.inputsKg().containsKey(electronics), applicationId + " level " + grade);
            }
        }
    }
}
