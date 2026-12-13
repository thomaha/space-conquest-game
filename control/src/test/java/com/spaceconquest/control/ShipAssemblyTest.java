package com.spaceconquest.control;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class ShipAssemblyTest {
    @TempDir Path directory;
    private GameState world() throws Exception {
        var known = new ArrayList<String>();
        var levels = new HashMap<String, Integer>();
        for (var technology : DataModelLoader.loadTechnologies()) {
            known.add(technology.id());
            addMaximumLevel(levels, technology.id(), technology.development());
            technology.applications().forEach(app -> {
                known.add(app.id()); addMaximumLevel(levels, app.id(), app.development());
            });
        }
        return new SensorModuleTest().world(known).toBuilder()
                .developmentKnowledge(new com.spaceconquest.engine.technology.DevelopmentKnowledge(Map.of("owner", levels)))
                .build();
    }
    private static void addMaximumLevel(Map<String, Integer> levels, String id,
            com.spaceconquest.engine.technology.DevelopmentDefinition development) {
        if (development != null && !development.generations().isEmpty())
            levels.put(id, development.generations().stream().mapToInt(generation -> generation.level()).max().orElse(1));
    }
    private List<String> modules() {
        var modules = new ArrayList<>(ShipComponentCatalog.workbenchModules("mod_chemical_rocket", false));
        modules.add(ShipComponentCatalog.BATTERY_ID); modules.add(CombatModuleCatalog.GUN); return modules;
    }
    private ShipDesign design(GameState state, String id, List<String> modules, List<String> identities) {
        var evaluated = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification(id, id, "owner", ShipRole.COMBAT_SHIP,
                HullTechnology.baselineStructuralMaterialId(), modules,
                ArmorRating.defaultMaterialId(), .5, 30, identities));
        assertTrue(evaluated.valid(), evaluated.errors().toString()); return evaluated.design();
    }
    private int moduleIndex(ShipDesign design, String blueprintModuleId) {
        for (int index = 0; index < design.equippedModuleIds().size(); index++)
            if (blueprintModuleId.equals(ShipApplicationProduction.blueprintModuleId(design.equippedModuleIds().get(index)))) return index;
        return -1;
    }
    @Test void rocketEngineFactoryOutputBecomesTheLocalShipyardComponentReceipt() throws Exception {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("rocket_engines");
        assertNotNull(recipe);
        assertEquals(Map.of("mod_chemical_rocket", 4000.0, "copper_scrap", 78.9473684211,
                "inconel_scrap", 52.6315789474, "austenitic_stainless_scrap", 39.4736842105,
                "aluminum_scrap", 26.3157894737), recipe.outputsKg());
        assertEquals(Map.of("refined_copper", 1578.9473684211, "inconel_alloy", 1052.6315789474,
                "austenitic_stainless_steel", 789.4736842105, "refined_aluminum", 526.3157894737,
                "electronics", 200.0, "electronic_computers", 50.0), recipe.inputsKg());
        assertEquals(1, com.spaceconquest.engine.technology.DevelopmentKnowledge.definition("rocket_engines")
                .generation(1).productRequirements().get("electronic_computers"));
        var engineMaterial = DataModelLoader.loadMaterials().stream()
                .filter(material -> "mod_chemical_rocket".equals(material.id())).findFirst().orElseThrow();
        assertEquals(39.2625, engineMaterial.composition().get("Cu"), 1e-6);
        assertEquals(16.875, engineMaterial.composition().get("Ni"), 1e-6);

        var module = ShipComponentCatalog.module("mod_chemical_rocket");
        var specification = new ShipDesignSpecification("rocket-factory-output", "Rocket factory output", "owner",
                ShipRole.COMBAT_SHIP, "steel", List.of(module.id()), "steel", 0.5, 10, List.of("engine-mount"));
        var frame = new ShipHullFrame("test-frame", "Test frame", 10, "steel", 1000, 100);
        var assembly = ShipBlueprintAssembly.capture(world(), specification, frame, 1500, List.of(module));
        assertEquals(Map.of("mod_chemical_rocket", 4000.0),
                assembly.installations().getFirst().production().materialsKg());
    }
    @Test void rocketTankFactoryOutputBecomesTheLocalShipyardComponentReceipt() throws Exception {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("rocket_propellant_tanks");
        assertNotNull(recipe);
        assertEquals(Map.of("rp1_lox_tank_equipment_l1", 1400.0, "aluminum_scrap", 58.94736842,
                "steel_scrap", 14.73684211), recipe.outputsKg());
        assertEquals(Map.of("refined_aluminum", 1178.94736842, "steel", 294.73684211), recipe.inputsKg());
        assertEquals(recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        var module = ShipComponentCatalog.module(PropulsionCatalog.FUEL_TANK_MODULE_ID);
        assertEquals(15_000, module.operationalStats().get("fuelCapacityKg"), 1e-9);
        assertEquals("rocket_propellant_tanks", ShipApplicationProduction.applicationId(module.id()));
        var tankCapability = ShipApplicationProduction.tankCapability(module.id());
        assertTrue(tankCapability.accepts("rp1_kerosene"));
        assertTrue(tankCapability.accepts("liquid_oxygen"));
        assertFalse(tankCapability.accepts("liquid_methane"));
        assertTrue(PropulsionCatalog.validConfiguration(List.of("mod_chemical_rocket", module.id()), 15_000));
        assertFalse(PropulsionCatalog.validConfiguration(List.of("mod_chemical_rocket"), 15_000));
        var specification = new ShipDesignSpecification("tank-factory-output", "Tank factory output", "owner",
                ShipRole.COMBAT_SHIP, "steel", List.of(module.id()), "steel", 0.5, 10, List.of("tank-mount"));
        var frame = new ShipHullFrame("test-frame", "Test frame", 10, "steel", 1000, 100);
        var assembly = ShipBlueprintAssembly.capture(world(), specification, frame, 1500, List.of(module));
        assertEquals(Map.of("rp1_lox_tank_equipment_l1", 1400.0, "formed_ship_structure", 600.0),
                assembly.installations().getFirst().production().materialsKg());
    }
    @Test void shipMiningArrayFactoryProducesEquipmentForShipyardInstallation() throws Exception {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("ship_mining_arrays");
        assertNotNull(recipe);
        assertEquals(Map.of("ship_mining_equipment", 1000.0), recipe.outputsKg());
        assertEquals(recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        var module = ShipMiningModuleCatalog.module("mod_ship_mining_array");
        assertNotNull(module);
        assertEquals(Map.of("ship_mining_equipment", 1000.0, "formed_ship_structure", 1000.0), module.materialCostsKg());
        assertEquals("ship_component_fabrication_line_l0", recipe.work().equipment().id());
        var state = world();
        var specification = new ShipDesignSpecification("mining-array-output", "Mining array output", "owner",
                ShipRole.MINING_SHIP, HullTechnology.baselineStructuralMaterialId(), List.of(module.id()),
                ArmorRating.defaultMaterialId(), .5, 10, List.of("mining-array-mount"));
        var frame = new ShipHullFrame("mining-array-test-frame", "Mining array test frame", 10,
                HullTechnology.baselineStructuralMaterialId(), 1000, 100);
        var assembly = ShipBlueprintAssembly.capture(state, specification, frame, 3000, List.of(module));
        assertEquals(module.materialCostsKg(),
                assembly.installations().getFirst().production().materialsKg());
    }
    @Test void solarArrayAssemblyConsumesFactoryPanelsAndMountEquipment() {
        var panelRecipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("solar_panel_manufacturing");
        assertNotNull(panelRecipe);
        assertEquals(2000, panelRecipe.outputsKg().get("photovoltaic_panel_stock"), 1e-9);
        var mountRecipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("ship_solar_array_assembly");
        assertNotNull(mountRecipe);
        assertEquals(Map.of("solar_array_mount_equipment_l1", 500.0), mountRecipe.outputsKg());
        assertFalse(mountRecipe.inputsKg().containsKey("photovoltaic_panel_stock"));
        assertEquals(500, mountRecipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        var module = com.spaceconquest.engine.ship.ShipApplicationProduction.technologyModule("mod_solar_array_l3");
        assertNotNull(module);
        assertEquals(2500, module.dryMassKg(), 1e-9);
        assertEquals(Map.of("photovoltaic_panel_stock_l3", 2000.0, "solar_array_mount_equipment_l3", 500.0),
                module.materialCostsKg());
    }
    @Test void laserFactoryProducesGradedCannonEquipmentForShipyardInstallation() {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("laser_weapons");
        assertNotNull(recipe);
        assertEquals(Map.of("laser_cannon_l1", 500.0), recipe.outputsKg());
        assertEquals(40, recipe.inputsKg().get("electronics"), 1e-9);
        assertFalse(recipe.inputsKg().keySet().stream().anyMatch(id -> id.startsWith("electronic_computers")));
        assertEquals(500, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        var laser = com.spaceconquest.engine.ship.CombatModuleCatalog.module("mod_ship_laser_l3");
        assertNotNull(laser);
        assertEquals(3, laser.manufacturingGrade());
        assertEquals(Map.of("laser_cannon_l3", 500.0, "formed_ship_structure_l3", 500.0),
                laser.materialCostsKg());
        var gradeTen = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition("laser_weapons").generation(10);
        assertEquals(10, gradeTen.productRequirements().get("electronics"));
        assertFalse(gradeTen.productRequirements().containsKey("electronic_computers"));
        assertEquals(40, gradeTen.recipe().inputsKg().get("electronics_l10"), 1e-9);
        assertFalse(gradeTen.recipe().inputsKg().containsKey("electronic_computers_l10"));
    }
    @Test void kineticCannonFactoryProducesGradedEquipmentForShipyardInstallation() {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("ship_cannons");
        assertNotNull(recipe);
        assertEquals(Map.of("kinetic_cannon_l1", 300.0), recipe.outputsKg());
        assertEquals(Map.of("steel", 90.0, "electronics", 10.0, "formed_ship_structure", 200.0), recipe.inputsKg());
        assertFalse(recipe.inputsKg().keySet().stream().anyMatch(id -> id.startsWith("electronic_computers")));
        assertEquals(300, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        var cannon = com.spaceconquest.engine.ship.CombatModuleCatalog.module("mod_ship_gun_l3");
        assertNotNull(cannon);
        assertEquals(3, cannon.manufacturingGrade());
        assertEquals(Map.of("kinetic_cannon_l3", 300.0, "formed_ship_structure_l3", 200.0),
                cannon.materialCostsKg());
        var gradeTen = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition("ship_cannons").generation(10);
        assertEquals(10, gradeTen.productRequirements().get("electronics"));
        assertFalse(gradeTen.productRequirements().containsKey("electronic_computers"));
    }
    @Test void guidedMissileLauncherFactoryProducesGradedEquipmentForShipyardInstallation() {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("guided_missile_weapons");
        assertNotNull(recipe);
        assertEquals(Map.of("guided_missile_launcher_equipment_l1", 700.0), recipe.outputsKg());
        assertEquals(700, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        assertEquals(46.6666669, recipe.inputsKg().get("electronic_computers"), 1e-6);
        assertEquals(93.3333331, recipe.inputsKg().get("electronics"), 1e-6);
        var launcher = com.spaceconquest.engine.ship.CombatModuleCatalog.module("mod_ship_guided_missile_launcher_l3");
        assertNotNull(launcher);
        assertEquals(3, launcher.manufacturingGrade());
        assertEquals(1, launcher.operationalStats().get("requiresLiveGuidance"));
        assertEquals(1, launcher.operationalStats().get("projectileHasElectronics"));
        assertEquals(Map.of("guided_missile_launcher_equipment_l3", 700.0, "formed_ship_structure_l3", 300.0),
                launcher.materialCostsKg());
    }
    @Test void torpedoLauncherFactoryProducesGradedEquipmentForShipyardInstallation() {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("torpedo_weapons");
        assertNotNull(recipe);
        assertEquals(Map.of("torpedo_launcher_equipment_l1", 1120.0), recipe.outputsKg());
        assertEquals(1120, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        assertEquals(84, recipe.inputsKg().get("electronic_computers"), 1e-6);
        assertEquals(168, recipe.inputsKg().get("electronics"), 1e-6);
        var launcher = com.spaceconquest.engine.ship.CombatModuleCatalog.module("mod_ship_torpedo_launcher_l3");
        assertNotNull(launcher);
        assertEquals(3, launcher.manufacturingGrade());
        assertEquals(1, launcher.operationalStats().get("requiresLiveGuidance"));
        assertEquals(1, launcher.operationalStats().get("projectileHasElectronics"));
        assertEquals(Map.of("torpedo_launcher_equipment_l3", 1120.0, "formed_ship_structure_l3", 480.0),
                launcher.materialCostsKg());
    }
    @Test void massDriverFactoriesProduceGradedEquipmentForShipAndPointDefenseMounts() {
        var massDriverRecipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("mass_drivers");
        assertNotNull(massDriverRecipe);
        assertEquals(Map.of("mass_driver_equipment_l1", 1400.0), massDriverRecipe.outputsKg());
        assertEquals(1400, massDriverRecipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        assertFalse(massDriverRecipe.inputsKg().containsKey("electronic_computers"));
        assertEquals(210, massDriverRecipe.inputsKg().get("electronics"));
        var massDriverGradeTen = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition("mass_drivers").generation(10);
        assertEquals(10, massDriverGradeTen.productRequirements().get("electronics"));
        assertFalse(massDriverGradeTen.productRequirements().containsKey("electronic_computers"));
        var massDriver = com.spaceconquest.engine.ship.CombatModuleCatalog.module("mod_ship_mass_driver_l3");
        assertNotNull(massDriver);
        assertEquals(3, massDriver.manufacturingGrade());
        assertEquals(Map.of("mass_driver_equipment_l3", 1400.0, "formed_ship_structure_l3", 600.0),
                massDriver.materialCostsKg());

        var pointDefenseRecipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("pd_mass_drivers");
        assertNotNull(pointDefenseRecipe);
        assertEquals(Map.of("kinetic_point_defense_equipment_l1", 350.0), pointDefenseRecipe.outputsKg());
        assertEquals(350, pointDefenseRecipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        var pointDefense = com.spaceconquest.engine.ship.CombatModuleCatalog.module("mod_ship_kinetic_point_defense_l3");
        assertNotNull(pointDefense);
        assertEquals(3, pointDefense.manufacturingGrade());
        assertEquals(Map.of("kinetic_point_defense_equipment_l3", 350.0, "formed_ship_structure_l3", 150.0),
                pointDefense.materialCostsKg());
    }
    @Test void pointDefenseFactoriesRetainComputersForAutonomousInterception() {
        assertPointDefenseComputerInputs("pd_mass_drivers", 14, 28);
        assertPointDefenseComputerInputs("pd_ion_beams", 35, 70);
        assertPointDefenseComputerInputs("pd_lasers", 3, 9);
    }

    private static void assertPointDefenseComputerInputs(String applicationId, double computerKg, double electronicsKg) {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(applicationId);
        assertNotNull(recipe);
        assertEquals(computerKg, recipe.inputsKg().get("electronic_computers"), 1e-6);
        assertEquals(electronicsKg, recipe.inputsKg().get("electronics"), 1e-6);
        assertEquals(10, com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(applicationId)
                .generation(10).productRequirements().get("electronic_computers"));
    }
    @Test void combatFactoriesProduceGradedEquipmentForAssembly() {
        assertGradedCombatEquipment("pd_lasers", "mod_ship_laser_point_defense", "laser_point_defense_equipment", 300, 200);
        assertGradedCombatEquipment("particle_beams", "mod_ship_particle_beam", "particle_beam_equipment", 1260, 540);
        assertGradedCombatEquipment("ion_weapons", "mod_ship_ion_weapon", "ion_weapon_equipment", 840, 360);
        assertGradedCombatEquipment("pd_ion_beams", "mod_ship_ion_point_defense", "ion_point_defense_equipment", 525, 225);
        assertGradedCombatEquipment("shields", "mod_ship_shield", "shield_generator_equipment", 750, 250);
        assertGradedCombatEquipment("military_hangar", "mod_military_hangar", "military_hangar_equipment", 7000, 3000);
    }

    @Test void particleBeamComputerRequirementMatchesItsLocalTrackingCapability() {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("particle_beams");
        assertNotNull(recipe);
        assertEquals(84, recipe.inputsKg().get("electronic_computers"), 1e-6);
        assertEquals(168, recipe.inputsKg().get("electronics"), 1e-6);
        var beam = com.spaceconquest.engine.ship.CombatModuleCatalog.module("mod_ship_particle_beam");
        assertEquals(1, beam.operationalStats().get("accuracy"));
        assertEquals(0, beam.operationalStats().get("targetAccelerationSensitivity"));
        var gradeTen = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition("particle_beams").generation(10);
        assertEquals(10, gradeTen.productRequirements().get("electronic_computers"));
        assertEquals(10, gradeTen.productRequirements().get("electronics"));
    }

    @Test void ionWeaponComputerRequirementMatchesItsEmitterControlCapability() {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("ion_weapons");
        assertNotNull(recipe);
        assertEquals(56, recipe.inputsKg().get("electronic_computers"), 1e-6);
        assertEquals(112, recipe.inputsKg().get("electronics"), 1e-6);
        assertEquals(224, recipe.inputsKg().get("radiation_hardened_semiconductors"), 1e-6);
        var gradeTen = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition("ion_weapons").generation(10);
        assertEquals(10, gradeTen.productRequirements().get("electronic_computers"));
        assertEquals(10, gradeTen.productRequirements().get("electronics"));
    }

    @Test void shieldComputerRequirementMatchesDynamicFieldControl() {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("shields");
        assertNotNull(recipe);
        assertEquals(25, recipe.inputsKg().get("electronic_computers"), 1e-6);
        assertEquals(75, recipe.inputsKg().get("electronics"), 1e-6);
        var gradeTen = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition("shields").generation(10);
        assertEquals(10, gradeTen.productRequirements().get("electronic_computers"));
        assertEquals(10, gradeTen.productRequirements().get("electronics"));
    }

    @Test void sensorAndTargetingFactoriesProduceGradedEquipmentForAssembly() {
        assertGradedShipEquipment("civilian_sensor_arrays", "mod_basic_sensors", "civilian_sensor_equipment", 140, 60);
        assertGradedShipEquipment("scanners", "mod_advanced_sensors", "advanced_sensor_equipment", 350, 150);
        assertGradedShipEquipment("ship_targeting_systems", "mod_ship_targeting_system", "targeting_system_equipment", 700, 300);
    }

    @Test void sensorAndFireControlComputerInputsMatchTheirProcessingRoles() {
        assertSensorComputerInputs("civilian_sensor_arrays", 3.5, 14);
        assertSensorComputerInputs("scanners", 14, 21);
        assertSensorComputerInputs("ship_targeting_systems", 175, 175);
    }

    @Test void debrisSalvageProductRequiresItsDefinedControlEquipmentGrades() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> candidate.id().equals("space_debris_salvage")).findFirst().orElseThrow();
        var generation = application.development().generation(1);
        assertEquals(2, generation.productRequirements().get("electronics"));
        assertEquals(2, generation.productRequirements().get("electronic_computers"));
        assertEquals(100, generation.recipe().inputsKg().get("electronics_l2"), 1e-6);
        assertEquals(50, generation.recipe().inputsKg().get("electronic_computers_l2"), 1e-6);
    }

    @Test void oneShotOrbitalConstructorProductRequiresItsBasicControlEquipment() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> candidate.id().equals("orbital_station_assembly")).findFirst().orElseThrow();
        var generation = application.development().generation(1);
        assertEquals(1, generation.productRequirements().get("electronics"));
        assertEquals(1, generation.productRequirements().get("electronic_computers"));
        assertEquals(200, generation.recipe().inputsKg().get("electronics"), 1e-6);
        assertEquals(100, generation.recipe().inputsKg().get("electronic_computers"), 1e-6);
    }

    @Test void shipHardwareProductGateCanExceedItsOwnGenerationAndAcceptHigherSupportGrades() {
        var insufficient = GameState.builder().developmentKnowledge(com.spaceconquest.engine.technology.DevelopmentKnowledge.empty()
                .learn("owner", "electronics", 2).learn("owner", "electronic_computers", 2)).build();
        var sufficient = GameState.builder().developmentKnowledge(com.spaceconquest.engine.technology.DevelopmentKnowledge.empty()
                .learn("owner", "electronics", 4).learn("owner", "electronic_computers", 2)).build();

        assertFalse(ShipApplicationProduction.requirementsMet(insufficient, "owner", "fission_reactors"));
        assertTrue(ShipApplicationProduction.requirementsMet(sufficient, "owner", "fission_reactors"));
    }

    private static void assertSensorComputerInputs(String applicationId, double computerKg, double electronicsKg) {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(applicationId);
        assertNotNull(recipe);
        assertEquals(computerKg, recipe.inputsKg().get("electronic_computers"), 1e-6);
        assertEquals(electronicsKg, recipe.inputsKg().get("electronics"), 1e-6);
        var gradeTen = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(applicationId).generation(10);
        assertEquals(10, gradeTen.productRequirements().get("electronic_computers"));
        assertEquals(10, gradeTen.productRequirements().get("electronics"));
    }

    @Test void batteryFactoryProducesGradedPackEquipmentForAssembly() {
        assertGradedShipEquipment("batteries", "mod_ship_battery", "ship_battery_pack_equipment", 2450, 1050);
    }

    @Test void fissionReactorFactoryProducesEquipmentForAssembly() {
        assertGradedShipEquipment("fission_reactors", "mod_fission_reactor", "fission_reactor_equipment", 2100, 900);
        var generation = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition("fission_reactors")
                .generation(10);
        assertNotNull(generation);
        assertEquals(10, generation.productRequirements().get("electronics"));
        assertEquals(10, generation.productRequirements().get("electronic_computers"));
        assertEquals(Map.of("fission_reactor_equipment_l10", 2100.0), generation.recipe().outputsKg());
        assertEquals(2100, generation.recipe().inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
    }

    @Test void propellantTankFactoriesProduceEquipmentForAssembly() {
        assertTankEquipment("rocket_propellant_tanks", "mod_propellant_tank", "rp1_lox_tank_equipment", 1400, 600);
        assertTankEquipment("hydrolox_propellant_tanks", "mod_hydrolox_propellant_tank", "hydrolox_tank_equipment", 2450, 1050);
        assertTankEquipment("methalox_propellant_tanks", "mod_methalox_propellant_tank", "methalox_tank_equipment", 1750, 750);
    }

    @Test void crewedCapsuleAndUncrewedControlRemainDistinctIntegratedProducts() {
        var capsule = com.spaceconquest.engine.ship.ShipApplicationProduction
                .technologyModule("mod_crewed_command_capsule_l3");
        var uncrewed = com.spaceconquest.engine.ship.ShipApplicationProduction
                .technologyModule("mod_uncrewed_control_module_l3");
        assertNotNull(capsule);
        assertNotNull(uncrewed);
        assertEquals(3, capsule.manufacturingGrade());
        assertEquals(2220, capsule.dryMassKg(), 1e-9);
        assertEquals(1, capsule.operationalStats().get("pressurizedCrewCabin"), 1e-9);
        assertEquals(1, capsule.operationalStats().get("integratedLifeSupport"), 1e-9);
        assertEquals(1, capsule.operationalStats().get("crewInterface"), 1e-9);
        assertEquals(1, uncrewed.operationalStats().get("autonomousControl"), 1e-9);
        assertEquals(0, uncrewed.operationalStats().getOrDefault("pressurizedCrewCabin", 0.0), 1e-9);
        assertEquals(2220, capsule.materialCostsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
    }

    @Test void shipLifeSupportApplicationsRetainAtmosphereSpecificGradeLadders() throws Exception {
        var profiles = Map.of("ship_life_support_oxygen_production", "oxygen",
                "ship_life_support_vacuum_production", "vacuum",
                "ship_life_support_nitrogen_production", "nitrogen");
        for (var entry : profiles.entrySet()) {
            var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                    .filter(candidate -> candidate.id().equals(entry.getKey())).findFirst().orElseThrow();
            assertEquals(10, application.development().generations().size());
            var module = com.spaceconquest.engine.ship.ShipApplicationProduction
                    .technologyModule(application.shipModule().id() + "_l3");
            assertNotNull(module);
            assertEquals(3, module.manufacturingGrade());
            assertEquals(entry.getValue(), module.lifeSupportAtmosphereProfileId());
            assertEquals(1000, module.materialCostsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
            assertEquals(100, module.materialCostsKg().get("electronic_computers"), 1e-6);
            for (var generation : application.development().generations()) {
                assertEquals(generation.level(), generation.productRequirements().get("electronics"));
                assertEquals(1, generation.productRequirements().get("electronic_computers"));
                assertEquals(100, generation.recipe().inputsKg().get("electronic_computers"), 1e-6);
                assertFalse(generation.recipe().inputsKg().keySet().stream()
                        .anyMatch(id -> id.matches("electronic_computers_l\\d+")));
            }
        }
    }

    private static void assertGradedCombatEquipment(String applicationId, String moduleId, String productId,
                                                    double equipmentKg, double structureKg) {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(applicationId);
        assertNotNull(recipe);
        assertEquals(Map.of(productId + "_l1", equipmentKg), recipe.outputsKg());
        assertEquals(equipmentKg, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        var module = com.spaceconquest.engine.ship.CombatModuleCatalog.module(moduleId + "_l3");
        assertNotNull(module);
        assertEquals(3, module.manufacturingGrade());
        assertEquals(Map.of(productId + "_l3", equipmentKg, "formed_ship_structure_l3", structureKg),
                module.materialCostsKg());
    }

    private static void assertGradedShipEquipment(String applicationId, String moduleId, String productId,
                                                  double equipmentKg, double structureKg) {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(applicationId);
        assertNotNull(recipe);
        assertEquals(Map.of(productId + "_l1", equipmentKg), recipe.outputsKg());
        assertEquals(equipmentKg, recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        var module = com.spaceconquest.engine.ship.ShipApplicationProduction.technologyModule(moduleId + "_l3");
        assertNotNull(module);
        assertEquals(3, module.manufacturingGrade());
        assertEquals(Map.of(productId + "_l3", equipmentKg, "formed_ship_structure_l3", structureKg),
                module.materialCostsKg());
    }

    private static void assertTankEquipment(String applicationId, String moduleId, String productId,
                                            double equipmentKg, double structureKg) {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(applicationId);
        assertNotNull(recipe);
        var application = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(applicationId);
        assertNotNull(application);
        for (var generation : application.generations()) {
            assertTrue(generation.researchRequirements().isEmpty());
            assertFalse(generation.constructionRequirements().containsKey("electronic_computers"));
            assertTrue(generation.productRequirements().isEmpty());
            assertFalse(generation.recipe().inputsKg().keySet().stream()
                    .anyMatch(id -> id.startsWith("electronics") || id.startsWith("electronic_computers")));
        }
        assertEquals(equipmentKg, recipe.outputsKg().get(productId + "_l1"), 1e-6);
        assertEquals(recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        var module = com.spaceconquest.engine.ship.ShipApplicationProduction.technologyModule(moduleId + "_l3");
        assertNotNull(module);
        assertEquals(3, module.manufacturingGrade());
        assertEquals(Map.of(productId + "_l3", equipmentKg, "formed_ship_structure_l3", structureKg),
                module.materialCostsKg());
    }
    @Test void pressurizedCargoHoldsAreFactoryProductsThatScaleByRepeatingTheModule() throws Exception {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("pressurized_cargo_holds");
        assertNotNull(recipe);
        assertEquals(Map.of("mod_cargo_vault", 4440.0), recipe.outputsKg());
        assertEquals(Map.of("formed_ship_structure", 3200.0, "steel", 900.0, "refined_copper", 40.0,
                "electronics", 200.0, "electronic_computers", 100.0), recipe.inputsKg());
        assertEquals(recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);

        var hold = ShipComponentCatalog.module("mod_cargo_vault");
        assertEquals(4440, hold.dryMassKg(), 1e-9);
        assertEquals(9000, hold.operationalStats().get("cargoCapacityKg"), 1e-9);
        assertEquals("pressurized_cargo_holds", ShipApplicationProduction.applicationId(hold.id()));
        assertTrue(ShipApplicationProduction.moduleIdsForApplication("pressurized_cargo_holds").contains(hold.id()));

        var state = world();
        var singleModules = modules();
        var single = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification("one-cargo-hold", "One cargo hold",
                "owner", ShipRole.CARGO_TRANSPORT, HullTechnology.baselineStructuralMaterialId(), singleModules,
                ArmorRating.defaultMaterialId(), .5, 50, List.of()));
        assertTrue(single.valid(), single.errors().toString());
        var doubleModules = new ArrayList<>(singleModules);
        doubleModules.add(hold.id());
        var doubled = ShipBlueprintFactory.evaluate(state, new ShipDesignSpecification("two-cargo-holds", "Two cargo holds",
                "owner", ShipRole.CARGO_TRANSPORT, HullTechnology.baselineStructuralMaterialId(), doubleModules,
                ArmorRating.defaultMaterialId(), .5, 50, List.of()));
        assertTrue(doubled.valid(), doubled.errors().toString());
        assertEquals(18_000, doubled.design().maxCargoMassKg(), 1e-9);
        assertEquals(9_000, doubled.design().maxCargoMassKg() - single.design().maxCargoMassKg(), 1e-9);
        assertEquals(hold.dryMassKg(), doubled.design().totalDryMassKg() - single.design().totalDryMassKg(), 1e-9);
        var holdReceipts = doubled.design().assembly().installations().stream()
                .filter(installation -> installation.hardware().id().equals(hold.id())).toList();
        assertEquals(2, holdReceipts.size());
        assertEquals(2, holdReceipts.stream().map(installation -> installation.production().materialsKg())
                .filter(receipt -> receipt.equals(Map.of("mod_cargo_vault", 4440.0))).count());
    }
    @Test void methaloxTankFactoryOutputIsPropellantSpecific() throws Exception {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("methalox_propellant_tanks");
        assertNotNull(recipe);
        assertEquals(Map.of("methalox_tank_equipment_l1", 1750.0,
                "austenitic_stainless_scrap", 92.10526316), recipe.outputsKg());
        assertEquals(Map.of("austenitic_stainless_steel", 1842.10526316), recipe.inputsKg());
        assertEquals(recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        var module = ShipComponentCatalog.module("mod_methalox_propellant_tank");
        assertEquals(2500, module.dryMassKg(), 1e-9);
        assertEquals(15_000, module.operationalStats().get("fuelCapacityKg"), 1e-9);
        var capability = ShipApplicationProduction.tankCapability(module.id());
        assertTrue(capability.accepts("liquid_methane"));
        assertTrue(capability.accepts("liquid_oxygen"));
        assertFalse(capability.accepts("rp1_kerosene"));
        assertTrue(PropulsionCatalog.validConfiguration(List.of("mod_methalox_rocket", module.id()), 15_000));
        assertFalse(PropulsionCatalog.validConfiguration(List.of("mod_methalox_rocket",
                PropulsionCatalog.FUEL_TANK_MODULE_ID), 15_000));
        var workbenchModules = ShipComponentCatalog.workbenchModules("mod_methalox_rocket", false);
        assertTrue(workbenchModules.contains(module.id()));
        assertFalse(workbenchModules.contains(PropulsionCatalog.FUEL_TANK_MODULE_ID));
        var specification = new ShipDesignSpecification("methalox-tank-output", "Methalox tank output", "owner",
                ShipRole.COMBAT_SHIP, "steel", List.of(module.id()), "steel", 0.5, 10, List.of("tank-mount"));
        var frame = new ShipHullFrame("test-frame", "Test frame", 10, "steel", 1000, 100);
        var assembly = ShipBlueprintAssembly.capture(world(), specification, frame, 1500, List.of(module));
        assertEquals(Map.of("methalox_tank_equipment_l1", 1750.0, "formed_ship_structure", 750.0),
                assembly.installations().getFirst().production().materialsKg());
    }
    @Test void shipComponentApplicationsShareAFabricationLineAndUseMetalworkingTools() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(application -> List.of("rocket_engines", "rocket_propellant_tanks", "methalox_propellant_tanks",
                                "hydrolox_propellant_tanks")
                        .contains(application.id())).toList();
        assertEquals(4, applications.size());
        for (var application : applications) {
            var recipe = application.productionRecipe();
            assertEquals("ship_component_fabrication_line_l0", recipe.work().equipment().id());
            var initialSize = application.development().generation(1).sizes().get(1);
            assertEquals(1, initialSize.equipment().size());
            assertEquals("metalworking", initialSize.equipment().getFirst().type());
        }
    }
    @Test void driveFactoryProductsBecomeShipyardReceiptsThroughApplicationData() throws Exception {
        var applicationIds = List.of("rocket_engines", "methalox_rocket_engines", "hydrolox_rocket_engines",
                "fission_engines", "fusion_engines", "mpd_ion_drives", "antimatter_engines");
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(application -> applicationIds.contains(application.id())).toList();
        assertEquals(applicationIds.size(), applications.size());
        var state = world();
        var frame = new ShipHullFrame("drive-test-frame", "Drive test frame", 10, "steel", 1000, 100);
        for (var application : applications) {
            var development = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(application.id());
            for (var generation : development.generations()) {
                int computerGrade = expectedDriveComputerGrade(generation.level());
                assertEquals(computerGrade, generation.productRequirements().get("electronic_computers"),
                        application.id() + " grade " + generation.level());
                String computerId = computerGrade == 1 ? "electronic_computers" : "electronic_computers_l" + computerGrade;
                assertTrue(generation.recipe().inputsKg().containsKey(computerId),
                        application.id() + " grade " + generation.level());
            }
            var module = PropulsionCatalog.module(application.shipDriveCapability().moduleId());
            assertNotNull(module, application.id());
            var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(application.id());
            assertNotNull(recipe, application.id());
            assertEquals(application.productionRecipe().outputsKg(), recipe.outputsKg(), application.id());
            assertEquals(Map.of(module.id(), module.dryMassKg()),
                    ShipApplicationProduction.finishedComponentProduct(application.id(), module.id()), application.id());
            var specification = new ShipDesignSpecification("drive-output-" + application.id(), application.name(),
                    "owner", ShipRole.COMBAT_SHIP, "steel", List.of(module.id()), "steel", 0.5, 10,
                    List.of("drive-mount"));
            var assembly = ShipBlueprintAssembly.capture(state, specification, frame, 1500, List.of(module));
            assertEquals(Map.of(module.id(), module.dryMassKg()),
                    assembly.installations().getFirst().production().materialsKg(), application.id());
        }
    }

    private static int expectedDriveComputerGrade(int generation) {
        if (generation <= 3) return 1;
        if (generation <= 6) return 2;
        if (generation <= 9) return 3;
        return 4;
    }
    @Test void hydroloxTankUsesSharedComponentFactoryAndHydrogenInsulationInputs() throws Exception {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("hydrolox_propellant_tanks");
        assertNotNull(recipe);
        assertEquals(Map.of("hydrolox_tank_equipment_l1", 2450.0, "aluminum_scrap", 106.84210526,
                "glass_cullet", 12.89473684, "polyethylene_scrap", 9.21052632), recipe.outputsKg());
        assertEquals(Map.of("refined_aluminum", 2136.84210526, "industrial_glass", 257.89473684,
                "polyethylene", 184.21052632), recipe.inputsKg());
        assertEquals(recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        var module = ShipComponentCatalog.module("mod_hydrolox_propellant_tank");
        assertEquals(3500, module.dryMassKg(), 1e-9);
        assertEquals(15_000, module.operationalStats().get("fuelCapacityKg"), 1e-9);
        var capability = ShipApplicationProduction.tankCapability(module.id());
        assertTrue(capability.accepts("liquid_hydrogen"));
        assertTrue(capability.accepts("liquid_oxygen"));
        assertFalse(capability.accepts("liquid_methane"));
        assertTrue(PropulsionCatalog.validConfiguration(List.of("mod_hydrolox_rocket", module.id()), 15_000));
        assertFalse(PropulsionCatalog.validConfiguration(List.of("mod_hydrolox_rocket",
                PropulsionCatalog.FUEL_TANK_MODULE_ID), 15_000));
        assertTrue(ShipComponentCatalog.workbenchModules("mod_hydrolox_rocket", false).contains(module.id()));
    }
    @Test void photovoltaicPanelsFeedShipArraysAndPlanetarySolarPlants() throws Exception {
        var panelRecipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("solar_panel_manufacturing");
        assertNotNull(panelRecipe);
        assertTrue(panelRecipe.outputsKg().containsKey("photovoltaic_panel_stock"));
        assertEquals(Map.of("industrial_glass", 1496.1261020572, "refined_aluminum", 277.8519903820,
                "polyethylene", 192.3590702645, "silicon", 71.0659898477, "refined_copper", 64.1196900882),
                panelRecipe.inputsKg());
        assertEquals(Map.of("photovoltaic_panel_stock", 2000.0, "glass_cullet", 74.8063051029,
                "aluminum_scrap", 13.8925995191, "polyethylene_scrap", 9.6179535132,
                "copper_scrap", 3.2059845044), panelRecipe.outputsKg());
        assertEquals(panelRecipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                panelRecipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        var arrayRecipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find("ship_solar_array_assembly");
        assertNotNull(arrayRecipe);
        assertEquals(Map.of("refined_aluminum", 150.0, "refined_copper", 85.0,
                "steel", 220.0, "electronics", 30.0, "electronic_computers", 15.0), arrayRecipe.inputsKg());
        assertEquals(Map.of("solar_array_mount_equipment_l1", 500.0), arrayRecipe.outputsKg());
        var array = ShipComponentCatalog.module(ShipComponentCatalog.SOLAR_ARRAY_ID);
        assertEquals(2500, array.dryMassKg(), 1e-9);
        assertEquals(Map.of("photovoltaic_panel_stock", 2000.0, "solar_array_mount_equipment_l1", 500.0),
                array.materialCostsKg());
        assertEquals(120, array.powerOutputKw(), 1e-9);
        assertEquals("ship_solar_array_assembly", ShipApplicationProduction.applicationId(array.id()));
        var planetarySolar = com.spaceconquest.engine.industry.PowerPlantCatalog.find("solar_power");
        assertNotNull(planetarySolar);
        assertEquals(100_000, planetarySolar.constructionMaterialsKg().get("photovoltaic_panel_stock"), 1e-9);
        assertEquals(10, planetarySolar.constructionMaterialsKg().get("silicon"), 1e-9);
        var specification = new ShipDesignSpecification("solar-array-output", "Solar array output", "owner",
                ShipRole.EXPLORER, "steel", List.of(array.id()), "steel", 0.5, 10, List.of("array-mount"));
        var frame = new ShipHullFrame("test-frame", "Test frame", 10, "steel", 1000, 100);
        var assembly = ShipBlueprintAssembly.capture(world(), specification, frame, 1500, List.of(array));
        assertEquals(Map.of("photovoltaic_panel_stock", 2000.0, "solar_array_mount_equipment_l1", 500.0),
                assembly.installations().getFirst().production().materialsKg());
    }
    @Test void repeatedComponentsKeepIndividualDamageAfterExplicitReordering() throws Exception {
        var state = world(); var source = design(state, "old", modules(), List.of());
        var ids = new ArrayList<>(source.assembly().identities()); var types = new ArrayList<>(source.equippedModuleIds());
        assertEquals(ids.size(), new HashSet<>(ids).size()); Collections.reverse(ids); Collections.reverse(types);
        var revised = design(state, "reordered", types, ids);
        int firstBattery = source.equippedModuleIds().indexOf(ShipComponentCatalog.BATTERY_ID);
        int secondBattery = source.equippedModuleIds().lastIndexOf(ShipComponentCatalog.BATTERY_ID);
        var damage = new ShipModuleDamage(Map.of(firstBattery, 90.0, secondBattery, 40.0));
        var remapped = damage.remap(source, revised);
        assertEquals(90, remapped.damageByMount().get(ids.indexOf(source.assembly().identities().get(firstBattery))));
        assertEquals(40, remapped.damageByMount().get(ids.indexOf(source.assembly().identities().get(secondBattery))));
        assertEquals(source.assembly().frame(), revised.assembly().frame()); assertEquals(source.assembly().armor(), revised.assembly().armor());
        var sourceTotal = source.assembly().total(); var revisedTotal = revised.assembly().total();
        assertEquals(sourceTotal.materialsKg(), revisedTotal.materialsKg());
        assertEquals(sourceTotal.workHours(), revisedTotal.workHours(), 1e-9);
    }
    @Test void weaponSwapRetainsStructureAndArmorReceiptsAndDoesNotHealUnchangedEquipment() throws Exception {
        var state = world(); var source = design(state, "old", modules(), List.of());
        var types = new ArrayList<>(source.equippedModuleIds()); int gun = types.indexOf(CombatModuleCatalog.GUN); types.set(gun, CombatModuleCatalog.LASER);
        var revised = design(state, "new", types, source.assembly().identities());
        assertEquals(source.assembly().frame(), revised.assembly().frame()); assertEquals(source.assembly().armor(), revised.assembly().armor());
        var laser = revised.assembly().installations().get(gun);
        assertEquals(CombatModuleCatalog.module(CombatModuleCatalog.LASER).materialCostsKg(),
                laser.production().materialsKg());
        int battery = types.indexOf(ShipComponentCatalog.BATTERY_ID);
        var damage = new ShipModuleDamage(Map.of(gun, 100.0, battery, 75.0)).remap(source, revised);
        assertEquals(1, damage.condition(gun)); assertEquals(.25, damage.condition(battery));
        assertEquals(source.assembly().installations().get(battery).id(), revised.assembly().installations().get(battery).id());
    }
    @Test void researchPathLeavesFinishedComponentReceiptAndOldEstimateFrozen() throws Exception {
        var state = world(); var old = design(state, "old", modules(), List.of()); state = state.withShipDesigns(List.of(old));
        var initialBill = ShipConstructionRequirements.estimate(old);
        String application = CombatModuleCatalog.application(CombatModuleCatalog.GUN).id();
        var researched = new SelectOptimizationPathCommand("owner", application, "PATH_B").apply(state);
        var revised = design(researched, "new", old.equippedModuleIds(), old.assembly().identities());
        assertEquals(initialBill, ShipConstructionRequirements.estimate(researched.shipDesigns().getFirst()));
        assertEquals(old.assembly().frame(), revised.assembly().frame()); assertEquals(old.assembly().armor(), revised.assembly().armor());
        int gun = old.equippedModuleIds().indexOf(CombatModuleCatalog.GUN);
        var oldReceipt = old.assembly().installations().get(gun).production(); var newReceipt = revised.assembly().installations().get(gun).production();
        assertEquals(oldReceipt, newReceipt);
        int battery = old.equippedModuleIds().indexOf(ShipComponentCatalog.BATTERY_ID);
        var retainedDamage = new ShipModuleDamage(Map.of(gun, 90.0, battery, 60.0)).remap(old, revised);
        assertEquals(.1, retainedDamage.condition(gun), 1e-9); assertEquals(.4, retainedDamage.condition(battery), 1e-9);
        var oldTotal = old.assembly().total(); var newTotal = revised.assembly().total();
        for (String material : oldTotal.materialsKg().keySet()) assertEquals(newReceipt.materialsKg().getOrDefault(material, 0.0) - oldReceipt.materialsKg().getOrDefault(material, 0.0),
                newTotal.materialsKg().getOrDefault(material, 0.0) - oldTotal.materialsKg().get(material), 1e-6);
    }
    @Test void capturedLegacyWeaponReceiptIsUsedInsteadOfTheLiveCatalogReceipt() throws Exception {
        var source = design(world(), "source", modules(), List.of()); var gun = CombatModuleCatalog.module(CombatModuleCatalog.GUN);
        var materials = new HashMap<>(gun.materialCostsKg()); materials.merge("refined_copper", 37.0, Double::sum);
        var captured = new ShipModule(gun.id(), gun.name(), gun.slotSize(), gun.slotCost(), gun.dryMassKg(), gun.powerDrawKw(), gun.powerOutputKw(),
                gun.thrustOutputN(), gun.complexityLevel(), materials, gun.operationalStats(), gun.ammunitionId());
        var baseline = legacy(source, Map.of(gun.id(), gun)); var changed = legacy(source, Map.of(gun.id(), captured));
        assertEquals(37, ShipConstructionRequirements.estimate(changed).materialsKg().get("refined_copper")
                - ShipConstructionRequirements.estimate(baseline).materialsKg().get("refined_copper"), 1e-6);
    }
    private ShipDesign legacy(ShipDesign source, Map<String, ShipModule> captured) {
        return new ShipDesign(source.id(), source.name(), source.ownerEntityId(), source.role(), source.hullMaterialId(), source.equippedModuleIds(),
                source.armorMaterialId(), source.armorThicknessCm(), source.totalDryMassKg(), source.maxCargoMassKg(), source.fuelCapacityKg(), source.powerBalanceKw(),
                source.calculatedStructuralIntegrity(), source.minLaunchThrustRequiredN(), source.totalThrustN(), source.isValidForLaunch(), false,
                source.manufacturingProfile(), source.powerProfile(), source.sensorProfile(), captured);
    }
    @Test void partialPaidBuildAndItsCapturedReceiptsSurviveDiskReload() throws Exception {
        var state = world(); var blueprint = design(state, "build", modules(), List.of()); var yard = state.orbitalStations().getFirst();
        var module = yard.modules().getFirst().withPayroll(ShipyardWorkCapacity.requiredWorkers(yard.modules().getFirst()), 0);
        yard = new OrbitalStation(yard.id(), yard.name(), yard.systemId(), yard.planetOrbitId(), yard.ownerEntityId(), yard.ownershipType(), yard.totalSlots(), List.of(module),
                Map.of(), 100, 0, 0, 0, 100, 100, "steel", 0, true);
        var resolution = ShipBlueprintFactory.resolveForConstruction(state, blueprint, "preview-built-equipment");
        assertTrue(resolution.valid(), resolution.errors().toString());
        var stock = new HashMap<String, MarketOrder>(); var bill = ShipConstructionRequirements.estimate(resolution.design());
        bill.materialsKg().forEach((id, kg) -> stock.put(id, new MarketOrder(id, kg * 2, 0, 1, 0)));
        state = state.toBuilder().shipDesigns(List.of(blueprint)).orbitalStations(List.of(yard)).commercialHubs(List.of(new CommercialHub("hub", "yard", 0, 10000000, 10000000, 10, stock))).build();
        var command = new QueueShipBuildCommand("owner", "build", "sol"); assertTrue(command.validate(state)); var queued = command.apply(state);
        assertEquals(bill.materialsKg(), queued.shipConstructionOrders().getFirst().requiredMaterialsKg());
        var realized = queued.shipDesigns().stream().filter(design -> queued.shipConstructionOrders().getFirst().designId().equals(design.id())).findFirst().orElseThrow();
        var partial = new ShipConstructionProcessor().process(queued); assertFalse(partial.shipConstructionOrders().isEmpty());
        assertTrue(partial.shipConstructionOrders().getFirst().accumulatedWorkHours() > 0); assertTrue(partial.empires().getFirst().treasuryCredits() < state.empires().getFirst().treasuryCredits());
        var file = directory.resolve("assembly.scsave").toFile(); var saves = new SaveGameManager(directory); saves.save(file, partial, 1, GameClock.START_TIME.toString());
        var restored = saves.load(file).toGameState(0, partial.status());
        assertEquals(realized.assembly(), restored.shipDesigns().stream().filter(design -> realized.id().equals(design.id())).findFirst().orElseThrow().assembly());
        assertEquals(partial.shipConstructionOrders(), restored.shipConstructionOrders());
        var complete = restored;
        for (int day = 1; day < 30 && !complete.shipConstructionOrders().isEmpty(); day++) complete = new ShipConstructionProcessor().process(complete.withTurn(day));
        assertTrue(complete.shipConstructionOrders().isEmpty()); assertEquals(realized.id(), complete.fleets().getFirst().ships().getFirst().designId());
        assertEquals(realized.assembly(), complete.shipDesigns().stream().filter(design -> realized.id().equals(design.id())).findFirst().orElseThrow().assembly());
    }

    @Test void shipBuildWaitsForFinishedEngineStockThenContinuesAfterDelivery() throws Exception {
        var state = world(); var blueprint = design(state, "engine-stock-build", modules(), List.of());
        var yard = state.orbitalStations().getFirst();
        var staffed = yard.modules().getFirst().withPayroll(ShipyardWorkCapacity.requiredWorkers(yard.modules().getFirst()), 0);
        yard = new OrbitalStation(yard.id(), yard.name(), yard.systemId(), yard.planetOrbitId(), yard.ownerEntityId(),
                yard.ownershipType(), yard.totalSlots(), List.of(staffed), Map.of(), 100, 0, 0, 0, 100, 100,
                "steel", 0, true);
        state = state.toBuilder().shipDesigns(List.of(blueprint)).orbitalStations(List.of(yard)).build();
        var evaluation = ShipBlueprintFactory.resolveForConstruction(state, blueprint, "built_equipment_stock_test");
        assertTrue(evaluation.valid(), evaluation.errors().toString());
        var realized = evaluation.design();
        var estimate = ShipConstructionRequirements.estimate(realized);
        var order = new ShipConstructionOrder("ship_order_stock_test", "owner", realized.id(), "sol", yard.id(),
                0, estimate.workUnits(), estimate.materialsKg(), Map.of(), null);
        state = state.toBuilder().shipDesigns(List.of(blueprint, realized)).shipConstructionOrders(List.of(order)).build();
        int engineIndex = moduleIndex(realized, "mod_chemical_rocket");
        String finishedEngineId = realized.equippedModuleIds().get(engineIndex);
        double finishedEngineKg = order.requiredMaterialsKg().get(finishedEngineId);
        assertTrue(finishedEngineKg > 0);

        var market = new HashMap<String, MarketOrder>();
        order.requiredMaterialsKg().forEach((id, kg) -> market.put(id,
                new MarketOrder(id, id.equals(finishedEngineId) ? 0 : kg * 2, 0, 1, 0)));
        var hub = new CommercialHub("hub", yard.id(), 0, 100_000_000, 100_000_000, 10, market);
        state = state.withCommercialHubs(List.of(hub));
        var waiting = new ShipConstructionProcessor().process(state);
        assertEquals(1, waiting.shipConstructionOrders().size());
        var waitingOrder = waiting.shipConstructionOrders().getFirst();
        assertTrue(waitingOrder.accumulatedWorkHours() < waitingOrder.requiredWorkHours());
        assertEquals(0, waitingOrder.consumedMaterialsKg().getOrDefault(finishedEngineId, 0.0));

        var deliveredMarket = new HashMap<>(waiting.commercialHubs().getFirst().activeOrders());
        deliveredMarket.put(finishedEngineId, new MarketOrder(finishedEngineId, finishedEngineKg, 0, 1, 0));
        double stored = deliveredMarket.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        var deliveredHub = waiting.commercialHubs().getFirst().withInventory(waiting.turn(), stored, deliveredMarket);
        var building = waiting.withCommercialHubs(List.of(deliveredHub));
        for (int day = 1; day <= 40 && !building.shipConstructionOrders().isEmpty(); day++)
            building = new ShipConstructionProcessor().process(building.withTurn(day));
        assertTrue(building.shipConstructionOrders().isEmpty());
        assertTrue(building.fleets().stream().flatMap(fleet -> fleet.ships().stream())
                .anyMatch(ship -> order.designId().equals(ship.designId())));
    }
    @Test void malformedIdentitiesAreRejectedWithoutRegisteringAFreeBlueprint() throws Exception {
        var state = world(); var modules = modules(); var ids = Collections.nCopies(modules.size(), "duplicate");
        var command = new DesignShipCommand(new ShipDesignSpecification("bad", "Bad", "owner", ShipRole.COMBAT_SHIP, "steel", modules, "steel", .5, 30, ids));
        assertFalse(command.validate(state)); assertSame(state, command.apply(state));
        var shortIds = new ShipDesignSpecification("bad", "Bad", "owner", ShipRole.COMBAT_SHIP, "steel", modules, "steel", .5, 30, List.of("one"));
        assertFalse(ShipBlueprintFactory.evaluate(state, shortIds).valid());
    }
    @Test void orbitalMissionProfilesAreBlueprintDataAndRequirePayloadCapacity() throws Exception {
        var state = world();
        var profile = ShipMissionProfile.EMPTY_RETURN_ORBITAL_LAUNCHER;
        var specification = new ShipDesignSpecification("return-launcher", "Return launcher", "owner",
                ShipRole.CARGO_TRANSPORT, HullTechnology.baselineStructuralMaterialId(), modules(),
                ArmorRating.defaultMaterialId(), .5, 30, List.of(), profile);
        var evaluated = ShipBlueprintFactory.evaluate(state, specification);
        assertTrue(evaluated.valid(), evaluated.errors().toString());
        var design = evaluated.design();
        assertEquals(profile, design.missionProfile());
        assertEquals(profile, ShipDesignSpecification.from(design).missionProfile());

        var withoutPayloadHold = modules().stream().filter(id -> !"mod_cargo_vault".equals(id)).toList();
        var noPayload = new ShipDesignSpecification("empty-launcher", "Empty launcher", "owner",
                ShipRole.COMBAT_SHIP, HullTechnology.baselineStructuralMaterialId(), withoutPayloadHold,
                ArmorRating.defaultMaterialId(), .5, 30, List.of(),
                ShipMissionProfile.ONE_WAY_ORBITAL_LAUNCHER);
        var rejected = ShipBlueprintFactory.evaluate(state, noPayload);
        assertFalse(rejected.valid());
        assertTrue(rejected.errors().stream().anyMatch(error -> error.contains("payload or cargo hold")));

        var savedState = state.withShipDesigns(List.of(design));
        var file = directory.resolve("mission-profile.scsave").toFile();
        new SaveGameManager(directory).save(file, savedState, 1, GameClock.START_TIME.toString());
        var restored = new SaveGameManager(directory).load(file).toGameState(0, savedState.status());
        assertEquals(profile, restored.shipDesigns().getFirst().missionProfile());
    }
    @Test void enlargingHullChangesStructuralReceiptsWhileKeepingUnchangedInstallations() throws Exception {
        var state = world(); var source = design(state, "old", modules(), List.of());
        var specification = new ShipDesignSpecification("larger", "Larger", "owner", ShipRole.COMBAT_SHIP,
                source.hullMaterialId(), source.equippedModuleIds(), source.armorMaterialId(), .5, 61,
                ShipBlueprintAssembly.identitiesFor(source, source.equippedModuleIds(), "larger"));
        var evaluation = ShipBlueprintFactory.evaluate(state, specification); assertTrue(evaluation.valid(), evaluation.errors().toString());
        var enlarged = evaluation.design(); assertEquals(source.assembly().installations(), enlarged.assembly().installations());
        assertTrue(enlarged.assembly().frame().materialsKg().get("formed_ship_structure")
                > source.assembly().frame().materialsKg().get("formed_ship_structure"));
        assertTrue(enlarged.assembly().frame().workHours() > source.assembly().frame().workHours());
        assertTrue(enlarged.assembly().armor().workHours() > source.assembly().armor().workHours());
    }
    @Test void structuralCostRefinementIsDetectedWithoutChangingExistingFrameOrEquipment() throws Exception {
        var state = world(); var old = design(state, "old", modules(), List.of()); state = state.withShipDesigns(List.of(old));
        var improved = new SelectOptimizationPathCommand("owner", old.hullFrame().applicationId(), "PATH_B").apply(state);
        assertTrue(ShipApplicationProduction.developmentChanged(improved, old));
        var revised = design(improved, "new", old.equippedModuleIds(), old.assembly().identities());
        assertEquals(old.hullFrame(), revised.hullFrame()); assertEquals(old.assembly().installations(), revised.assembly().installations());
        assertTrue(revised.assembly().frame().workHours() < old.assembly().frame().workHours());
        assertEquals(old, improved.shipDesigns().getFirst());
    }
}
