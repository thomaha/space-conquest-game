package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.industry.MaterialGradePolicy;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PropulsionApplicationDataTest {
    @Test
    void chemicalDrivePerformanceAndPropellantsComeFromApplications() throws Exception {
        assertApplicationDrive("rocket_engines", "mod_chemical_rocket", "rocketry",
                "rp1_kerosene", "liquid_oxygen", 0.28, 3400);
        assertApplicationDrive("methalox_rocket_engines", "mod_methalox_rocket", "methalox_propulsion",
                "liquid_methane", "liquid_oxygen", 0.22, 3700);
        assertApplicationDrive("hydrolox_rocket_engines", "mod_hydrolox_rocket", "hydrolox_propulsion",
                "liquid_hydrogen", "liquid_oxygen", 0.17, 4500);
    }

    @Test
    void remainingDriveAndReactorFuelProfilesComeFromApplications() throws Exception {
        assertApplicationDrive("fission_engines", "mod_fission_thruster", "nuclear_fission",
                "hydrogen_gas", null, 1.0, 9000);
        assertApplicationDrive("fusion_engines", "mod_fusion_drive", "nuclear_fusion",
                "hydrogen_gas", null, 1.0, 1_000_000);
        assertApplicationDrive("mpd_ion_drives", "mod_ion_drive", "superconductors",
                "methane_ice", null, 1.0, 40_000);
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream()).toList();
        var antimatter = applications.stream().filter(item -> item.shipDriveCapability() != null
                && item.shipDriveCapability().moduleId().equals("mod_antimatter_drive")).findFirst().orElseThrow();
        assertEquals("antimatter", antimatter.shipDriveCapability().technologyId());
        assertEquals("contained_antimatter", antimatter.shipDriveCapability().propellantId());
        assertEquals(100_000_000, antimatter.shipDriveCapability().exhaustVelocityMps(), 1e-9);
        assertEquals("contained_antimatter", PropulsionCatalog.drive("mod_antimatter_drive").propellantId());

        assertDriveModule("mod_methalox_rocket", 4200, 22, 620_000, 4, 3);
        assertDriveModule("mod_hydrolox_rocket", 5000, 25, 650_000, 5, 4);
        assertDriveModule("mod_fission_thruster", 6000, 100, 850_000, 5, 4);
        assertDriveModule("mod_fusion_drive", 5000, 200, 1_200_000, 8, 8);
        assertDriveModule("mod_ion_drive", 4500, 120, 3.9, 6, 7);
        assertDriveModule("mod_antimatter_drive", 6000, 300, 1_500_000, 10, 10);

        assertReactorFuel("mod_fission_thruster", "refined_uranium", 1.0, 0.001);
        assertReactorFuel("mod_fusion_drive", "hydrogen_gas", 0.15, 0.0);
        assertReactorFuel("mod_fusion_drive", "deuterium_gas", 0.60, 0.02);
        assertReactorFuel("mod_fusion_drive", "fusion_fuel_pellets", 1.0, 0.01);
        assertTrue(PropulsionCatalog.reactorFuels("mod_ion_drive").isEmpty());
    }

    private void assertReactorFuel(String moduleId, String materialId, double exhaustMultiplier,
                                   double kgPerPropellantKg) {
        var fuel = PropulsionCatalog.reactorFuel(moduleId, materialId);
        assertNotNull(fuel);
        assertEquals(exhaustMultiplier, fuel.exhaustMultiplier(), 1e-9);
        assertEquals(kgPerPropellantKg, fuel.kgPerPropellantKg(), 1e-9);
    }

    private void assertDriveModule(String moduleId, double massKg, double powerDrawKw,
                                   double thrustN, int slotCost, int complexity) {
        var module = PropulsionCatalog.module(moduleId);
        assertNotNull(module);
        assertEquals(massKg, module.dryMassKg(), 1e-9);
        assertEquals(powerDrawKw, module.powerDrawKw(), 1e-9);
        assertEquals(thrustN, module.thrustOutputN(), 1e-9);
        assertEquals(slotCost, module.slotCost());
        assertEquals(complexity, module.complexityLevel());
    }

    private void assertApplicationDrive(String applicationId, String moduleId, String technologyId,
                                        String propellantId, String oxidizerId, double fuelFraction,
                                        double exhaustVelocityMps) throws Exception {
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(item -> item.id().equals(applicationId)).findFirst().orElseThrow();
        var capability = application.shipDriveCapability();
        var drive = PropulsionCatalog.drive(moduleId);
        assertNotNull(capability);
        assertEquals(moduleId, capability.moduleId());
        assertEquals(technologyId, capability.technologyId());
        assertEquals(propellantId, capability.propellantId());
        assertEquals(oxidizerId, capability.oxidizerId());
        assertEquals(fuelFraction, capability.fuelFraction(), 1e-9);
        assertEquals(exhaustVelocityMps, capability.exhaustVelocityMps(), 1e-9);
        assertEquals(technologyId, drive.technologyId());
        assertEquals(propellantId, drive.propellantId());
        assertEquals(oxidizerId, drive.oxidizerId());
        assertEquals(fuelFraction, drive.fuelFraction(), 1e-9);
        assertEquals(exhaustVelocityMps, drive.exhaustVelocityMps(), 1e-9);
        if (!applicationId.equals("rocket_engines")) {
            var recipe = application.productionRecipe();
            double moduleMass = capability.module().dryMassKg();
            assertNotNull(recipe);
            assertEquals(moduleMass, recipe.outputsKg().get(moduleId), 1e-6);
            assertEquals(recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                    recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
            assertEquals(moduleMass, application.shipComponentMaterialsKg().get(moduleId).values()
                    .stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
            assertEquals(recipe, application.development().generation(1).recipe());
            assertNotNull(application.development().generation(1).size(1));
            assertEquals(recipe.infrastructure().constructionMaterialsKg(),
                    application.development().generation(1).size(1).materialsKg());
        }
    }

    @Test
    void rp1EngineModuleComesFromItsProductionApplication() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(item -> item.id().equals("rocket_engines"))
                .findFirst().orElseThrow();

        var module = application.shipModule();
        assertNotNull(module);
        assertEquals("mod_chemical_rocket", module.id());
        assertEquals(1, module.manufacturingGrade());
        assertEquals(4000, module.dryMassKg(), 1e-9);
        assertEquals(600_000, module.thrustOutputN(), 1e-9);
        assertEquals(application.shipComponentMaterialsKg().get(module.id()), module.materialCostsKg());
        assertEquals(module.dryMassKg(), application.productionRecipe().outputsKg().get(module.id()), 1e-9);
        assertEquals(module, ShipApplicationProduction.technologyModule(module.id()));
        assertEquals(module, PropulsionCatalog.module(module.id()));
    }

    @Test
    void rp1EngineGradesUseMatchingElectronicsAndPreserveTheCurrentDriveProfile() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(item -> item.id().equals("rocket_engines"))
                .findFirst().orElseThrow();

        assertEquals(10, application.development().generations().size());
        for (int grade = 1; grade <= 10; grade++) {
            String suffix = grade == 1 ? "" : "_l" + grade;
            String moduleId = "mod_chemical_rocket" + suffix;
            String electronicsId = grade == 1 ? "electronics" : "electronics_l" + grade;
            var generation = application.development().generation(grade);
            var module = ShipApplicationProduction.technologyModule(moduleId);
            assertNotNull(module);
            assertEquals(grade, module.manufacturingGrade());
            assertEquals(4000, module.dryMassKg(), 1e-9);
            assertEquals(600_000, module.thrustOutputN(), 1e-9);
            assertEquals(grade - 1, generation.equipment().getFirst().minimumLevel());
            assertEquals(4000, generation.recipe().outputsKg().get(moduleId), 1e-9);
            assertEquals(200, generation.recipe().inputsKg().get(electronicsId), 1e-9);
            String computerId = computerInputId(generation.recipe().inputsKg());
            assertTrue(generation.recipe().inputsKg().get(computerId) > 0);
            assertTrue(MaterialGradePolicy.minimumGrade(computerId, DataModelLoader.loadMaterials()) <= grade);
            assertEquals(grade, MaterialGradePolicy.minimumGrade(moduleId, DataModelLoader.loadMaterials()));
            assertEquals("rp1_kerosene", PropulsionCatalog.drive(moduleId).propellantId());
            assertEquals(3400, PropulsionCatalog.drive(moduleId).exhaustVelocityMps(), 1e-9);
            assertTrue(PropulsionCatalog.availableMainDriveIds().contains(moduleId));
            assertTrue(PropulsionCatalog.validConfiguration(java.util.List.of(moduleId,
                    PropulsionCatalog.tankModuleForDrive(moduleId)), 15_000));
        }
        assertTrue(MaterialGradePolicy.qualifyingMaterialIds("mod_chemical_rocket_l2", DataModelLoader.loadMaterials())
                .contains("mod_chemical_rocket_l10"));
    }

    @Test
    void methaneAndHydrogenEngineGradesUseTheirApplicationBillsAndPreserveDriveProfiles() throws Exception {
        assertChemicalEngineGrades("methalox_rocket_engines", "mod_methalox_rocket", 4200, 620_000, 3700);
        assertChemicalEngineGrades("hydrolox_rocket_engines", "mod_hydrolox_rocket", 5000, 650_000, 4500);
    }

    @Test
    void nuclearElectricAndAntimatterDrivesHaveGradeSpecificManufacturing() throws Exception {
        assertChemicalEngineGrades("fission_engines", "mod_fission_thruster", 6000, 850_000, 9000);
        assertChemicalEngineGrades("fusion_engines", "mod_fusion_drive", 5000, 1_200_000, 1_000_000);
        assertChemicalEngineGrades("mpd_ion_drives", "mod_ion_drive", 4500, 3.9, 40_000);
        assertChemicalEngineGrades("antimatter_engines", "mod_antimatter_drive", 6000, 1_500_000, 100_000_000);
    }

    @Test
    void advancedDriveResearchCostsFollowTheirRelatedApplicationLadders() throws Exception {
        assertResearchCosts("fission_engines", 500, 700, 950, 1250, 1600, 2000, 2450, 2950, 3500, 4100);
        assertResearchCosts("fusion_engines", 500, 900, 1450, 2200, 3200, 4500, 6100, 8100, 10500, 13500);
        assertResearchCosts("mpd_ion_drives", 600, 1200, 1800, 2400, 3000, 3600, 4200, 4800, 5400, 6000);
        assertResearchCosts("antimatter_engines", 5000, 10000, 15000, 20000, 25000, 30000, 35000, 40000, 45000, 50000);
    }

    private void assertResearchCosts(String applicationId, double... expected) throws Exception {
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(item -> item.id().equals(applicationId)).findFirst().orElseThrow();
        assertEquals(expected.length, application.development().generations().size());
        for (int index = 0; index < expected.length; index++)
            assertEquals(expected[index], application.development().generation(index + 1).researchPoints(), 1e-9);
    }

    private void assertChemicalEngineGrades(String applicationId, String baseModuleId, double massKg,
                                            double thrustN, double exhaustVelocityMps) throws Exception {
        var materials = DataModelLoader.loadMaterials();
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(item -> item.id().equals(applicationId)).findFirst().orElseThrow();
        assertEquals(10, application.development().generations().size());
        for (int grade = 1; grade <= 10; grade++) {
            String suffix = grade == 1 ? "" : "_l" + grade;
            String moduleId = baseModuleId + suffix;
            String electronicsId = grade == 1 ? "electronics" : "electronics_l" + grade;
            var generation = application.development().generation(grade);
            var module = ShipApplicationProduction.technologyModule(moduleId);
            assertNotNull(module);
            assertEquals(grade, module.manufacturingGrade());
            assertEquals(massKg, module.dryMassKg(), 1e-9);
            assertEquals(thrustN, module.thrustOutputN(), 1e-9);
            assertEquals(grade - 1, generation.equipment().getFirst().minimumLevel());
            assertEquals(massKg, application.shipComponentMaterialsKg().get(moduleId).values()
                    .stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
            assertEquals(massKg, generation.recipe().outputsKg().get(moduleId), 1e-9);
            assertTrue(generation.recipe().inputsKg().containsKey(electronicsId));
            String computerId = computerInputId(generation.recipe().inputsKg());
            assertTrue(generation.recipe().inputsKg().get(computerId) > 0);
            assertTrue(MaterialGradePolicy.minimumGrade(computerId, materials) <= grade);
            assertEquals(grade, MaterialGradePolicy.minimumGrade(moduleId, materials));
            assertEquals(exhaustVelocityMps, PropulsionCatalog.drive(moduleId).exhaustVelocityMps(), 1e-9);
            assertTrue(PropulsionCatalog.availableMainDriveIds().contains(moduleId));
        }
    }

    private String computerInputId(java.util.Map<String, Double> inputsKg) {
        var ids = inputsKg.keySet().stream().filter(id -> id.equals("electronic_computers")
                || id.startsWith("electronic_computers_l")).toList();
        assertEquals(1, ids.size());
        return ids.getFirst();
    }
}
