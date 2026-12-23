package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.ship.CombatModuleCatalog;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DevelopmentDefinitionTest {
    private static final String APP = "machine_tool_manufacturing";
    @Test void electronicsPlantGradesItsOutputAndLaserComponentsMatchTheirManufacturingGrade() throws Exception {
        var electronics = DevelopmentKnowledge.definition("electronics").generation(6);
        assertEquals(Map.of("electronics_l6", 1000.0), electronics.recipe().outputsKg());
        assertEquals(5, electronics.size(1).equipment().getFirst().minimumLevel());
        assertEquals("electronics", electronics.recipe().applicationId());
        var grade = DataModelLoader.loadMaterials().stream().filter(material -> material.id().equals("electronics_l6"))
                .findFirst().orElseThrow();
        assertEquals("Electronics, level 6", grade.name());
        for (String moduleId : List.of(CombatModuleCatalog.LASER, CombatModuleCatalog.LASER_POINT_DEFENSE)) {
            var laser = CombatModuleCatalog.module(moduleId);
            String suffix = laser.manufacturingGrade() == 1 ? "" : "_l" + laser.manufacturingGrade();
            assertTrue(laser.materialCostsKg().containsKey("electronics" + suffix), moduleId);
            assertTrue(laser.materialCostsKg().containsKey("electronic_computers" + suffix), moduleId);
            assertTrue(laser.materialCostsKg().containsKey("formed_ship_structure" + suffix), moduleId);
        }
    }

    @Test void electronicsAndComputerProductionAreGradedAcrossAllGenerations() throws Exception {
        var electronics = DevelopmentKnowledge.definition("electronics");
        var computers = DevelopmentKnowledge.definition("electronic_computers");
        var materials = new HashMap<String, Material>();
        DataModelLoader.loadMaterials().forEach(material -> materials.put(material.id(), material));

        for (int level = 1; level <= 10; level++) {
            String suffix = level == 1 ? "" : "_l" + level;
            assertEquals(Map.of("electronics" + suffix, 1000.0), electronics.generation(level).recipe().outputsKg());
            assertEquals(Map.of("electronic_computers" + suffix, 1000.0), computers.generation(level).recipe().outputsKg());
            assertEquals(700.0, computers.generation(level).recipe().inputsKg().get("electronics" + suffix));

            var electronicsStock = materials.get("electronics" + suffix);
            var computerStock = materials.get("electronic_computers" + suffix);
            assertEquals("electronics", electronicsStock.gradeFamily());
            assertEquals(level, electronicsStock.grade());
            assertEquals("electronic_computers", computerStock.gradeFamily());
            assertEquals(level, computerStock.grade());
        }
    }

    @Test void machineryAndMachineToolsDeclareTheirCurrentGrades() throws Exception {
        var materials = DataModelLoader.loadMaterials();
        var machinery = materials.stream().filter(material -> material.id().equals("machinery")).findFirst().orElseThrow();
        assertEquals("machinery", machinery.gradeFamily());
        assertEquals(1, machinery.grade());
        for (int level = 0; level <= 10; level++) {
            int currentLevel = level;
            var tools = materials.stream().filter(material -> material.id().equals("metalworking_tools_l" + currentLevel))
                    .findFirst().orElseThrow();
            assertEquals("metalworking_tools", tools.gradeFamily());
            assertEquals(level, tools.grade());
        }
    }

    @Test void formedShipStructureIsCataloguedAsGradeOneStock() throws Exception {
        var structure = DataModelLoader.loadMaterials().stream()
                .filter(material -> material.id().equals("formed_ship_structure")).findFirst().orElseThrow();
        assertEquals("aluminum_copper_ship_structure", structure.gradeFamily());
        assertEquals(1, structure.grade());
        var forming = DevelopmentKnowledge.definition("ship_structure_forming").generation(1).recipe();
        assertEquals(1000.0, forming.outputsKg().get("formed_ship_structure"));
    }

    @Test void orbitalStationGenerationRequiresAnyResearchedRouteForQualifiedStructuralStock() throws Exception {
        var empire = new Empire("empire", "Test empire", "human", "Collectivist", 1_000_000, 0,
                List.of("sol"), List.of(), Map.of(), List.of("rocketry", "space_stations",
                "orbital_station_assembly", "industrial_production", "rocket_structural_materials", "robotics"), List.of());
        var project = new ResearchProject("frame-research", empire.id(), "orbital_station_assembly", true,
                0, 1050, 1, 1, null, new ResearchGeneration(2, false));
        var catalog = DataModelLoader.loadTechnologies();
        var initial = GameState.builder().empires(List.of(empire)).developmentKnowledge(
                DevelopmentKnowledge.empty().learn(empire.id(), "orbital_station_assembly", 1)).build();
        var withMetalRoute = initial.toBuilder().developmentKnowledge(initial.developmentKnowledge()
                .learn(empire.id(), "ship_structure_forming", 1)).build();
        var withCompositeRoute = initial.toBuilder().developmentKnowledge(initial.developmentKnowledge()
                .learn(empire.id(), "carbon_fiber_composite_forming", 1)).build();

        assertFalse(DevelopmentResearch.eligible(initial, empire, project, catalog));
        assertTrue(ResearchFeedback.developmentAvailability(initial, empire.id(), "orbital_station_assembly", 2, catalog)
                .contains("Requires one of:"));
        var typedStatus = ResearchFeedback.developmentStatus(initial, empire.id(),
                catalog.stream().flatMap(technology -> technology.applications().stream())
                        .filter(application -> application.id().equals("orbital_station_assembly")).findFirst().orElseThrow(),
                2, catalog);
        assertEquals(ResearchFeedback.DevelopmentStatusCode.EQUIPMENT_REQUIREMENTS, typedStatus.code());
        assertTrue(typedStatus.requirementOptions().stream().anyMatch(option -> option.containsKey("ship_structure_forming")));
        assertTrue(DevelopmentResearch.eligible(withMetalRoute, empire, project, catalog));
        assertTrue(DevelopmentResearch.eligible(withCompositeRoute, empire, project, catalog));
    }

    @Test void aiRequirementOptionsCombineMandatoryAlternativeAndMaterialRouteRequirements() throws Exception {
        var generation = new DevelopmentDefinition.Generation(2, 1000, Map.of("electronics", 2), Map.of(), Map.of(),
                Map.of(), null, null, null, Map.of(), Map.of(),
                List.of(Map.of("rocketry", 1), Map.of("solar_power", 1)), 110.0);
        var state = GameState.builder().build();
        var options = DevelopmentResearch.missingResearchRequirementOptions(state, "owner", generation);

        assertFalse(options.isEmpty());
        assertTrue(options.stream().allMatch(option -> option.get("electronics") == 2));
        assertTrue(options.stream().anyMatch(option -> option.containsKey("ship_structure_forming")
                && option.containsKey("rocketry")));
        assertTrue(options.stream().anyMatch(option -> option.containsKey("carbon_fiber_composite_forming")
                && option.containsKey("solar_power")));

        var satisfied = state.toBuilder().developmentKnowledge(DevelopmentKnowledge.empty()
                .learn("owner", "electronics", 2).learn("owner", "rocketry", 1)
                .learn("owner", "ship_structure_forming", 1)).build();
        assertTrue(DevelopmentResearch.missingResearchRequirementOptions(satisfied, "owner", generation).isEmpty());
    }

    @Test void everyOrbitalStationAssemblyLevelHasAQualifyingStructuralMaterialProductionRoute() {
        var assembly = DevelopmentKnowledge.definition("orbital_station_assembly");
        for (int level = 2; level <= 10; level++) {
            var generation = assembly.generation(level);
            assertFalse(com.spaceconquest.engine.ship.StationStructuralMaterial
                    .productionRouteRequirements(generation.minimumStructuralMaterialIntegrity()).isEmpty(),
                    "Station assembly level " + level + " has no qualifying production route");
        }
    }

    @Test void shipStructureFactoryProducesAllDeclaredGradesAndUsesPreviousLevelTools() throws Exception {
        var materials = new HashMap<String, Material>();
        DataModelLoader.loadMaterials().forEach(material -> materials.put(material.id(), material));
        var forming = DevelopmentKnowledge.definition("ship_structure_forming");
        assertEquals(10, forming.generations().size());
        for (int level = 1; level <= 10; level++) {
            String outputId = level == 1 ? "formed_ship_structure" : "formed_ship_structure_l" + level;
            var generation = forming.generation(level);
            assertEquals(1000.0, generation.recipe().outputsKg().get(outputId));
            assertEquals(750.0, generation.recipe().inputsKg().get("aluminum_copper_ship_alloy"));
            assertEquals(300.0, generation.recipe().inputsKg().get("aluminum_magnesium_alloy"));
            assertEquals(level - 1, generation.size(1).equipment().getFirst().minimumLevel());
            var stock = materials.get(outputId);
            assertEquals("aluminum_copper_ship_structure", stock.gradeFamily());
            assertEquals(level, stock.grade());
            assertEquals(3000.0, generation.size(1).equipment().stream()
                    .mapToDouble(equipment -> equipment.quantityKg()).sum());
            assertEquals(150.0, generation.construction().equipmentMaterialsKg().get("metalworking_tools_l" + (level - 1)));
        }
    }

    @Test void steelArmorPlateFactoryProducesAllGradesWithoutInventingGradePerformance() throws Exception {
        var materials = new HashMap<String, Material>();
        DataModelLoader.loadMaterials().forEach(material -> materials.put(material.id(), material));
        var forming = DevelopmentKnowledge.definition("steel_armor_plate_forming");
        assertEquals(10, forming.generations().size());
        for (int level = 1; level <= 10; level++) {
            String outputId = level == 1 ? "steel_armor_plate" : "steel_armor_plate_l" + level;
            var generation = forming.generation(level);
            assertEquals(Map.of(outputId, 1000.0, "steel_scrap", 50.0), generation.recipe().outputsKg());
            assertEquals(Map.of("steel", 1050.0), generation.recipe().inputsKg());
            assertEquals(level - 1, generation.size(1).equipment().getFirst().minimumLevel());
            var stock = materials.get(outputId);
            var steel = materials.get("steel");
            assertEquals("steel_armor_plate", stock.gradeFamily());
            assertEquals(level, stock.grade());
            assertEquals(steel.composition(), stock.composition());
            assertEquals(steel.weightPerUnit(), stock.weightPerUnit());
            assertEquals(steel.strength(), stock.strength());
        }
    }

    @Test void sensorInputGradesAreDeclaredIndependentlyFromModuleGrade() throws Exception {
        var materials = new HashMap<String, Material>();
        DataModelLoader.loadMaterials().forEach(material -> materials.putIfAbsent(material.id(), material));
        for (String moduleId : List.of("mod_basic_sensors", "mod_advanced_sensors")) {
            var module = com.spaceconquest.engine.ship.SensorModuleCatalog.module(moduleId);
            assertEquals(0, module.manufacturingGrade(), moduleId);
            var electronics = module.materialCostsKg().keySet().stream()
                    .map(materials::get).filter(java.util.Objects::nonNull)
                    .filter(material -> "electronics".equals(material.gradeFamily())).findFirst().orElseThrow();
            var computers = module.materialCostsKg().keySet().stream()
                    .map(materials::get).filter(java.util.Objects::nonNull)
                    .filter(material -> "electronic_computers".equals(material.gradeFamily())).findFirst().orElseThrow();
            assertTrue(electronics.grade() > 0, moduleId);
            assertTrue(computers.grade() > 0, moduleId);
            assertNotEquals(electronics.grade(), computers.grade(), moduleId);
        }
    }

    @Test void moduleManufacturingGradeIsIndependentOfShipyardComplexity() {
        var module = new com.spaceconquest.engine.ship.ShipModule("test", "Test module", "SMALL", 1,
                1, 0, 0, 0, 9, Map.of(), Map.of(), "", 2);
        assertEquals(9, module.complexityLevel());
        assertEquals(2, module.manufacturingGrade());
    }

    @Test void leadAcidBatteryOutputHasAnExplicitChemistryGrade() throws Exception {
        var battery = DataModelLoader.loadMaterials().stream()
                .filter(material -> material.id().equals("lead_acid_batteries")).findFirst().orElseThrow();
        assertEquals("lead_acid_battery", battery.gradeFamily());
        assertEquals(1, battery.grade());
        var recipe = DevelopmentKnowledge.definition("lead_acid_battery_manufacturing").generation(1).recipe();
        assertTrue(recipe.outputsKg().containsKey("lead_acid_batteries"));
    }

    @Test void spacecraftBatteryUsesApplicationDefinedGradeMassAndPowerProfile() {
        var module = com.spaceconquest.engine.ship.ShipComponentCatalog.module(
                com.spaceconquest.engine.ship.ShipComponentCatalog.BATTERY_ID);
        assertEquals("batteries", com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(module.id()));
        assertEquals(3500, module.dryMassKg());
        assertEquals(1, module.manufacturingGrade());
        assertEquals(2, module.complexityLevel());
        assertEquals(500, module.operationalStats().get("batteryKwh"));
        assertEquals(100, module.operationalStats().get("chargeKw"));
        assertEquals(200, module.operationalStats().get("dischargeKw"));
        assertEquals(module.dryMassKg(), module.materialCostsKg().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 0.000001);
    }

    @Test void spacecraftBatteryElectrolyteAndSeparatorHaveGradedManufacturingRoutes() throws Exception {
        var materials = new HashMap<String, Material>();
        DataModelLoader.loadMaterials().forEach(material -> materials.put(material.id(), material));
        var electrolyte = materials.get("battery_lithium_ion_electrolyte");
        var separator = materials.get("battery_separator_film");
        assertEquals("battery_electrolyte", electrolyte.gradeFamily());
        assertEquals(1, electrolyte.grade());
        assertEquals("battery_separator", separator.gradeFamily());
        assertEquals(1, separator.grade());

        var separatorRecipe = DevelopmentKnowledge.definition("battery_separator_film_manufacturing")
                .generation(1).recipe();
        assertEquals(Map.of("polypropylene", 800.0, "polyethylene", 200.0), separatorRecipe.inputsKg());
        assertEquals(Map.of("battery_separator_film", 1000.0), separatorRecipe.outputsKg());

        var electrolyteRecipe = DevelopmentKnowledge.definition("battery_electrolyte_manufacturing")
                .generation(1).recipe();
        double electrolyteInputs = electrolyteRecipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        double electrolyteOutputs = electrolyteRecipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        assertEquals(1087.0, electrolyteInputs, 0.001);
        assertEquals(1087.0, electrolyteOutputs, 0.001);
        assertEquals(1000.0, electrolyteRecipe.outputsKg().get("battery_lithium_ion_electrolyte"));
        assertEquals(87.0, electrolyteRecipe.outputsKg().get("purified_water"));

        var battery = com.spaceconquest.engine.ship.ShipComponentCatalog.module(
                com.spaceconquest.engine.ship.ShipComponentCatalog.BATTERY_ID);
        assertEquals(490.0, battery.materialCostsKg().get("battery_lithium_ion_electrolyte"));
        assertEquals(140.0, battery.materialCostsKg().get("battery_separator_film"));
        assertEquals(battery.dryMassKg(), battery.materialCostsKg().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 0.000001);
        var recoveredPack = materials.get("spent_lco_battery_packs");
        var weightedElements = new HashMap<String, Double>();
        battery.materialCostsKg().forEach((materialId, mass) -> materials.get(materialId).composition()
                .forEach((element, percent) -> weightedElements.merge(element, mass * percent / 100, Double::sum)));
        double recoveredMass = weightedElements.values().stream().mapToDouble(Double::doubleValue).sum();
        var elementIds = new HashSet<>(weightedElements.keySet());
        elementIds.addAll(recoveredPack.composition().keySet());
        for (String element : elementIds)
            assertEquals(weightedElements.getOrDefault(element, 0.0) / recoveredMass * 100,
                    recoveredPack.composition().getOrDefault(element, 0.0), 0.00001, element);
    }


    @Test void roboticsMatchesElectronicsGradesAndAddsAdvancedMaterialGates() throws Exception {
        var technologies = DataModelLoader.loadTechnologies();
        DevelopmentCatalogValidation.validate(technologies, DataModelLoader.loadMaterials());
        var robotics = technologies.stream().filter(t -> t.id().equals("robotics")).findFirst().orElseThrow();
        assertEquals(Set.of("computers", "electronics"), Set.copyOf(robotics.requiredTechnologies()));
        assertEquals(10, robotics.development().generations().size());
        for (int level = 1; level <= 10; level++) {
            var generation = robotics.development().generation(level);
            for (var requirements : List.of(generation.researchRequirements(), generation.constructionRequirements(), generation.productRequirements())) {
                assertEquals(level, requirements.get("electronics"));
                assertFalse(requirements.containsKey("electricity"));
            }
        }
        assertTrue(robotics.development().generation(3).researchRequirements().containsKey("aluminum_magnesium_alloying"));
        assertTrue(robotics.development().generation(5).researchRequirements().containsKey("titanium_parts_machining"));
        assertTrue(robotics.development().generation(7).researchRequirements().containsKey("alloy_titanium_aluminide"));
        assertTrue(robotics.development().generation(10).researchRequirements().containsKey("synthesis_metamaterials"));
    }

    @Test void everyGenerationHasAConservedProductionBillAndDeclaredSupportingLevels() throws Exception {
        var materials = new HashMap<String, Material>(); DataModelLoader.loadMaterials().forEach(m -> materials.put(m.id(), m));
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), List.copyOf(materials.values()));
        for (var generation : DevelopmentKnowledge.definition(APP).generations()) {
            var balance = new HashMap<String, Double>(); var recipe = generation.recipe();
            recipe.inputsKg().forEach((id, kg) -> materials.get(id).composition().forEach((element, percent) -> balance.merge(element, kg * percent / 100, Double::sum)));
            recipe.outputsKg().forEach((id, kg) -> materials.get(id).composition().forEach((element, percent) -> balance.merge(element, -kg * percent / 100, Double::sum)));
            balance.forEach((element, kg) -> assertEquals(0, kg, 1e-8, element));
            assertEquals(generation.level(), materials.get("metalworking_tools_l" + generation.level()).equipment().level());
        }
    }

    @Test void unrelatedHighLevelEquipmentCannotSubstituteAndChangingApplicationDataChangesTheQuote() throws Exception {
        var state = world(); var definition = DevelopmentKnowledge.definition(APP); var original = definition.generation(1);
        var specialized = new DevelopmentDefinition(List.of(new DevelopmentDefinition.Generation(1, 500, Map.of(), Map.of(), Map.of(),
                List.of(new DevelopmentDefinition.EquipmentNeed("lithography", 0, 100)), original.recipe())));
        var materials = DataModelLoader.loadMaterials();
        assertTrue(DevelopedFactory.quote(state, "owner", "earth", APP, 1, 1, null).valid());
        var rejected = DevelopedFactory.quote(state, "owner", "earth", APP, 1, 1, null, specialized, materials);
        assertFalse(rejected.valid()); assertTrue(rejected.blocker().contains("lithography"));
        var tuned = materials.stream().map(m -> !m.id().equals("metalworking_tools_l2") ? m
                : new Material(m.id(), m.name(), m.description(), m.foundInNature(), m.composition(), m.weightPerUnit(), m.strength(),
                        m.complexity(), new EquipmentCapability("lithography", 2))).toList();
        var accepted = DevelopedFactory.quote(state, "owner", "earth", APP, 1, 1, null, specialized, tuned);
        assertTrue(accepted.valid(), accepted.blocker());
        assertEquals("lithography", accepted.equipment().installation().machinery().getFirst().type());
        assertEquals(2, accepted.equipment().installation().machinery().getFirst().level());
        assertEquals(100, accepted.materialsKg().get("metalworking_tools_l2"));
    }

    @Test void constructionAndProductRequirementsAreIndependentOfRefinementAndSize() throws Exception {
        var state = world(); var original = DevelopmentKnowledge.definition(APP).generation(1);
        var construction = new DevelopmentDefinition(List.of(new DevelopmentDefinition.Generation(1, 500, Map.of(),
                Map.of("electronic_computers", 1), Map.of(), original.equipment(), original.recipe())));
        assertFalse(DevelopedFactory.quote(state, "owner", "earth", APP, 1, 1, null, construction, DataModelLoader.loadMaterials()).valid());
        var product = new DevelopmentDefinition(List.of(new DevelopmentDefinition.Generation(1, 500, Map.of(),
                Map.of(), Map.of("electronic_computers", 1), original.equipment(), original.recipe())));
        assertTrue(DevelopedFactory.quote(state, "owner", "earth", APP, 1, 1, null, product, DataModelLoader.loadMaterials()).valid(),
                "Product requirements do not become construction requirements");
        var old = new ApplicationOptimization("owner", APP, "PATH_A", new ResearchVarianceResult("TEST", 1000, .01, -100), null, 10, 1);
        state = state.withApplicationOptimizations(List.of(old));
        assertFalse(DevelopedFactory.quote(state, "owner", "earth", APP, 2, 1, null).valid());
        assertEquals(1, state.developmentKnowledge().level(state, "owner", APP));
    }

    @Test void invalidGenerationsAndMutableSnapshotInputsAreRejectedOrDetached() throws Exception {
        var generation = DevelopmentKnowledge.definition(APP).generation(1);
        assertThrows(IllegalArgumentException.class, () -> new DevelopmentDefinition(List.of(generation, generation)));
        assertThrows(IllegalArgumentException.class, () -> new DevelopmentDefinition.Generation(2, 100, Map.of(), Map.of(), Map.of(),
                List.of(new DevelopmentDefinition.EquipmentNeed("metalworking", 0, 1)), generation.recipe()));
        var perOwner = new HashMap<String, Integer>(); perOwner.put(APP, 2);
        var map = new HashMap<String, Map<String, Integer>>(); map.put("owner", perOwner);
        var known = new DevelopmentKnowledge(map); perOwner.put(APP, 99); map.clear();
        assertEquals(2, known.levelsByOwner().get("owner").get(APP));
        assertThrows(UnsupportedOperationException.class, () -> known.levelsByOwner().get("owner").put(APP, 3));
        assertThrows(IllegalArgumentException.class, () -> new ResearchGeneration(0, false));
    }

    @Test void factoryUnlockingGenerationsOwnToolAndManufacturedComponentQuantitiesIndependentlyOfProducerBatches() throws Exception {
        var definition = DevelopmentKnowledge.definition(APP);
        var first = definition.generation(1); var second = definition.generation(2);
        var levelOne = new DevelopmentDefinition.Generation(1, 500, Map.of(), Map.of(), Map.of(),
                Map.of(1, sizeBill(0, 17, 250, 12, 100)),
                withConstructionBill(first.recipe(), Map.of("steel", 250.0, "radiation_hardened_semiconductors", 12.0)));
        var levelTwo = new DevelopmentDefinition.Generation(2, 1000, Map.of(), Map.of(), Map.of(),
                Map.of(1, sizeBill(1, 23, 500, 7, 100)),
                withConstructionBill(second.recipe(), Map.of("steel", 500.0, "radiation_hardened_semiconductors", 7.0)));
        var declared = new DevelopmentDefinition(List.of(levelOne, levelTwo));
        var state = world().toBuilder().developmentKnowledge(DevelopmentKnowledge.empty().learn("owner", APP, 2)).build();
        var materials = DataModelLoader.loadMaterials();
        var firstQuote = DevelopedFactory.quote(state, "owner", "earth", APP, 1, 3, null, declared, materials);
        var secondQuote = DevelopedFactory.quote(state, "owner", "earth", APP, 2, 2, null, declared, materials);
        assertTrue(firstQuote.valid(), firstQuote.blocker()); assertTrue(secondQuote.valid(), secondQuote.blocker());
        assertBill(Map.of("steel", 902.5, "radiation_hardened_semiconductors", 43.32, "metalworking_tools_l2", 61.37), firstQuote.materialsKg());
        assertBill(Map.of("steel", 950.0, "radiation_hardened_semiconductors", 13.3, "metalworking_tools_l2", 43.7), secondQuote.materialsKg());
        assertFalse(DevelopedFactory.quote(state, "owner", "earth", APP, 1, 11, null, declared, materials).valid());
        var initial = DevelopedFactory.quote(state, "owner", "earth", APP, 1, 1, null, declared, materials);
        var existing = new IndustrialFacility("factory", "earth", APP, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 0, "industrial_worker", false, 0, initial.equipment());
        var expansion = DevelopedFactory.quote(state, "owner", "earth", APP, 1, 3, existing, declared, materials);
        assertTrue(expansion.valid(), expansion.blocker());
        assertBill(Map.of("steel", 652.5, "radiation_hardened_semiconductors", 31.32, "metalworking_tools_l2", 44.37), expansion.materialsKg());
        assertEquals(261, expansion.work(), 1e-8);
        assertEquals(61.37, expansion.equipment().installation().machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum(), 1e-8);
        assertEquals(20000.0, first.recipe().outputsKg().get("metalworking_tools_l1"), "Producer batch size remains independent of installed machinery");
    }

    private DevelopmentDefinition.SizeDefinition sizeBill(int minimumLevel, double tools, double steel, double components, double work) {
        return new DevelopmentDefinition.SizeDefinition(Map.of("steel", steel, "radiation_hardened_semiconductors", components),
                List.of(new DevelopmentDefinition.EquipmentNeed("metalworking", minimumLevel, tools)), work * 2, work);
    }

    @Test void allTenSizesScalePhysicalRequirementsProductionPowerAndCrewTogether() throws Exception {
        var state = world().toBuilder().commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e6, 100, 10,
                Map.of("metalworking_tools_l2", new MarketOrder("metalworking_tools_l2", 1e12, 0, 1, 0),
                        "metalworking_tools_l0", new MarketOrder("metalworking_tools_l0", 1e12, 0, 1, 0),
                        "machinery", new MarketOrder("machinery", 1e12, 0, 1, 0))))).build();
        var generation = DevelopmentKnowledge.definition(APP).generation(1);
        double serviceEfficiency = com.spaceconquest.engine.economy.ServiceSectorPolicy.load()
                .efficiencyMultiplier(state.businessLedger().serviceCoverageRatio("earth", APP));
        for (int size = 1; size <= 10; size++) {
            double scale = Math.pow(1.9, size - 1);
            assertEquals(Math.round(10000000 * scale), generation.size(size).materialsKg().get("steel"), 1e-5);
            double expectedInstalledEquipmentKg = Math.round(1250000 * scale) + Math.round(3750000 * scale);
            assertEquals(expectedInstalledEquipmentKg, generation.size(size).equipment().stream()
                    .mapToDouble(DevelopmentDefinition.EquipmentNeed::quantityKg).sum(), 1e-5);
            var industrial = DevelopedFactory.quote(state, "owner", "earth", APP, 1, size, null);
            assertTrue(industrial.valid(), industrial.blocker());
            int industrialCrew = (int) industrial.equipment().referenceCrew();
            assertEquals((int) Math.ceil(2000 * scale), industrialCrew);
            var plant = new IndustrialFacility("plant", "earth", APP, "owner", IndustrialFacility.PUBLIC_STATE,
                    1, industrialCrew, "industrial_worker", false, 0, industrial.equipment());
            var industrialProduction = ProductionWork.quote(state, plant, industrialCrew);
            assertEquals(20000 * scale * serviceEfficiency, industrialProduction.batchesPerDay()
                    * generation.recipe().outputsKg().get("metalworking_tools_l1"), 1e-5, industrialProduction.blocker());
            assertEquals(240000 * scale * serviceEfficiency, industrialProduction.energyKwh(), 1e-5);
            var quote = DevelopedFactory.quote(state, "owner", "earth", APP, 0, size, null);
            assertTrue(quote.valid(), quote.blocker());
            assertEquals(200 * scale, quote.work(), 1e-8);
            var equipment = quote.equipment(); int crew = Math.toIntExact(equipment.referenceCrew());
            var facility = new IndustrialFacility("workshop", "earth", APP, "owner", IndustrialFacility.PUBLIC_STATE,
                    1, crew, equipment.operatorProfession(), false, 0, equipment);
            var production = ProductionWork.quote(state, facility, crew);
            assertEquals(scale * serviceEfficiency, production.batchesPerDay(), 1e-8, production.blocker());
            assertEquals(24 * scale * serviceEfficiency, production.energyKwh(), 1e-8);
            assertEquals(100 * scale, equipment.ratedWorkPerDay(), 1e-8);
            assertEquals((long) Math.ceil(10 * scale), equipment.referenceCrew());
        }
        assertThrows(IllegalArgumentException.class, () -> FactorySizing.multiplier(0));
        assertThrows(IllegalArgumentException.class, () -> FactorySizing.multiplier(11));
    }

    @Test void controlledMachineToolFactoriesQuoteTheirOwnSizeScaledMachineryAndElectronics() throws Exception {
        var state = world().toBuilder().developmentKnowledge(DevelopmentKnowledge.empty()
                .learn("owner", APP, 2).learn("owner", "electronic_computers", 1))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e6, 100, 10,
                        Map.of("metalworking_tools_l1", new MarketOrder("metalworking_tools_l1", 1e12, 0, 1, 0)))))
                .build();
        var definition = DevelopmentKnowledge.definition(APP);
        var generation = definition.generation(2);
        var materials = DataModelLoader.loadMaterials();
        for (int size = 1; size <= 10; size++) {
            double scale = FactorySizing.multiplier(size);
            var quote = DevelopedFactory.quote(state, "owner", "earth", APP, 2, size, null, definition, materials);
            assertTrue(quote.valid(), quote.blocker());
            assertBill(Map.of("steel", 15000000 * scale, "refined_copper", 400000 * scale,
                    "radiation_hardened_semiconductors", 1000 * scale, "metalworking_tools_l1", 8000000 * scale),
                    quote.materialsKg());
            assertEquals(100 * scale, quote.equipment().ratedWorkPerDay(), 1e-8);
            assertEquals(2000000 * scale, quote.work(), 1e-5);
            assertEquals(8000000 * scale, quote.equipment().installation().machinery().getFirst().kg(), 1e-5);
            assertEquals(1, generation.size(size).equipment().getFirst().minimumLevel());
            assertEquals((long) Math.ceil(1000 * scale), quote.equipment().referenceCrew());
            var facility = new IndustrialFacility("plant", "earth", APP, "owner", IndustrialFacility.PUBLIC_STATE,
                    1, (int) quote.equipment().referenceCrew(), "industrial_worker", false, 0, quote.equipment());
            var production = ProductionWork.quote(state, facility, facility.allocatedWorkers());
            assertEquals(scale, production.batchesPerDay(), 1e-8, production.blocker());
            assertEquals(30000 * scale, production.batchesPerDay() * generation.recipe().outputsKg().get("metalworking_tools_l2"), 1e-5);
            assertEquals(360000 * scale, production.energyKwh(), 1e-5);
        }
        var initial = DevelopedFactory.quote(state, "owner", "earth", APP, 2, 2, null, definition, materials);
        var existing = new IndustrialFacility("factory", "earth", APP, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 0, "industrial_worker", false, 0, initial.equipment());
        var expansion = DevelopedFactory.quote(state, "owner", "earth", APP, 2, 3, existing, definition, materials);
        assertTrue(expansion.valid(), expansion.blocker());
        assertBill(Map.of("steel", 25650000.0, "refined_copper", 684000.0,
                "radiation_hardened_semiconductors", 1710.0, "metalworking_tools_l1", 13680000.0), expansion.materialsKg());
        assertEquals(1710000, expansion.work(), 1e-5);
        assertEquals(322688, DevelopedFactory.quote(state, "owner", "earth", APP, 2, 10, null, definition, materials).equipment().referenceCrew());
        assertTrue(definition.generation(0).equipment().isEmpty(), "Bootstrap must remain possible without prior tools");
    }

    private void assertBill(Map<String, Double> expected, Map<String, Double> actual) {
        assertEquals(expected.keySet(), actual.keySet());
        expected.forEach((id, kg) -> assertEquals(kg, actual.get(id), 1e-5, id));
    }

    private IndustryRecipeCatalog.Recipe withConstructionBill(IndustryRecipeCatalog.Recipe recipe, Map<String, Double> bill) throws Exception {
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        com.fasterxml.jackson.databind.node.ObjectNode data = mapper.valueToTree(recipe);
        ((com.fasterxml.jackson.databind.node.ObjectNode) data.get("factory")).set("constructionMaterialsKg", mapper.valueToTree(bill));
        return mapper.treeToValue(data, IndustryRecipeCatalog.Recipe.class);
    }

    private GameState world() throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e6, 0, List.of("sol"), List.of(), Map.of(), List.of("industrial_production", APP), List.of());
        var hub = new CommercialHub("hub", "earth", 0, 1e6, 100, 10,
                Map.of("metalworking_tools_l2", new MarketOrder("metalworking_tools_l2", 1e12, 0, 1, 0)));
        return GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems()).commercialHubs(List.of(hub)).build();
    }
}
