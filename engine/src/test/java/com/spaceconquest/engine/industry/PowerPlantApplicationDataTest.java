package com.spaceconquest.engine.industry;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PowerPlantApplicationDataTest {
    @Test void applicationValuesDriveActualOutputStaffingAndPaidFuelWithoutCodeChanges() throws Exception {
        var mapper = new ObjectMapper();
        var app = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(application -> application.powerPlant() != null).findFirst().orElseThrow();
        ObjectNode data = mapper.valueToTree(app); var plantData = (ObjectNode) data.get("powerPlant");
        data.remove("development"); data.put("id", "experimental_generator");
        plantData.put("kwPerTier", 8000); plantData.put("requiredWorkers", 200); plantData.put("fuelKgPerTierDay", 40);
        plantData.put("fuelMaterialId", "hydrocarbons"); plantData.put("requiredTechnology", "electricity"); plantData.put("environment", "ANY");
        var tuned = mapper.treeToValue(data, TechnicalApplication.class).powerPlant();
        var known = new ArrayList<>(app.requiredTechnologies()); known.add("electricity"); known.add(app.id());
        var empire = new Empire("owner", "Owner", "human", "Individualist", 1000, 0, List.of(), List.of(), Map.of(), known, List.of());
        var facility = new IndustrialFacility("plant", "world", "experimental_generator", "owner", IndustrialFacility.PUBLIC_STATE, 1, 200, "technician", false, 0);
        var hub = new CommercialHub("hub", "world", 0, 1000, 500, 10, Map.of("hydrocarbons", new MarketOrder("hydrocarbons", 500, 0, 2, 0)));
        var state = GameState.builder().empires(List.of(empire)).industrialFacilities(List.of(facility)).commercialHubs(List.of(hub))
                .industryAccounts(List.of(IndustryAccount.empty("plant").withOperatingCash(1000))).build();
        var generator = new PowerGenerationProcessor(Map.of("experimental_generator", tuned));
        var full = generator.process(state, Map.of("plant", 200), Map.of("plant", 100.0), false);
        assertEquals(8000, full.generationKw().get("world"));
        assertEquals(40 * com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(hub, 2),
                full.accounts().getFirst().inputCostsCredits());
        assertEquals(460, full.hubs().getFirst().activeOrders().get("hydrocarbons").supplyKg());
        var half = generator.process(state, Map.of("plant", 100), Map.of("plant", 50.0), false);
        assertEquals(4000, half.generationKw().get("world"));
        assertEquals(20 * com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(hub, 2),
                half.accounts().getFirst().inputCostsCredits());
        assertEquals(100, half.accounts().getFirst().paidWorkers());
    }
    @Test void everyPlantIsDefinedByAnApplicationWithValidConstructionInputsAndProfession() throws Exception {
        var materials = DataModelLoader.loadMaterials().stream().map(Material::id).toList();
        var professions = DataModelLoader.loadProfessions().stream().map(Profession::id).toList();
        var apps = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream()).toList();
        assertEquals(13, PowerPlantCatalog.all().size());
        for (var entry : PowerPlantCatalog.all().entrySet()) {
            var app = apps.stream().filter(a -> entry.getKey().equals(a.id())).findFirst().orElseThrow();
            assertEquals(entry.getValue(), app.powerPlant());
            assertEquals(entry.getValue(), app.development().generation(1).powerPlant());
            assertEquals(10, app.development().generation(1).sizes().size());
            assertTrue(materials.containsAll(entry.getValue().constructionMaterialsKg().keySet()));
            assertTrue(professions.contains(entry.getValue().workerProfessionId()));
        }
    }

    @Test void woodChipPowerUsesLocalBiomassFuelAndProgressesAcrossTenGenerations() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> "wood_chip_biomass_power".equals(candidate.id())).findFirst().orElseThrow();
        assertEquals(10, application.development().generations().size());
        assertTrue(application.requiredTechnologies().containsAll(List.of("managed_forestry", "sawmilling")));
        double previousFuelRate = Double.POSITIVE_INFINITY;
        double previousTimberBill = 0;
        for (int level = 1; level <= 10; level++) {
            var generation = application.development().generation(level);
            var plant = generation.powerPlant();
            assertEquals("wood_chips", plant.fuelMaterialId());
            assertEquals(250, plant.kwPerTier());
            assertTrue(plant.fuelKgPerTierDay() < previousFuelRate);
            assertTrue(plant.constructionMaterialsKg().containsKey("sawn_timber"));
            assertTrue(plant.constructionMaterialsKg().get("sawn_timber") > previousTimberBill);
            String electronics = level == 1 ? "electronics" : "electronics_l" + level;
            String computers = level == 1 ? "electronic_computers" : "electronic_computers_l" + level;
            assertTrue(plant.constructionMaterialsKg().containsKey(electronics));
            assertTrue(plant.constructionMaterialsKg().containsKey(computers));
            int minimumToolLevel = level - 1;
            assertTrue(generation.equipment().stream().anyMatch(need -> need.minimumLevel() >= minimumToolLevel));
            previousFuelRate = plant.fuelKgPerTierDay();
            previousTimberBill = plant.constructionMaterialsKg().get("sawn_timber");
        }
        assertEquals(4500, application.powerPlant().fuelKgPerTierDay(), 1e-9);
        assertEquals(3000, application.development().generation(7).powerPlant().fuelKgPerTierDay(), 1e-9);
        assertEquals(2250, application.development().generation(10).powerPlant().fuelKgPerTierDay(), 1e-9);
    }

    @Test void timberCanUseTheExistingLocalWoodChipPreparationRoute() {
        var recipe = IndustryRecipeCatalog.find("wood_chip_preparation");
        assertEquals("biomass_chips", recipe.defaultInputOptionId());
        assertEquals(Map.of("agricultural_biomass", 40_000.0), recipe.inputsKg());
        var timber = recipe.inputOptions().stream().filter(option -> option.id().equals("timber_chips"))
                .findFirst().orElseThrow();
        assertEquals(Map.of("sawn_timber", 40_000.0), timber.materialsKg());
        assertTrue(timber.outputAssays().isEmpty(), "Timber and wood chips use the same generic plant-material assay");
        assertEquals(Map.of("wood_chips", 40_000.0), recipe.outputsKg());
        assertEquals("wood_chips", PowerPlantCatalog.all().get("wood_chip_biomass_power").fuelMaterialId());

        var generationRecipe = DevelopmentKnowledge.definition("wood_chip_preparation").generation(1).recipe();
        assertEquals(recipe.inputOptions(), generationRecipe.inputOptions());
        var orders = Map.of("agricultural_biomass", new MarketOrder("agricultural_biomass", 40_000, 0, 10, 0),
                "sawn_timber", new MarketOrder("sawn_timber", 40_000, 0, 1, 0));
        var hub = new CommercialHub("hub", "world", 0, 80_000, 80_000, 10, orders);
        assertEquals(timber.materialsKg(), IndustryRecipeCatalog.selectAvailableInputOption(recipe, hub).inputsKg());
    }

    @Test void chipperSelectsItsRouteAfterTheDailyPriceRefreshUsingCurrentStock() {
        var recipe = IndustryRecipeCatalog.find("wood_chip_preparation");
        var hub = new CommercialHub("hub", "world", 0, 200_000, 80_000, 10, Map.of(
                "agricultural_biomass", new MarketOrder("agricultural_biomass", 40_000, 1_000, 20, 0),
                "sawn_timber", new MarketOrder("sawn_timber", 40_000, 1_000, 1, 0),
                "wood_chips", new MarketOrder("wood_chips", 0, 40_000, 2, 0)));

        var repriced = new com.spaceconquest.engine.market.MarketProcessor().updateHub(hub);
        var selected = IndustryRecipeCatalog.selectAvailableInputOption(recipe, repriced);
        var biomassPrice = repriced.activeOrders().get("agricultural_biomass").pricePerKg();
        var timberPrice = repriced.activeOrders().get("sawn_timber").pricePerKg();
        String expectedInput = biomassPrice < timberPrice ? "agricultural_biomass" : "sawn_timber";

        assertEquals(40_000, selected.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
        assertTrue(repriced.activeOrders().get("agricultural_biomass").supplyKg() > 0);
        assertTrue(repriced.activeOrders().get("sawn_timber").supplyKg() > 0);
        assertEquals(expectedInput, selected.inputsKg().keySet().iterator().next());

        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of(), List.of(),
                Map.of(), List.of("electricity", "industrial_production", "wood_chip_preparation"), List.of());
        var facility = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "chipper", "world", "wood_chip_preparation", owner.id(), IndustrialFacility.PUBLIC_STATE,
                1, 1_000, "industrial_worker", false, 0));
        var state = GameState.builder().empires(List.of(owner)).industrialFacilities(List.of(facility))
                .commercialHubs(List.of(repriced)).industryAccounts(List.of(
                        IndustryAccount.empty("chipper").withOperatingCash(1e9)))
                .marketAccounts(List.of(new com.spaceconquest.engine.economy.MarketAccount("hub", 1e9))).build();
        var produced = new IndustryMarketProcessor().process(state, Map.of("chipper", 1_000), Map.of(),
                Map.of("chipper", 1_000), Map.of("chipper", new ProductionWork.EnergyBudget(
                        recipe.work().energyKwhPerBatch(), 0)));
        var remaining = produced.hubs().getFirst().activeOrders();

        assertEquals(40_000, produced.industryAccounts().getFirst().producedKg().get("wood_chips"), 1e-6);
        assertEquals(0, remaining.get(expectedInput).supplyKg(), 1e-6, expectedInput + " should be consumed; remaining=" + remaining);
        assertEquals(40_000, remaining.get(expectedInput.equals("agricultural_biomass")
                ? "sawn_timber" : "agricultural_biomass").supplyKg(), 1e-6);
    }

    @Test void timberIsPurchasedAndProcessedIntoChipsBeforeItCanReachThePowerPlant() throws Exception {
        String application = "wood_chip_preparation";
        var recipe = IndustryRecipeCatalog.find(application);
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of(), List.of(),
                Map.of(), List.of("electricity", "industrial_production", application), List.of());
        var facility = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "chipper", "world", application, "owner", IndustrialFacility.PUBLIC_STATE,
                1, 1_000, "industrial_worker", false, 0));
        var orders = Map.of(
                "sawn_timber", new MarketOrder("sawn_timber", 40_000, 0, 1, 0),
                "wood_chips", new MarketOrder("wood_chips", 0, 40_000, 2, 0));
        var hub = new CommercialHub("hub", "world", 0, 80_000, 40_000, 10, orders);
        var state = GameState.builder().empires(List.of(owner)).industrialFacilities(List.of(facility))
                .commercialHubs(List.of(hub)).industryAccounts(List.of(
                        IndustryAccount.empty("chipper").withOperatingCash(1e9)))
                .marketAccounts(List.of(new com.spaceconquest.engine.economy.MarketAccount("hub", 1e9))).build();
        var result = new IndustryMarketProcessor().process(state, Map.of("chipper", 1_000), Map.of(),
                Map.of("chipper", 1_000), Map.of("chipper", new ProductionWork.EnergyBudget(
                        recipe.work().energyKwhPerBatch(), 0)));

        assertEquals(40_000, result.industryAccounts().getFirst().producedKg().get("wood_chips"), 1e-6);
        assertEquals(0, result.hubs().getFirst().activeOrders().get("sawn_timber").supplyKg(), 1e-6);
        assertEquals(40_000, result.hubs().getFirst().activeOrders().get("wood_chips").supplyKg(), 1e-6);
        assertTrue(result.industryAccounts().getFirst().inputCostsCredits() > 0);
    }

    @Test void woodChipPowerBuysFuelFromItsLocalMarket() throws Exception {
        var known = List.of("electricity", "industrial_production", "managed_forestry", "sawmilling",
                "electronics", "electronic_computers", "wood_chip_biomass_power");
        var empire = new Empire("owner", "Owner", "human", "Individualist", 100000, 0, List.of(), List.of(), Map.of(), known, List.of());
        var facility = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility(
                "plant", "world", "wood_chip_biomass_power", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 25, "technician", false, 0));
        var order = new MarketOrder("wood_chips", 7500, 0, 2, 0);
        var hub = new CommercialHub("hub", "world", 0, 1000, 500, 10, Map.of("wood_chips", order));
        var state = GameState.builder().empires(List.of(empire)).industrialFacilities(List.of(facility)).commercialHubs(List.of(hub))
                .industryAccounts(List.of(IndustryAccount.empty("plant").withOperatingCash(100000))).build();
        var result = new PowerGenerationProcessor().process(state, Map.of("plant", 25), Map.of("plant", 0.0), false);
        assertEquals(250, result.generationKw().get("world"), 1e-9);
        assertEquals(3000, result.hubs().getFirst().activeOrders().get("wood_chips").supplyKg(), 1e-9);
        double consumedKg = order.supplyKg() - result.hubs().getFirst().activeOrders().get("wood_chips").supplyKg();
        assertEquals(consumedKg * com.spaceconquest.engine.market.MarketHubPricing.buyerPrice(hub, order.pricePerKg()),
                result.accounts().getFirst().inputCostsCredits(), 1e-9);
    }

    @Test void everyGridPowerPlantHasTenApplicationDefinedGenerations() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(application -> application.powerPlant() != null).toList();
        assertEquals(PowerPlantCatalog.all().size(), applications.size());
        for (var application : applications) {
            assertEquals(10, application.development().generations().size(), application.id());
            assertEquals(application.powerPlant(), application.development().generation(1).powerPlant(), application.id());
            for (int level = 1; level <= 10; level++)
                assertEquals(level, application.development().generation(level).level(), application.id());
        }
    }

    @Test void antimatterReactorProgressionImprovesEfficiencyAndRequiresMatchingMaterialGrades() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), MaterialGradePolicy.catalog());
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> "antimatter_power_app".equals(candidate.id())).findFirst().orElseThrow();
        var materials = MaterialGradePolicy.catalog();
        assertEquals(10, application.development().generations().size());
        double previousFuelRate = Double.POSITIVE_INFINITY;
        double previousConstructionMass = 0;
        for (int level = 1; level <= 10; level++) {
            var generation = application.development().generation(level);
            var plant = generation.powerPlant();
            var bill = generation.size(1).materialsKg();
            String electronics = level == 1 ? "electronics" : "electronics_l" + level;
            String computers = level == 1 ? "electronic_computers" : "electronic_computers_l" + level;

            assertEquals(50000, plant.kwPerTier());
            if (level == 1) assertEquals(1.0, plant.fuelKgPerTierDay());
            else assertEquals(com.spaceconquest.engine.PhysicalUnitRounding.kilograms(previousFuelRate / 1.05),
                    plant.fuelKgPerTierDay(), 1e-9);
            assertEquals(level, MaterialGradePolicy.minimumGrade(electronics, materials));
            assertEquals(level, MaterialGradePolicy.minimumGrade(computers, materials));
            assertTrue(bill.containsKey(electronics));
            assertTrue(bill.containsKey(computers));
            assertTrue(bill.containsKey("antimatter_containment_cell"));
            assertTrue(bill.containsKey("superconducting_cuprates"));
            assertTrue(bill.containsKey("radiation_hardened_semiconductors"));
            assertTrue(bill.containsKey("refined_tungsten"));
            assertEquals(bill, plant.constructionMaterialsKg());
            int requiredToolLevel = level - 1;
            assertTrue(generation.size(1).equipment().stream().anyMatch(equipment -> equipment.minimumLevel() >= requiredToolLevel));
            double constructionMass = bill.values().stream().mapToDouble(Double::doubleValue).sum();
            assertTrue(constructionMass > previousConstructionMass);
            previousFuelRate = plant.fuelKgPerTierDay();
            previousConstructionMass = constructionMass;
        }
    }

    @Test void fissionAndFusionPowerHaveTenSequentialFuelEfficiencyGenerations() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(application -> Set.of("nuclear_power_app", "fusion_power_app").contains(application.id()))
                .toList();
        assertEquals(2, applications.size());
        for (var application : applications) {
            var generations = application.development().generations();
            assertEquals(10, generations.size(), application.id());
            assertEquals(application.powerPlant(), application.development().generation(1).powerPlant());
            double previousFuelRate = Double.POSITIVE_INFINITY;
            double previousResearchCost = 0;
            for (int level = 1; level <= 10; level++) {
                var generation = application.development().generation(level);
                assertTrue(generation.powerPlant().fuelKgPerTierDay() <= previousFuelRate, application.id());
                assertTrue(generation.researchPoints() > previousResearchCost, application.id());
                assertEquals(level - 1, generation.sizes().get(1).equipment().getFirst().minimumLevel());
                if (level > 1) {
                    assertEquals(level - 1, generation.researchRequirements().get(application.id()));
                    assertEquals(level, generation.constructionRequirements().get(application.id()));
                    assertEquals(level, generation.productRequirements().get(application.id()));
                }
                previousFuelRate = generation.powerPlant().fuelKgPerTierDay();
                previousResearchCost = generation.researchPoints();
            }
        }
    }

    @Test void solarPowerAndOrbitalArraysHaveTenResearchableOutputGrades() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), MaterialGradePolicy.catalog());
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> "solar_power".equals(candidate.id())).findFirst().orElseThrow();
        var panelProduction = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> "solar_panel_manufacturing".equals(candidate.id())).findFirst().orElseThrow();
        var electronicsProduction = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> "electronics".equals(candidate.id())).findFirst().orElseThrow();
        var templates = com.spaceconquest.engine.ship.ShipyardTechnology.allStationModuleTemplates();
        var solarSystem = DataModelLoader.loadSolarSystem("sol");
        var materials = MaterialGradePolicy.catalog();
        double mercuryFactor = SolarRadiation.factor(solarSystem, solarSystem.planets().stream()
                .filter(planet -> "mercury".equals(planet.id())).findFirst().orElseThrow().distance());
        assertEquals(10, application.development().generations().size());
        assertEquals(10, panelProduction.development().generations().size());
        double[] panelEfficienciesPercent = {20, 28, 38, 48, 56, 63, 68, 76, 84, 90};
        double previousPlantOutput = 0;
        for (int level = 1; level <= 10; level++) {
            int currentLevel = level;
            var generation = application.development().generation(level);
            var panelGeneration = panelProduction.development().generation(level);
            var plant = generation.powerPlant();
            String panelStock = level == 1 ? "photovoltaic_panel_stock" : "photovoltaic_panel_stock_l" + level;
            int electronicsLevel = (level + 1) / 2;
            String electronics = electronicsLevel == 1 ? "electronics" : "electronics_l" + electronicsLevel;
            double panelEfficiencyRatio = panelEfficienciesPercent[level - 1] / panelEfficienciesPercent[0];
            assertEquals(Math.round(6000 * panelEfficiencyRatio), plant.kwPerTier());
            assertTrue(plant.kwPerTier() > previousPlantOutput);
            assertEquals(electronicsLevel, MaterialGradePolicy.minimumGrade(electronics, MaterialGradePolicy.catalog()));
            assertEquals(level, MaterialGradePolicy.minimumGrade(panelStock, materials));
            assertEquals("photovoltaic_panels", materials.stream().filter(material -> panelStock.equals(material.id()))
                    .findFirst().orElseThrow().gradeFamily());
            assertEquals(electronicsLevel, panelGeneration.researchRequirements().get("electronics"));
            assertEquals(electronicsLevel, panelGeneration.constructionRequirements().get("electronics"));
            assertEquals(electronicsLevel, panelGeneration.productRequirements().get("electronics"));
            String requiredElectronicsStock = electronicsLevel == 1 ? "electronics" : "electronics_l" + electronicsLevel;
            assertEquals(electronicsLevel, MaterialGradePolicy.minimumGrade(requiredElectronicsStock, materials));
            assertTrue(electronicsProduction.development().generation(electronicsLevel).recipe().outputsKg()
                    .containsKey(requiredElectronicsStock));
            assertEquals(25.0 * level, panelGeneration.sizes().get(1).materialsKg().get(requiredElectronicsStock));
            assertEquals(25.0 * level,
                    panelGeneration.recipe().factory().constructionMaterialsKg().get(requiredElectronicsStock));
            var electronicsRecovery = panelGeneration.constructionRecoveryProfiles().get(requiredElectronicsStock);
            assertEquals(Map.of(requiredElectronicsStock, 0.8), electronicsRecovery.outputsKgPerInputKg());
            assertEquals(0.2, electronicsRecovery.residualKgPerInputKg(), 1e-9);
            assertFalse(panelGeneration.productRequirements().containsKey("electronic_computers"));
            assertFalse(panelGeneration.recipe().inputsKg().containsKey("electronics"));
            assertFalse(panelGeneration.recipe().inputsKg().containsKey("electronic_computers"));
            assertEquals(panelGeneration.recipe().inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                    panelGeneration.recipe().outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-6);
            assertEquals(level - 1, panelGeneration.sizes().get(1).equipment().getFirst().minimumLevel());
            assertTrue(panelGeneration.recipe().outputsKg().containsKey(panelStock));
            assertEquals(level, generation.productRequirements().get("solar_panel_manufacturing"));
            assertEquals("photovoltaic_panels", plant.outputMaterialGradeFamilyId());
            assertEquals(level, plant.outputReferenceGrade());
            assertEquals(6000 * panelEfficiencyRatio, plant.outputKwByMaterialGrade().get(level), 1e-9);
            assertTrue(generation.size(1).materialsKg().containsKey(panelStock));
            assertTrue(generation.size(1).materialsKg().containsKey(electronics));
            assertEquals(electronicsLevel, generation.researchRequirements().get("electronics"));
            assertEquals(electronicsLevel, generation.constructionRequirements().get("electronics"));
            assertEquals(electronicsLevel, generation.productRequirements().get("electronics"));
            assertFalse(generation.researchRequirements().containsKey("electronic_computers"));
            assertFalse(generation.constructionRequirements().containsKey("electronic_computers"));
            assertFalse(generation.productRequirements().containsKey("electronic_computers"));
            assertEquals(35.0 * level, generation.size(1).materialsKg().get(electronics));
            assertEquals(35.0 * level, plant.constructionMaterialsKg().get(electronics));
            assertFalse(generation.size(1).materialsKg().keySet().stream()
                    .anyMatch(materialId -> materialId.startsWith("electronic_computers")));
            var plantElectronicsRecovery = generation.constructionRecoveryProfiles().get(electronics);
            assertEquals(Map.of(electronics, 0.8), plantElectronicsRecovery.outputsKgPerInputKg());
            assertEquals(0.2, plantElectronicsRecovery.residualKgPerInputKg(), 1e-9);
            assertTrue(generation.size(1).equipment().stream()
                    .anyMatch(equipment -> equipment.minimumLevel() >= currentLevel - 1));
            var template = templates.get(level == 1 ? "orbital_solar_array" : "orbital_solar_array_l" + level);
            assertNotNull(template);
            assertEquals(level, template.minimumApplicationGeneration());
            assertEquals("solar_panel_manufacturing", template.requiredApplicationId());
            assertEquals(500 * panelEfficiencyRatio, template.module().powerOutputKw(), 1e-9);
            assertTrue(template.constructionMaterialsKg().containsKey(panelStock));
            var installedOrbitalArray = template.module().withInstalledMaterialSources(
                    Map.of(panelStock, template.constructionMaterialsKg().get(panelStock)));
            assertEquals(template.module().powerOutputKw(), installedOrbitalArray.effectivePowerOutputKw(), 1e-9);
            int mountElectronicsLevel = (level + 1) / 2;
            String mountElectronicsId = mountElectronicsLevel == 1
                    ? "electronics" : "electronics_l" + mountElectronicsLevel;
            assertTrue(template.constructionMaterialsKg().containsKey(mountElectronicsId));
            assertFalse(template.constructionMaterialsKg().keySet().stream()
                    .anyMatch(materialId -> materialId.startsWith("electronic_computers")));
            assertEquals(template.module().dryMassKg(), template.constructionMaterialsKg().values()
                    .stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
            previousPlantOutput = plant.kwPerTier();
        }
        double firstGradeModules = Math.ceil(10000000 / (templates.get("orbital_solar_array").module().powerOutputKw()
                * mercuryFactor));
        double topGradeModules = Math.ceil(10000000 / (templates.get("orbital_solar_array_l10").module().powerOutputKw()
                * mercuryFactor));
        assertTrue(firstGradeModules >= 2900);
        assertTrue(topGradeModules >= 600);
        assertTrue(topGradeModules <= 700);
        assertTrue(topGradeModules < firstGradeModules);
    }

    @Test void installedPanelGradesSetActualSurfaceAndOrbitalSolarOutput() {
        var plant = PowerPlantCatalog.find("solar_power");
        var installation = new FactoryInstallation(1, 1, List.of(), List.of())
                .withInstalledMaterialSources(Map.of("photovoltaic_panel_stock_l10", 100_000.0));
        var equipment = new ProductionEquipment("solar", "GENERATION", 144_000, 100,
                "technician", 0, 1, 1, installation);
        var facility = new IndustrialFacility("solar", "earth", "solar_power", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0, equipment);
        assertEquals(27_000, PowerPlantCatalog.effectiveKwPerTier(plant, facility), 1e-9);

        var template = com.spaceconquest.engine.ship.ShipyardTechnology.allStationModuleTemplates()
                .get("orbital_solar_array");
        var module = template.module().withInstalledMaterialSources(
                Map.of("photovoltaic_panel_stock_l10", 2_000.0));
        assertEquals(2_250, module.effectivePowerOutputKw(), 1e-9);
    }

    @Test void solarPlantOutputUsesItsReferencePanelGradeWithoutDoubleScaling() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(candidate -> "solar_power".equals(candidate.id())).findFirst().orElseThrow();
        for (int level = 1; level <= 10; level++) {
            var plant = application.development().generation(level).powerPlant();
            String panelStock = level == 1 ? "photovoltaic_panel_stock" : "photovoltaic_panel_stock_l" + level;
            var installation = new FactoryInstallation(1, 1, List.of(), List.of())
                    .withInstalledMaterialSources(Map.of(panelStock, plant.constructionMaterialsKg().get(panelStock)));
            var equipment = new ProductionEquipment("solar-gen-" + level, "GENERATION", 1, 1,
                    "technician", 0, 1, 1, installation);
            var facility = new IndustrialFacility("solar-" + level, "earth", "solar_power", "owner",
                    IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0, equipment);

            assertEquals(level, plant.outputReferenceGrade());
            assertEquals(plant.kwPerTier(), PowerPlantCatalog.effectiveKwPerTier(plant, facility), 1e-9);
        }
    }

    @Test void panelFactoryOperationRequiresItsElectronicsGeneration() {
        var installation = new FactoryInstallation(3, 1,
                List.of(new FactoryInstallation.Machine("metalworking_tools_l2", "metalworking", 2, 200)), List.of());
        var equipment = new ProductionEquipment("panel-line-l3", "PROCESSING", 400, 400,
                "industrial_worker", 0, 1, 1, installation);
        var facility = new IndustrialFacility("panel-factory", "earth", "solar_panel_manufacturing", "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 400, "industrial_worker", false, 0, equipment);
        var electronicsLevelOne = GameState.builder().developmentKnowledge(new DevelopmentKnowledge(Map.of(
                "owner", Map.of("solar_panel_manufacturing", 3, "electronics", 1)))).build();
        var electronicsLevelTwo = GameState.builder().developmentKnowledge(new DevelopmentKnowledge(Map.of(
                "owner", Map.of("solar_panel_manufacturing", 3, "electronics", 2)))).build();

        assertFalse(DevelopedFactory.canOperate(electronicsLevelOne, facility));
        assertTrue(DevelopedFactory.canOperate(electronicsLevelTwo, facility));
    }

    @Test void solarPlantDecommissionRoutesPanelsIntoEndOfLifeFeedstock() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream())
                .filter(item -> "solar_power".equals(item.id())).findFirst().orElseThrow();
        for (int level = 1; level <= 10; level++) {
            String panelStock = level == 1 ? "photovoltaic_panel_stock" : "photovoltaic_panel_stock_l" + level;
            var profile = application.development().generation(level).constructionRecoveryProfiles().get(panelStock);

            assertNotNull(profile, "grade " + level + " panels need an end-of-life route");
            assertEquals(Map.of("used_photovoltaic_panel_stock", 1.0), profile.outputsKgPerInputKg());
            assertEquals(0.0, profile.residualKgPerInputKg(), 1e-9);
            assertEquals(1.0, profile.outputsKgPerInputKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum() + profile.residualKgPerInputKg(), 1e-9);
        }
    }

    @Test void photovoltaicPanelRecyclingUsesApplicationDefinedMechanicalRecovery() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream()).toList();
        var application = applications.stream().filter(item -> "photovoltaic_panel_recycling".equals(item.id()))
                .findFirst().orElseThrow();
        var recipe = application.productionRecipe();
        assertNotNull(recipe);
        assertNotNull(IndustryRecipeCatalog.find(application.id()));
        assertEquals("used_photovoltaic_panel_stock", recipe.refineryProcess().defaultFeedstock());
        assertEquals(List.of("glass_cullet", "photovoltaic_cell_recyclate", "aluminum_scrap", "copper_scrap"),
                recipe.refineryProcess().products());
        assertTrue(recipe.refineryProcess().profiles().getFirst().recoveryFractions().values()
                .stream().allMatch(fraction -> fraction > 0 && fraction <= 1));
        assertEquals(recipe, application.development().generation(1).recipe());
        assertTrue(recipe.factory().byproductMaterialIds().isEmpty(),
                "each recovered panel stream should be able to trigger demand-driven recycling");

        var materials = DataModelLoader.loadMaterials().stream().collect(java.util.stream.Collectors.toMap(
                Material::id, Material::composition, (first, duplicate) -> first));
        assertEquals(materials.get("photovoltaic_panel_stock"), materials.get("used_photovoltaic_panel_stock"));

        var work = ProductionWork.initialEquipment(application.id());
        var facility = new IndustrialFacility("recycler", "world", application.id(), "owner",
                IndustrialFacility.PUBLIC_STATE, 1, work.referenceOperators(), work.operatorProfession(), false, 0);
        var plan = RefineryProcess.plan(GameState.builder().build(), facility, RefineryState.empty());
        double recovered = plan.recipe().outputsKg().values().stream().mapToDouble(Double::doubleValue).sum();
        assertEquals(1000, recovered + plan.residuePerBatch().massKg(), 1e-6);
        assertEquals(639.5939, plan.recipe().outputsKg().get("glass_cullet"), 0.001);
        assertTrue(plan.recipe().outputsKg().get("aluminum_scrap") > 125.0);
        assertEquals(28.9340, plan.recipe().outputsKg().get("copper_scrap"), 0.001);
        assertEquals(31.9797, plan.recipe().outputsKg().get("photovoltaic_cell_recyclate"), 0.001);
        assertEquals(Map.of("Al", 6.8103337064, "Ag", 1.5551762036, "Pb", 0.0440021561,
                "Si", 91.5904879339), materials.get("photovoltaic_cell_recyclate"));
        assertTrue(plan.residuePerBatch().elementsKg().getOrDefault("Ag", 0.0) > 0
                        && plan.residuePerBatch().elementsKg().getOrDefault("Pb", 0.0) > 0,
                "unrecovered cell metals should remain in tracked tailings");
        assertTrue(plan.residuePerBatch().elementsKg().getOrDefault("Si", 0.0) > 0,
                "mechanical recovery should retain silicon for a later recovery route");
        assertTrue(plan.residuePerBatch().elementsKg().getOrDefault("C", 0.0) > 0
                        && plan.residuePerBatch().elementsKg().getOrDefault("H", 0.0) > 0,
                "polymer elements should remain in tracked tailings");
        assertTrue(recovered > 0);
        assertTrue(plan.residuePerBatch().massKg() > 0, "unrecovered panel fractions should be retained as tailings");
    }

    @Test void photovoltaicCellPurificationUsesChemicalInputsAndRetainsProcessLosses() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream()).toList();
        var application = applications.stream()
                .filter(item -> "photovoltaic_cell_silicon_purification".equals(item.id())).findFirst().orElseThrow();
        var panelManufacturing = applications.stream()
                .filter(item -> "solar_panel_manufacturing".equals(item.id())).findFirst().orElseThrow();
        var recipe = application.productionRecipe();
        assertFalse(recipe.factory().byproductMaterialIds().contains("silicon"),
                "silicon demand should schedule purification while the other recovered metals remain coproducts");
        assertEquals(Map.of("photovoltaic_cell_recyclate", 1000.0, "caustic_soda", 302.0,
                "nitric_acid", 10.0, "purified_phosphoric_acid", 10.0, "hydrochloric_acid", 5.25),
                recipe.inputsKg());
        assertEquals(Map.of("silicon", 915.8, "aluminum_hydroxide", 194.64,
                "silver_chloride", 20.64, "lead_oxide", 0.474), recipe.outputsKg());
        assertEquals(Map.of("silicon", 0.999885, "aluminum_hydroxide", 0.9887,
                "silver_chloride", 0.999, "lead_oxide", 1.0),
                recipe.refineryProcess().profiles().getFirst().recoveryFractions());

        var work = ProductionWork.initialEquipment(application.id());
        var facility = new IndustrialFacility("cell-purifier", "world", application.id(), "owner",
                IndustrialFacility.PUBLIC_STATE, 1, work.referenceOperators(), work.operatorProfession(), false, 0);
        var plan = RefineryProcess.plan(GameState.builder().build(), facility, RefineryState.empty());

        assertEquals(1327.25, plan.intakePerBatch().massKg(), 1e-6);
        assertEquals(915.8, plan.recipe().outputsKg().get("silicon"), 0.01);
        assertTrue(plan.recipe().outputsKg().get("aluminum_hydroxide") > 190);
        assertTrue(plan.recipe().outputsKg().get("silver_chloride") > 20);
        assertTrue(plan.recipe().outputsKg().get("lead_oxide") > 0.4);
        assertTrue(plan.residuePerBatch().massKg() > 180);
        assertTrue(plan.residuePerBatch().elementsKg().getOrDefault("Ag", 0.0) > 0);
        assertEquals(0, plan.residuePerBatch().elementsKg().getOrDefault("Pb", 0.0), 1e-6);
        for (int level = 1; level <= 10; level++)
            assertTrue(panelManufacturing.development().generation(level).recipe().inputsKg().containsKey("silicon"),
                    "recovered silicon must remain a usable panel-production input at every generation");
    }

    @Test void photovoltaicCellMetalProductsHaveBalancedRoutesIntoExistingMetalChains() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream()
                .flatMap(technology -> technology.applications().stream()).toList();
        var materials = new TreeMap<String, Material>();
        DataModelLoader.loadMaterials().forEach(material -> materials.put(material.id(), material));
        var aluminum = applications.stream()
                .filter(item -> "photovoltaic_aluminum_hydroxide_calcination".equals(item.id()))
                .findFirst().orElseThrow();
        var silver = applications.stream()
                .filter(item -> "photovoltaic_silver_chloride_reduction".equals(item.id()))
                .findFirst().orElseThrow();
        var lead = applications.stream()
                .filter(item -> "photovoltaic_lead_oxide_reduction".equals(item.id()))
                .findFirst().orElseThrow();
        var zinc = applications.stream()
                .filter(item -> "photovoltaic_zinc_chloride_electrolysis".equals(item.id()))
                .findFirst().orElseThrow();
        assertTrue(aluminum.productionRecipe().outputsKg().containsKey("alumina"));
        assertTrue(aluminum.productionRecipe().factory().byproductMaterialIds().contains("photovoltaic_calcination_vapor"));
        assertTrue(materials.get("photovoltaic_calcination_vapor").isGas(),
                "orbital gas reclamation should recognize calcination vapor as capturable gas");
        assertTrue(silver.productionRecipe().outputsKg().containsKey("silver"));
        assertTrue(silver.productionRecipe().outputsKg().containsKey("zinc_chloride"));
        assertTrue(lead.productionRecipe().outputsKg().containsKey("lead_bullion"));
        assertEquals(Map.of("zinc_chloride", 1000.0), zinc.productionRecipe().inputsKg());
        assertEquals(Map.of("refined_zinc", 383.84, "chlorine_gas", 416.16, "zinc_chloride", 200.0),
                zinc.productionRecipe().outputsKg());
        assertEquals(10, zinc.development().generations().size());
        double previousRecovery = 0;
        double previousEnergy = Double.POSITIVE_INFINITY;
        for (int level = 1; level <= 10; level++) {
            var generation = zinc.development().generation(level);
            var generationRecipe = generation.recipe();
            double recoveredZn = generationRecipe.outputsKg().get("refined_zinc");
            double energy = generationRecipe.work().energyKwhPerBatch();
            assertTrue(recoveredZn > previousRecovery, "zinc recovery should rise with electrolysis generation");
            assertTrue(energy < previousEnergy, "electrolysis energy should fall with generation");
            assertEquals(level - 1, generation.equipment().getFirst().minimumLevel(),
                    "electrolysis factory should use the established N-1 machine-tool requirement");
            var generationBalance = new TreeMap<String, Double>();
            generationRecipe.inputsKg().forEach((materialId, kg) ->
                    addElements(generationBalance, materials.get(materialId), kg));
            generationRecipe.outputsKg().forEach((materialId, kg) ->
                    addElements(generationBalance, materials.get(materialId), -kg));
            for (var balance : generationBalance.entrySet())
                assertEquals(0, balance.getValue(), 1e-6,
                        "electrolysis generation " + level + " must conserve " + balance.getKey());
            previousRecovery = recoveredZn;
            previousEnergy = energy;
        }
        assertTrue(applications.stream().filter(item -> "aluminum_refining".equals(item.id())).findFirst()
                .orElseThrow().productionRecipe().inputsKg().containsKey("alumina"));
        assertTrue(applications.stream().filter(item -> "lead_refining".equals(item.id())).findFirst()
                .orElseThrow().productionRecipe().inputsKg().containsKey("lead_bullion"));
        assertTrue(applications.stream().filter(item -> "zinc_oxide_production".equals(item.id())).findFirst()
                .orElseThrow().productionRecipe().inputsKg().containsKey("refined_zinc"));
        assertTrue(applications.stream().filter(item -> "hydrogen_chloride_synthesis".equals(item.id())).findFirst()
                .orElseThrow().productionRecipe().inputsKg().containsKey("chlorine_gas"));
        assertTrue(applications.stream().filter(item -> "chlorine_liquefaction".equals(item.id())).findFirst()
                .orElseThrow().productionRecipe().inputsKg().containsKey("chlorine_gas"));
        for (var application : List.of(aluminum, silver, lead, zinc)) {
            var elementBalance = new TreeMap<String, Double>();
            application.productionRecipe().inputsKg().forEach((materialId, kg) -> addElements(elementBalance, materials.get(materialId), kg));
            application.productionRecipe().outputsKg().forEach((materialId, kg) -> addElements(elementBalance, materials.get(materialId), -kg));
            elementBalance.forEach((element, kg) -> assertEquals(0, kg, 1e-6,
                    application.id() + " must conserve " + element));
        }
    }

    @Test void photovoltaicMetalRecoveryPassesIntermediateStocksThroughTheLocalMarket() throws Exception {
        var technologies = DataModelLoader.loadTechnologies();
        var applications = technologies.stream().flatMap(technology -> technology.applications().stream()).toList();
        var knowledge = new ArrayList<String>();
        technologies.forEach(technology -> {
            knowledge.add(technology.id());
            technology.applications().forEach(application -> knowledge.add(application.id()));
        });
        String body = DataModelLoader.loadSolarSystems().getFirst().planets().getFirst().id();
        var selected = List.of("photovoltaic_silver_chloride_reduction", "photovoltaic_zinc_chloride_electrolysis");
        var facilities = new ArrayList<IndustrialFacility>();
        var workers = new HashMap<String, Integer>();
        var recipes = new ArrayList<IndustryRecipeCatalog.Recipe>();
        for (String applicationId : selected) {
            var application = applications.stream().filter(candidate -> applicationId.equals(candidate.id()))
                    .findFirst().orElseThrow();
            var recipe = application.productionRecipe();
            recipes.add(recipe);
            var work = ProductionWork.initialEquipment(applicationId);
            String facilityId = applicationId + "-facility";
            var installation = new FactoryInstallation(1, 1, List.of(), List.of());
            if (application.development() != null) {
                var generation = application.development().generation(1);
                var tools = DataModelLoader.loadMaterials().stream()
                        .filter(material -> material.equipment() != null
                                && generation.equipment().stream().anyMatch(need ->
                                need.type().equals(material.equipment().type())
                                        && material.equipment().level() >= need.minimumLevel()))
                        .findFirst().orElseThrow();
                var need = generation.equipment().getFirst();
                installation = new FactoryInstallation(1, 1,
                        List.of(new FactoryInstallation.Machine(tools.id(), need.type(),
                                tools.equipment().level(), need.quantityKg())), List.of());
            }
            var facility = new IndustrialFacility(facilityId, body, applicationId, "corp",
                    IndustrialFacility.PRIVATE_CORPORATE, 1, work.referenceOperators(),
                    work.operatorProfession(), false, 0);
            if (application.development() != null)
                facility = new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(),
                        facility.ownerEntityId(), facility.ownershipType(), facility.tier(), facility.allocatedWorkers(),
                        facility.workerProfessionId(), false, 0,
                        recipe.work().equipment().withInstallation(installation));
            facilities.add(facility);
            workers.put(facilityId, recipe.workersPerBatch());
        }
        var materialIds = new TreeSet<String>();
        recipes.forEach(recipe -> {
            materialIds.addAll(recipe.inputsKg().keySet());
            materialIds.addAll(recipe.outputsKg().keySet());
        });
        var openingStock = Map.of("silver_chloride", 1000.0, "refined_zinc", 228.1586428297);
        var orders = new HashMap<String, MarketOrder>();
        for (String materialId : materialIds)
            orders.put(materialId, new MarketOrder(materialId, openingStock.getOrDefault(materialId, 0.0),
                    1e8, com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(materialId), 0));
        double openingWeight = openingStock.values().stream().mapToDouble(Double::doubleValue).sum();
        var hub = new CommercialHub("local-hub", body, 0, 100_000, openingWeight, 10, orders);
        var empire = new Empire("empire", "Empire", "human", "Individualist", 0, 0,
                List.of(), List.of(), Map.of(), knowledge, List.of());
        var corporation = new Corporation("corp", "Corporation", "empire", body, "INDUSTRY", 1e12,
                facilities.stream().map(IndustrialFacility::id).toList(), List.of(), List.of());
        var development = com.spaceconquest.engine.technology.DevelopmentKnowledge.empty()
                .learn("empire", "photovoltaic_zinc_chloride_electrolysis", 1);
        var state = GameState.builder().empires(List.of(empire)).corporations(List.of(corporation))
                .industrialFacilities(facilities).commercialHubs(List.of(hub))
                .developmentKnowledge(development)
                .marketAccounts(List.of(new com.spaceconquest.engine.economy.MarketAccount("local-hub", 1e12))).build();

        var result = new IndustryMarketProcessor().process(state, workers, Map.of());

        var silverAccount = result.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(selected.get(0) + "-facility")).findFirst().orElseThrow();
        var zincAccount = result.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(selected.get(1) + "-facility")).findFirst().orElseThrow();
        assertEquals(475.5286428297, silverAccount.producedKg().get("zinc_chloride"), 1e-6);
        assertEquals(182.5269142636, zincAccount.producedKg().get("refined_zinc"), 1e-6,
                "silver recovery should provide only the zinc chloride available for electrolysis");
        assertEquals(197.896, zincAccount.producedKg().get("chlorine_gas"), 1e-6);
        assertEquals(95.1057285659, zincAccount.producedKg().get("zinc_chloride"), 1e-6,
                "unconverted zinc chloride should return to local stock for another pass");
        var stock = result.hubs().getFirst().activeOrders();
        assertEquals(95.1057285659, stock.get("zinc_chloride").supplyKg(), 1e-6,
                "the electrolyzer should buy the silver-recovery intermediate and resell unconverted feed locally");
        assertEquals(182.5269142636, stock.get("refined_zinc").supplyKg(), 1e-6,
                "recovered zinc should return to local stock for downstream consumers");
        assertEquals(197.896, stock.get("chlorine_gas").supplyKg(), 1e-6,
                "electrolysis chlorine should enter the same local market for chemical consumers");

        var nextDay = state.toBuilder().turn(1).empires(result.empires()).corporations(result.corporations())
                .commercialHubs(result.hubs()).marketAccounts(result.marketAccounts())
                .industryAccounts(result.industryAccounts()).build();
        var nextResult = new IndustryMarketProcessor().process(nextDay, workers, Map.of());
        var nextZincAccount = nextResult.industryAccounts().stream()
                .filter(account -> account.facilityId().equals(selected.get(1) + "-facility")).findFirst().orElseThrow();
        assertEquals(19.0211457129, nextZincAccount.producedKg().get("zinc_chloride"), 1e-6,
                "the next tick should consume the retained chloride automatically and leave only its next-pass remainder");
        assertEquals(19.0211457129, nextResult.hubs().getFirst().activeOrders().get("zinc_chloride").supplyKg(), 1e-6);
    }

    private static void addElements(Map<String, Double> balance, Material material, double kg) {
        assertNotNull(material, "recipe references a material with no elemental assay");
        material.composition().forEach((element, percent) ->
                balance.merge(element, kg * percent / 100, Double::sum));
    }
}
