package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AntimatterProductionApplicationDataTest {
    @Test
    void productionAcceleratorHasOrbitalEnergyIntensiveGradeProgression() throws Exception {
        var technologies = DataModelLoader.loadTechnologies();
        DevelopmentCatalogValidation.validate(technologies, MaterialGradePolicy.catalog());
        var application = technologies.stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> "antimatter_production_app".equals(candidate.id())).findFirst().orElseThrow();
        var recipe = application.productionRecipe();
        assertNotNull(recipe);
        assertEquals(recipe, application.development().generation(1).recipe());
        assertEquals("ORBITAL_FACTORY", recipe.factory().orbitalModuleType());
        assertEquals("MICROGRAVITY_NATIVE", recipe.factory().environment());
        var moduleDesign = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(application.id());
        assertNotNull(moduleDesign);
        assertEquals("ORBITAL_FACTORY", moduleDesign.template().module().type());
        assertEquals("contained_antimatter", recipe.energyMaterialConversion().energyKwhPerOutputKg()
                .keySet().iterator().next());

        double previousEnergyPerKg = Double.POSITIVE_INFINITY;
        double previousOutputKg = 0;
        double[] outputMultipliers = { 1, 5, 25, 125, 250, 500, 1000, 2000, 4000, 8000 };
        double previousConstructionMass = 0;
        for (int level = 1; level <= 10; level++) {
            int currentLevel = level;
            var generation = application.development().generation(level);
            var current = generation.recipe();
            var bill = generation.size(1).materialsKg();
            String electronics = level == 1 ? "electronics" : "electronics_l" + level;
            String computers = level == 1 ? "electronic_computers" : "electronic_computers_l" + level;
            double outputKg = current.outputsKg().get("contained_antimatter");
            double energyPerKg = current.energyMaterialConversion().energyKwhPerOutputKg().get("contained_antimatter");

            assertEquals(0.0000005 * outputMultipliers[level - 1], outputKg, 1e-15);
            assertEquals(240000000, current.work().energyKwhPerBatch(), 1e-6);
            assertEquals(10000000, current.powerDrawKw(), 1e-6);
            assertEquals(energyPerKg * outputKg, current.work().energyKwhPerBatch(), 1e-6);
            assertEquals(current.work().energyKwhPerBatch() / 24, current.powerDrawKw(), 1e-6);
            assertTrue(energyPerKg >= 50000000000.0);
            if (level > 1) {
                assertTrue(outputKg > previousOutputKg);
                assertEquals(previousEnergyPerKg / (outputKg / previousOutputKg), energyPerKg,
                        previousEnergyPerKg * 1e-12);
            }
            assertTrue(bill.containsKey(electronics));
            assertTrue(bill.containsKey(computers));
            assertEquals(level, MaterialGradePolicy.minimumGrade(electronics, MaterialGradePolicy.catalog()));
            assertEquals(level, MaterialGradePolicy.minimumGrade(computers, MaterialGradePolicy.catalog()));
            assertTrue(bill.containsKey("antimatter_containment_cell"));
            assertTrue(bill.containsKey("superconducting_cuprates"));
            assertTrue(bill.containsKey("radiation_hardened_semiconductors"));
            assertTrue(bill.containsKey("refined_tungsten"));
            assertEquals(bill, current.factory().constructionMaterialsKg());
            assertTrue(generation.size(1).equipment().stream()
                    .anyMatch(equipment -> equipment.minimumLevel() >= currentLevel - 1));
            assertTrue(bill.values().stream().mapToDouble(Double::doubleValue).sum() > previousConstructionMass);
            previousEnergyPerKg = energyPerKg;
            previousOutputKg = outputKg;
            previousConstructionMass = bill.values().stream().mapToDouble(Double::doubleValue).sum();
        }
        assertTrue(application.development().generation(3).recipe().outputsKg().get("contained_antimatter") >= 0.00001);
        assertTrue(application.development().generation(4).recipe().outputsKg().get("contained_antimatter") >= 0.00005);
        assertTrue(application.development().generation(4).recipe().outputsKg().get("contained_antimatter")
                * FactorySizing.multiplier(10) >= 0.002);
    }
}
