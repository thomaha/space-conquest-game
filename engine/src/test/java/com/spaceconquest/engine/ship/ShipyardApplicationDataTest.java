package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.scenario.OpeningIndustryDefinition;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShipyardApplicationDataTest {
    @Test void hullApplicationsDefineMaximumShipArmorThickness() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                .filter(application -> application.hullTechnology() != null)
                .collect(java.util.stream.Collectors.toMap(application -> application.id(), application -> application));
        assertEquals(10.0, applications.get("spacecraft").hullTechnology().maximumArmorThicknessCm());
        assertEquals(20.0, applications.get("large_hull_engineering").hullTechnology().maximumArmorThicknessCm());
    }
    @Test void applicationsSupplyModuleStaffPowerAndPhysicalConstructionBills() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream().flatMap(tech -> tech.applications().stream())
                .filter(app -> app.id().equals("space_stations")).findFirst().orElseThrow();
        var capability = application.shipyardTechnology().yards().get(StationModule.TYPE_SHIPYARD_GRID);
        assertEquals(capability, ShipyardTechnology.yard(StationModule.TYPE_SHIPYARD_GRID));
        var module = capability.module(StationModule.TYPE_SHIPYARD_GRID);
        assertEquals(capability.workers(), module.requiredWorkers()); assertEquals(capability.powerDrawKw(), module.powerDrawKw());
        assertEquals(capability.dryMassKg(), module.dryMassKg()); assertEquals(capability.slots(), module.slotSize());
        assertTrue(capability.materialsKg().get("refined_iron") > 0);
        assertEquals("space_stations", ShipyardTechnology.application(StationModule.TYPE_CAPITAL_SLIPWAY));
        assertEquals("orbital_drydocks", ShipyardTechnology.yardUnlockApplication(StationModule.TYPE_SHIPYARD_GRID));
        assertEquals("orbital_drydocks", ShipyardTechnology.yardUnlockApplication(StationModule.TYPE_CAPITAL_SLIPWAY));
        assertNotNull(DataModelLoader.loadTechnologies().stream().flatMap(tech -> tech.applications().stream())
                .filter(app -> app.id().equals("orbital_drydocks")).findFirst().orElseThrow()
                .shipyardTechnology().yardUnlockApplications().get(StationModule.TYPE_SHIPYARD_GRID));
        assertEquals(capability.baseComplexity(), ShipManufacturingCapacity.limit(StationModule.TYPE_SHIPYARD_GRID, 1));
        var launchApplication = DataModelLoader.loadTechnologies().stream().flatMap(tech -> tech.applications().stream())
                .filter(app -> app.id().equals("launch_facilities")).findFirst().orElseThrow();
        var surface = launchApplication.shipyardTechnology().yards().get("surface_shipyard");
        assertEquals("launch_facilities", ShipyardTechnology.application("surface_shipyard"));
        assertEquals(surface.baseComplexity() + 3 * surface.complexityPerTier(), ShipManufacturingCapacity.limit("surface_shipyard", 4));
    }
    @Test void orbitalAssemblyApplicationProducesTheLaunchableStationConstructionModule() throws Exception {
        var application = DataModelLoader.loadTechnologies().stream().flatMap(tech -> tech.applications().stream())
                .filter(app -> app.id().equals("orbital_station_assembly")).findFirst().orElseThrow();
        var recipe = application.productionRecipe();
        assertEquals(Map.of("mod_orbital_construction_module", 5000.0), recipe.outputsKg());
        assertEquals(Map.of("formed_ship_structure", 3000.0, "steel", 1200.0, "refined_copper", 500.0,
                "electronics", 200.0, "electronic_computers", 100.0), recipe.inputsKg());
        assertEquals(recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        var capability = application.shipyardTechnology().yards().get(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        assertNotNull(capability);
        assertEquals("orbital_station_assembly", ShipyardTechnology.application(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY));
        assertEquals(Map.of("mod_orbital_construction_module", 5000.0), capability.materialsKg());
        assertEquals(1.0, capability.orbitalConstructionWorkMultiplier());
        var module = capability.module(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        assertEquals("One-shot temporary orbital construction yard", module.name());
        assertEquals(5000, module.dryMassKg(), 1e-9);
        assertEquals(50, module.requiredWorkers());
        assertEquals(50, module.powerDrawKw(), 1e-9);
        var reusable = DataModelLoader.loadTechnologies().stream().flatMap(tech -> tech.applications().stream())
                .filter(app -> app.id().equals(ShipyardTechnology.REUSABLE_ORBITAL_CONSTRUCTION_APPLICATION))
                .findFirst().orElseThrow();
        assertEquals(Map.of("mod_reusable_orbital_construction_module", 6000.0),
                reusable.productionRecipe().outputsKg());
        assertEquals(ShipyardTechnology.REUSABLE_ORBITAL_CONSTRUCTION_APPLICATION,
                ShipyardTechnology.application(StationModule.TYPE_COMPONENT_ASSEMBLY));
        assertEquals(Map.of("mod_reusable_orbital_construction_module", 6000.0),
                ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY).materialsKg());
        var blueprint = ShipyardTechnology.stationBlueprint("standard_orbital_station");
        assertNotNull(blueprint);
        assertEquals("Standard orbital station", blueprint.name());
        assertEquals(26, blueprint.occupiedSlots());
        assertEquals(100, blueprint.maximumFrameSlots(1));
        assertEquals(1150, blueprint.maximumFrameSlots(7));
        assertEquals(3900, blueprint.maximumFrameSlots(10));
        assertEquals(225, blueprint.maximumFrameSlotsForStructuralIntegrity(120.0));
        assertEquals(1150, blueprint.maximumFrameSlotsForStructuralIntegrity(200.0));
        assertEquals(3900, blueprint.maximumFrameSlotsForStructuralIntegrity(500.0));
        var steelStructure = com.spaceconquest.engine.ship.StationStructuralMaterial
                .chooseForProduction(blueprint, 10, 100);
        assertEquals(100.0, steelStructure.structuralIntegrity());
        var strongerStructure = com.spaceconquest.engine.ship.StationStructuralMaterial
                .chooseForProduction(blueprint, 10, 226);
        assertEquals("formed_carbon_fiber_structure", strongerStructure.id());
        assertEquals(Map.of("steel", 3000.0,
                        "refined_aluminum", 2000.0, "refined_copper", 600.0,
                        "industrial_ceramics", 153.846),
                blueprint.constructionMaterialsKgPerSlot());
        assertEquals("formed_ship_structure", blueprint.defaultStructuralMaterialId());
        assertEquals(6400.0, blueprint.structuralMaterialKgPerSlot());
        assertEquals(100.0, blueprint.armorKgPerSlot());
        assertEquals(100.0, blueprint.constructionWorkDays());
        assertEquals(100.0, blueprint.armorMassKg(1, 5, "steel"));
        assertTrue(blueprint.armorMassKg(1, 5, "titanium_aluminide")
                < blueprint.armorMassKg(1, 5, "steel"));
        assertTrue(blueprint.armorMassKg(1, 5, "inconel_alloy")
                > blueprint.armorMassKg(1, 5, "steel"));
        assertEquals(List.of(StationModule.TYPE_CONTROL, StationModule.TYPE_POWER,
                StationModule.TYPE_HABITATION, StationModule.TYPE_LIFE_SUPPORT), blueprint.modules().stream()
                .map(StationModule::type).toList());
        assertEquals(6, blueprint.modules().stream().filter(stationModule ->
                StationModule.TYPE_HABITATION.equals(stationModule.type())).findFirst().orElseThrow()
                .habitationCapacityResidents());
        var miningStation = ShipyardTechnology.stationBlueprint("asteroid_mining_station");
        assertNotNull(miningStation);
        assertEquals("Asteroid mining station", miningStation.name());
        assertEquals(44, miningStation.occupiedSlots());
        assertEquals(100, miningStation.maximumFrameSlots(1));
        assertEquals(3900, miningStation.maximumFrameSlots(10));
        assertEquals(10, com.spaceconquest.engine.technology.DevelopmentKnowledge
                .definition("orbital_station_assembly").generations().size());
        assertEquals(500.0, com.spaceconquest.engine.technology.DevelopmentKnowledge
                .definition("orbital_station_assembly").generation(10).minimumStructuralMaterialIntegrity());
        var frameDevelopment = com.spaceconquest.engine.technology.DevelopmentKnowledge
                .definition("orbital_station_assembly");
        for (int level = 2; level <= 10; level++) {
            assertTrue(frameDevelopment.generation(level).researchRequirements().isEmpty());
            assertTrue(frameDevelopment.generation(level).alternativeResearchRequirements().isEmpty());
        }
        assertEquals(List.of(StationModule.TYPE_CONTROL, StationModule.TYPE_POWER,
                        StationModule.TYPE_STORAGE, StationModule.TYPE_CIVILIAN_HANGAR, StationModule.TYPE_LOGISTICS),
                miningStation.modules().stream().map(StationModule::type).toList());
        assertEquals(1_250_000.0, miningStation.modules().stream()
                .mapToDouble(StationModule::cargoCapacityKg).sum());
        assertEquals(1_000_000.0, miningStation.modules().stream()
                .filter(item -> StationModule.TYPE_STORAGE.equals(item.type()))
                .mapToDouble(StationModule::cargoCapacityKg).sum());
        var cargoHangar = miningStation.modules().stream()
                .filter(item -> StationModule.TYPE_CIVILIAN_HANGAR.equals(item.type()))
                .findFirst().orElseThrow();
        assertEquals(250_000.0, cargoHangar.cargoCapacityKg());
        assertEquals(100_000.0, cargoHangar.fuelStorageCapacityKg());
        assertEquals(blueprint.modules().getFirst().name(), miningStation.modules().getFirst().name());
        assertEquals(blueprint.modules().getFirst().slotSize(), miningStation.modules().getFirst().slotSize());
        assertEquals(blueprint.modules().get(1).name(), miningStation.modules().get(1).name());
        assertEquals(blueprint.modules().get(1).powerOutputKw(), miningStation.modules().get(1).powerOutputKw());
    }
    @Test void civilianHangarsScaleCargoWhileMilitaryHangarsStaySeparate() {
        var small = ShipyardTechnology.stationModuleTemplate("small_cargo_hangar");
        var medium = ShipyardTechnology.stationModuleTemplate("medium_cargo_hangar");
        var large = ShipyardTechnology.stationModuleTemplate("large_cargo_hangar");
        var military = ShipyardTechnology.stationModuleTemplate("military_hangar");
        assertEquals(StationModule.TYPE_CIVILIAN_HANGAR, small.module().type());
        assertTrue(small.module().cargoCapacityKg() < medium.module().cargoCapacityKg());
        assertTrue(medium.module().cargoCapacityKg() < large.module().cargoCapacityKg());
        assertTrue(small.module().fuelStorageCapacityKg() > 0);
        assertTrue(medium.module().fuelStorageCapacityKg() < large.module().fuelStorageCapacityKg());
        assertEquals(StationModule.TYPE_MILITARY_HANGAR, military.module().type());
        assertEquals(0, military.module().cargoCapacityKg());
        assertEquals(0, military.module().fuelStorageCapacityKg());
        assertEquals("mod_military_hangar", military.combatModuleId());
        assertEquals("mod_military_hangar", military.combatModule().id());
        assertEquals(6.0, military.combatModule().operationalStats().get("hangarCraftCapacity"));
        assertEquals(10_000.0, military.constructionMaterialsKg().get("mod_military_hangar"));
        assertEquals(10_000, small.constructionMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals(20_000, medium.constructionMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals(40_000, large.constructionMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals(40, ShipyardTechnology.shipRefitWorkPerDay(small.module()), 1e-9);
        assertEquals(80, ShipyardTechnology.shipRefitWorkPerDay(medium.module()), 1e-9);
        assertEquals(160, ShipyardTechnology.shipRefitWorkPerDay(large.module()), 1e-9);
        assertEquals(80, ShipyardTechnology.shipRefitWorkPerDay(military.module()), 1e-9);
        assertEquals(5_000_000, ShipyardTechnology.stationModuleTemplate("external_propellant_storage")
                .module().fuelStorageCapacityKg(), 1e-9);
        assertEquals("orbital_station_assembly", ShipyardTechnology.stationModuleApplication("large_cargo_hangar"));
        assertThrows(IllegalArgumentException.class, () -> new StationModule("bad", "Military", StationModule.TYPE_MILITARY_HANGAR,
                1, 1000, 0, 0, Map.of(), "technician", 1, true, 0, 0, 1000));
    }

    @Test void orbitalPowerModulesAreResearchableAndCarryGenerationAndStorageData() {
        var solar = ShipyardTechnology.stationModuleTemplate("orbital_solar_array");
        var storage = ShipyardTechnology.stationModuleTemplate("orbital_power_storage");
        assertNotNull(solar);
        assertNotNull(storage);
        assertEquals(StationModule.TYPE_SOLAR_ARRAY, solar.module().type());
        assertEquals(500, solar.module().powerOutputKw(), 1e-9);
        assertEquals(0, solar.module().powerStorageCapacityKwh(), 1e-9);
        assertTrue(solar.constructionMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum() > 0);
        assertEquals(StationModule.TYPE_POWER, storage.module().type());
        assertEquals(1000, storage.module().powerStorageCapacityKwh(), 1e-9);
        assertEquals("orbital_station_assembly", ShipyardTechnology.stationModuleApplication("orbital_power_storage"));
        assertTrue(storage.constructionMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum() > 0);
        var fission = ShipyardTechnology.stationModuleTemplate("orbital_fission_reactor");
        var thorium = ShipyardTechnology.stationModuleTemplate("orbital_thorium_reactor");
        var fusion = ShipyardTechnology.stationModuleTemplate("orbital_fusion_reactor");
        assertNotNull(thorium);
        assertEquals(10_000, fission.module().powerOutputKw(), 1e-9);
        assertEquals("refined_uranium", fission.module().powerFuelMaterialId());
        assertEquals(10, fission.module().powerFuelKgPerDay(), 1e-9);
        assertEquals(List.of("nuclear_fission"), fission.requiredTechnologies());
        assertEquals("refined_thorium", thorium.module().powerFuelMaterialId());
        assertEquals(10, thorium.module().powerFuelKgPerDay(), 1e-9);
        assertEquals(List.of("thorium_power_app"), thorium.requiredTechnologies());
        assertEquals(3000, thorium.constructionMaterialsKg().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 1e-9);
        assertEquals("orbital_station_assembly",
                ShipyardTechnology.stationModuleApplication("orbital_thorium_reactor"));
        assertEquals(25_000, fusion.module().powerOutputKw(), 1e-9);
        assertEquals("fusion_fuel_pellets", fusion.module().powerFuelMaterialId());
        assertEquals(5, fusion.module().powerFuelKgPerDay(), 1e-9);
        assertEquals(List.of("nuclear_fusion"), fusion.requiredTechnologies());
    }
    @Test void commercialHubHasProductionCostsButNoGoodsStorage() {
        var commerce = ShipyardTechnology.stationModuleTemplate("orbital_commerce_hub");
        assertNotNull(commerce);
        assertEquals(StationModule.TYPE_COMMERCE, commerce.module().type());
        assertEquals(0, commerce.module().cargoCapacityKg());
        assertEquals(0, commerce.module().fuelStorageCapacityKg());
        assertEquals(Map.of("formed_ship_structure", 6511.628, "steel", 3472.868,
                "refined_aluminum", 1953.488, "refined_copper", 1085.271,
                "electronics", 651.163, "electronic_computers", 325.582), commerce.constructionMaterialsKg());
        assertEquals(4.0, commerce.constructionWork());
        assertEquals("orbital_station_assembly", ShipyardTechnology.stationModuleApplication("orbital_commerce_hub"));

        var storage = ShipyardTechnology.stationModuleTemplate("external_ware_storage");
        assertEquals(StationModule.TYPE_STORAGE, storage.module().type());
        assertEquals(500_000.0, storage.module().cargoCapacityKg());
        assertTrue(storage.constructionMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum() > 0);
    }
    @Test void orbitalHabitationAndLifeSupportHaveResearchDefinedBuildCosts() {
        var habitation = ShipyardTechnology.stationModuleTemplate("orbital_habitation_block");
        assertNotNull(habitation);
        assertEquals(StationModule.TYPE_HABITATION, habitation.module().type());
        assertEquals(6, habitation.module().slotSize());
        assertEquals(600, habitation.module().habitationCapacityResidents());
        assertEquals("oxygen", habitation.module().habitationAtmosphereProfileId());
        assertEquals("space_stations", ShipyardTechnology.stationModuleApplication("orbital_habitation_block"));
        assertEquals(100.0, habitation.constructionWork());
        assertEquals(250_000.0, habitation.module().dryMassKg());
        assertEquals(250_000.0, habitation.constructionMaterialsKg().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 1e-9);

        var lifeSupport = ShipyardTechnology.stationModuleTemplate("orbital_life_support");
        assertNotNull(lifeSupport);
        assertEquals(StationModule.TYPE_LIFE_SUPPORT, lifeSupport.module().type());
        assertEquals(600, lifeSupport.module().habitationSupportCapacity());
        assertEquals(120_000, lifeSupport.module().dryMassKg());
        assertEquals("oxygen", lifeSupport.module().habitationAtmosphereProfileId());
        assertEquals("space_stations", ShipyardTechnology.stationModuleApplication("orbital_life_support"));
        assertEquals(60.0, lifeSupport.constructionWork());
        assertEquals(120_000.0, lifeSupport.module().dryMassKg());
        assertEquals(120_000.0, lifeSupport.constructionMaterialsKg().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 1e-9);

        var smallHabitation = ShipyardTechnology.stationModuleTemplate("orbital_habitation_block_small");
        var smallLifeSupport = ShipyardTechnology.stationModuleTemplate("orbital_life_support_small");
        assertEquals(6, smallHabitation.module().habitationCapacityResidents());
        assertEquals(60_000, smallHabitation.module().dryMassKg());
        assertEquals(6, smallLifeSupport.module().habitationSupportCapacity());
        assertEquals(10_000, smallLifeSupport.module().dryMassKg());
    }
    @Test void orbitalFoodProductionModuleHasADataDefinedRatedCapacityAndBuildCost() {
        var food = ShipyardTechnology.stationModuleTemplate("orbital_food_production");
        assertNotNull(food);
        assertEquals(StationModule.TYPE_HYDROPONIC_FOOD, food.module().type());
        assertEquals(12, food.module().slotSize());
        assertEquals(90.0, food.module().foodProductionCapacityKgPerDay(), 1e-9);
        assertEquals(12, food.module().cultivationFacilityCapacitySlots());
        assertEquals("hydroponic_growth_arrays",
                ShipyardTechnology.stationModuleApplication("orbital_food_production"));
        assertEquals(30.0, food.constructionWork());
        assertEquals(24_000.0, food.constructionMaterialsKg().values().stream()
                .mapToDouble(Double::doubleValue).sum(), 1e-9);
    }
    @Test void everyStationModuleConstructionBillMatchesItsDeclaredDryMassAndUsesCatalogMaterials() throws Exception {
        var materialIds = DataModelLoader.loadMaterials().stream().map(material -> material.id())
                .collect(java.util.stream.Collectors.toSet());
        for (var template : ShipyardTechnology.allStationModuleTemplates().values()) {
            assertEquals(template.module().dryMassKg(), template.constructionMaterialsKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum(), 0.001, template.module().name());
            assertTrue(materialIds.containsAll(template.constructionMaterialsKg().keySet()), template.module().name());
        }
    }
    @Test void stationModuleConstructionMaterialsHaveAProductionOrFiniteOpeningSupplyPath() {
        var reachable = new HashSet<String>();
        OpeningIndustryDefinition.load().forEach(definition -> reachable.addAll(definition.externalReserveDays().keySet()));
        var recipes = IndustryRecipeCatalog.allDefinedRecipes();
        boolean changed;
        do {
            changed = false;
            for (var recipe : recipes) if (reachable.containsAll(recipe.inputsKg().keySet()))
                changed |= reachable.addAll(recipe.outputsKg().keySet());
        } while (changed);
        for (var entry : ShipyardTechnology.allStationModuleTemplates().entrySet())
            assertTrue(reachable.containsAll(entry.getValue().constructionMaterialsKg().keySet()),
                    entry.getKey() + " has station construction materials without a production or opening supply path");
    }
    @Test void orbitalWeaponBatteryBillsIncludeTheirWeaponCompositionAndBalanceMass() {
        var weaponBatteries = ShipyardTechnology.allStationModuleTemplates().values().stream()
                .filter(template -> !template.combatModuleId().isBlank())
                .filter(template -> !StationModule.TYPE_MILITARY_HANGAR.equals(template.module().type())).toList();
        assertEquals(10, weaponBatteries.size());
        for (var battery : weaponBatteries) {
            var weapon = battery.combatModule();
            assertNotNull(weapon, battery.module().name() + " has no combat module capability");
            assertEquals(battery.module().dryMassKg(), battery.constructionMaterialsKg().values().stream()
                    .mapToDouble(Double::doubleValue).sum(), 1e-6, battery.module().name());
            weapon.materialCostsKg().forEach((material, kg) -> assertTrue(
                    battery.constructionMaterialsKg().getOrDefault(material, 0.0) + 1e-9 >= kg,
                    battery.module().name() + " omits " + kg + " kg of " + material));
        }
    }
    @Test void laserBillAndStationBatteryFollowTheLaserManufacturingGrade() throws Exception {
        var applications = DataModelLoader.loadTechnologies().stream().flatMap(tech -> tech.applications().stream())
                .filter(application -> application.id().equals("laser_weapons") || application.id().equals("pd_lasers"))
                .toList();
        assertEquals(2, applications.size());
        for (var application : applications) {
            var module = application.combatModule();
            String suffix = module.manufacturingGrade() == 1 ? "" : "_l" + module.manufacturingGrade();
            assertTrue(module.materialCostsKg().keySet().containsAll(
                    Set.of("electronics" + suffix, "electronic_computers" + suffix, "formed_ship_structure" + suffix)));
            assertEquals(module.materialCostsKg(), application.productionRecipe().inputsKg());
            var batteries = ShipyardTechnology.allStationModuleTemplates().values().stream()
                    .filter(template -> template.combatModuleId().equals(module.id())).toList();
            assertFalse(batteries.isEmpty());
            for (var battery : batteries) module.materialCostsKg().forEach((material, kg) -> assertTrue(
                    battery.constructionMaterialsKg().getOrDefault(material, 0.0) + 1e-9 >= kg,
                    battery.module().name() + " omits grade-matched " + material));
        }
    }
    @Test void researchBonusesComeFromTheirApplicationDefinitions() throws Exception {
        var all = DataModelLoader.loadTechnologies().stream().flatMap(tech -> tech.applications().stream()).toList();
        var automation = all.stream().filter(app -> app.id().equals("automated_assembly_lines")).findFirst().orElseThrow().shipyardTechnology();
        var cybernetic = all.stream().filter(app -> app.id().equals("cybernetic_workforce_integration")).findFirst().orElseThrow().shipyardTechnology();
        assertEquals(automation.workMultiplier(), ShipyardTechnology.workMultiplier(List.of("automated_assembly_lines")));
        assertEquals(automation.workerMultiplier() * cybernetic.workerMultiplier(),
                ShipyardTechnology.workerMultiplier(List.of("automated_assembly_lines", "cybernetic_workforce_integration")));
        assertEquals(1, ShipyardTechnology.workMultiplier(List.of())); assertEquals(1, ShipyardTechnology.workerMultiplier(List.of()));
    }
    @Test void malformedCapabilitiesFailBeforeTheyEnterTheSimulation() {
        assertThrows(IllegalArgumentException.class, () -> new ShipyardTechnology(Map.of(), Double.NaN, 1));
        assertThrows(IllegalArgumentException.class, () -> new ShipyardTechnology.Yard(100, 0, "engineer", 1, 10000, 100, 2, Map.of("steel", 100.0), 1.5, .5, 0, 0, false, false, null, 0));
        assertThrows(IllegalArgumentException.class, () -> new ShipyardTechnology.Yard(100, 100, "engineer", 1, 10000, 100, 2, Map.of("steel", -1.0), 1.5, .5, 0, 0, false, false, null, 0));
    }
}
