package com.spaceconquest.control;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.control.command.AddStationModuleCommand;
import com.spaceconquest.control.command.BuildOrbitalStationCommand;
import com.spaceconquest.control.command.ExpandOrbitalStationFrameCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SaveGame;
import com.spaceconquest.engine.macrostructure.MacroStructureProcessor;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import com.spaceconquest.engine.ship.ShipyardTechnology;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class OrbitalConstructionModuleTest {
    @Test void reusableConstructionCarrierMustStayAtTheSpaceWorksite() {
        var state = new SensorModuleTest().world(List.of("space_stations", "rocketry", "orbital_station_assembly", "robotics",
                ShipyardTechnology.REUSABLE_ORBITAL_CONSTRUCTION_APPLICATION));
        var moduleId = ShipyardTechnology.reusableConstructionModuleId();
        var moduleMass = ShipyardTechnology.reusableConstructionModuleMassKg();
        var carrierDesign = new ShipDesign("carrier", "Carrier", "owner", "GENERAL_PURPOSE", "steel",
                List.of(), "steel", 0, 1000, moduleMass, 0, 0, 100, 0, 0, true, false);
        var carrier = new ShipInstance("carrier-ship", carrierDesign.id(), "owner", 100, 0, 0,
                Map.of(moduleId, moduleMass));
        var atWorksite = new Fleet("carrier-fleet", "Carrier", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(carrier), FleetLocation.at(FleetLocation.Site.orbit("earth")));
        var away = new Fleet("carrier-fleet", "Carrier", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(carrier), FleetLocation.at(FleetLocation.Site.orbit("mars")));
        var stationed = state.toBuilder().shipDesigns(List.of(carrierDesign)).fleets(List.of(atWorksite)).build();
        var departed = state.toBuilder().shipDesigns(List.of(carrierDesign)).fleets(List.of(away)).build();
        var stationCommand = new BuildOrbitalStationCommand("Carrier-built station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 26, "steel", 1.0, 500.0,
                "standard_orbital_station", "steel", carrier.id(),
                ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY);
        var project = new com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject(
                "orbital-work", null, "sol", "earth",
                com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject.TYPE_OUTPOST,
                0, 10, "owner", Map.of(), Map.of(), "Test installation", OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                null, null, 0, "steel", 0, 0, false);
        var processor = new MacroStructureProcessor();

        assertTrue(ShipyardTechnology.reusableConstructionModulePresentAtSite(stationed, "owner", "sol", "earth"));
        var queuedStation = stationCommand.apply(stationed).constructionProjects().getFirst();
        assertEquals(ConstructionDeploymentProject.OrbitalYardMethod.REUSABLE, queuedStation.orbitalYardMethod());
        assertFalse(queuedStation.requiredMaterialsKg().containsKey(moduleId));
        assertFalse(ShipyardTechnology.reusableConstructionModulePresentAtSite(departed, "owner", "sol", "earth"));
        var paused = processor.advanceConstructionProjects(departed.toBuilder()
                .constructionProjects(List.of(project)).build());
        assertEquals(0, paused.constructionProjects().getFirst().accumulatedProgressTurns());
        var advancing = processor.advanceConstructionProjects(stationed.toBuilder()
                .constructionProjects(List.of(project)).build());
        assertTrue(advancing.constructionProjects().getFirst().accumulatedProgressTurns() > 0);
        assertEquals(moduleMass, advancing.fleets().getFirst().ships().getFirst()
                .storedCargoKg().get(moduleId), 1e-9);

        var deliveryDesign = new ShipDesign("delivery-design", "Freighter", "owner", "GENERAL_PURPOSE", "steel",
                List.of(), "steel", 0, 1000, 0, 0, 0, 100, 0, 0, true, false);
        var deliveryShip = new ShipInstance("delivery-ship", deliveryDesign.id(), "owner", 100, 0, 0, Map.of());
        var deliveryFleet = new Fleet("delivery-fleet", "Delivery fleet", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(deliveryShip), FleetLocation.at(FleetLocation.Site.orbit("mars")));
        var assignedCarrierProject = new com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject(
                "carrier-left", deliveryShip.id(), "sol", "earth",
                com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject.TYPE_OUTPOST,
                0, 10, "owner", Map.of(), Map.of(), "Test installation", OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                null, null, 0, "steel", 0, 0, false)
                .withOrbitalYardMethod(ConstructionDeploymentProject.OrbitalYardMethod.REUSABLE);
        var otherCarrierAtSite = stationed.toBuilder().shipDesigns(List.of(carrierDesign, deliveryDesign))
                .fleets(List.of(atWorksite, deliveryFleet)).constructionProjects(List.of(assignedCarrierProject)).build();
        var advancedWithOtherYardShip = processor.advanceConstructionProjects(otherCarrierAtSite);
        assertTrue(advancedWithOtherYardShip.constructionProjects().getFirst().accumulatedProgressTurns() > 0);
    }

    @Test void reusableConstructionCarrierSupportsMiningBaseConstructionAtAnAsteroidBelt() {
        var baseState = new SensorModuleTest().world(List.of("space_stations", "rocketry",
                "orbital_station_assembly", "robotics", ShipyardTechnology.REUSABLE_ORBITAL_CONSTRUCTION_APPLICATION));
        var system = baseState.solarSystems().getFirst();
        var belt = new com.spaceconquest.engine.AsteroidBelt("belt", "Main belt", "", List.of(), List.of(),
                400_000_000.0);
        var systemWithBelt = new com.spaceconquest.engine.SolarSystem(system.id(), system.name(), system.description(),
                system.x(), system.y(), system.z(), system.sunMass(), system.sunDiameter(), system.sunColor(),
                system.planets(), List.of(belt));
        var moduleId = ShipyardTechnology.reusableConstructionModuleId();
        var moduleMass = ShipyardTechnology.reusableConstructionModuleMassKg();
        var design = new ShipDesign("belt-carrier", "Belt carrier", "owner", "GENERAL_PURPOSE", "steel",
                List.of(), "steel", 0, 1000, moduleMass, 0, 0, 100, 0, 0, true, false);
        var ship = new ShipInstance("belt-carrier-ship", design.id(), "owner", 100, 0, 0,
                Map.of(moduleId, moduleMass));
        var fleet = new Fleet("belt-carrier-fleet", "Belt carrier", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.deepSpace("belt")));
        var away = new Fleet("belt-carrier-fleet", "Belt carrier", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.deepSpace("outer-system")));
        var project = new com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject(
                "mining-base-work", null, "sol", "belt",
                com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject.TYPE_ORBITAL_STATION,
                0, 10, "owner", Map.of(), Map.of(), "Mining base", OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                null, null, 0, "steel", 0, 0, false);
        var state = baseState.toBuilder().solarSystems(List.of(systemWithBelt)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).constructionProjects(List.of(project)).build();
        var departed = state.toBuilder().fleets(List.of(away)).build();

        assertTrue(ShipyardTechnology.reusableConstructionModulePresentAtSite(state, "owner", "sol", "belt"));
        assertFalse(ShipyardTechnology.reusableConstructionModulePresentAtSite(departed, "owner", "sol", "belt"));
        var paused = new MacroStructureProcessor().advanceConstructionProjects(departed);
        assertEquals(0, paused.constructionProjects().getFirst().accumulatedProgressTurns());
        var advancing = new MacroStructureProcessor().advanceConstructionProjects(state);
        assertTrue(advancing.constructionProjects().getFirst().accumulatedProgressTurns() > 0);
        assertEquals(moduleMass, advancing.fleets().getFirst().ships().getFirst()
                .storedCargoKg().get(moduleId), 1e-9);
    }

    @Test void reusableResearchWithoutAnOnsiteModuleUsesTheAvailableOneShotConstructionPath() {
        var state = new SensorModuleTest().world(List.of("space_stations", "rocketry", "orbital_station_assembly",
                "robotics", ShipyardTechnology.REUSABLE_ORBITAL_CONSTRUCTION_APPLICATION));
        var command = new BuildOrbitalStationCommand("Reusable station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 26, "steel", 1.0, 500.0, "standard_orbital_station");

        assertTrue(command.validate(state));
        var project = command.apply(state).constructionProjects().getFirst();
        var oneShot = ShipyardTechnology.yard(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        assertEquals(com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT,
                project.orbitalYardMethod());
        oneShot.materialsKg().forEach((material, amount) -> assertTrue(
                project.requiredMaterialsKg().getOrDefault(material, 0.0) + 1e-6 >= amount));
    }

    @Test void stationFrameExpansionUsesBlueprintCostsAndQueuesTickDrivenConstruction() {
        var state = new SensorModuleTest().world(List.of("space_stations", "orbital_station_assembly"));
        var command = new ExpandOrbitalStationFrameCommand("yard", 12);

        assertTrue(command.validate(state));
        var queued = command.apply(state);
        var project = queued.constructionProjects().getFirst();
        var blueprint = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationBlueprint("standard_orbital_station");
        var yard = com.spaceconquest.engine.ship.ShipyardTechnology
                .yard(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY);
        assertEquals(42, project.totalSlots());
        assertEquals(ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT, project.orbitalYardMethod());
        assertEquals(yard.materialsKg().values().iterator().next(),
                project.requiredMaterialsKg().get(yard.materialsKg().keySet().iterator().next()), 1e-9);
        blueprint.constructionMaterialsKgPerSlot().forEach((material, amount) -> assertTrue(
                project.requiredMaterialsKg().getOrDefault(material, 0.0) + 1e-6 >= amount * 12));
        assertEquals("yard", project.targetStationId());
        assertEquals(com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject
                .TYPE_STATION_FRAME_EXPANSION, project.targetStructureType());
        assertEquals(state.orbitalStations().getFirst(), queued.orbitalStations().getFirst());
        assertFalse(new ExpandOrbitalStationFrameCommand("yard", 71).validate(state));
        assertFalse(new ExpandOrbitalStationFrameCommand("yard", 1)
                .validate(queued));
    }

    @Test void stationFrameExpansionContinuesUsingItsChosenStructuralMaterial() {
        var state = new SensorModuleTest().world(List.of("space_stations", "orbital_station_assembly"));
        var original = state.orbitalStations().getFirst();
        var station = new OrbitalStation(original.id(), original.name(), original.systemId(), original.planetOrbitId(),
                original.ownerEntityId(), original.ownershipType(), original.totalSlots(), original.modules(),
                original.storedCargoKg(), original.currentPowerGenerationKw(), original.currentPowerDemandKw(),
                original.currentShieldHealth(), original.maxShieldHealth(), original.currentHullHealth(),
                original.maxHullHealth(), original.armorMaterialId(), original.armorThicknessCm(),
                original.isOperational(), original.populations(), original.parkingAltitudeKm(),
                original.orbitalPhaseRadians(), original.storedOreInventory(), original.storedFuelKg(),
                original.fuelPreservation(), "formed_carbon_fiber_structure");
        state = state.toBuilder().orbitalStations(List.of(station)).developmentKnowledge(
                com.spaceconquest.engine.technology.DevelopmentKnowledge.empty()
                        .learn("owner", "orbital_station_assembly", 10)).build();
        var command = new ExpandOrbitalStationFrameCommand(station.id(), 1);
        var blueprint = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationBlueprint("standard_orbital_station");

        assertTrue(command.validate(state));
        var project = command.apply(state).constructionProjects().getFirst();

        assertEquals("formed_carbon_fiber_structure", project.structuralMaterialId());
        assertEquals(blueprint.structuralMaterialKgPerSlot(),
                project.requiredMaterialsKg().get("formed_carbon_fiber_structure"), 1e-9);
    }

    @Test void aOneShotConstructionPackageInStationStorageCountsAsPresentAtThatSite() {
        var state = new SensorModuleTest().world(List.of("space_stations", "orbital_station_assembly"));
        var original = state.orbitalStations().getFirst();
        var packageMaterials = ShipyardTechnology.yard(ShipyardTechnology.TEMPORARY_ORBITAL_ASSEMBLY)
                .materialsKg();
        var station = new OrbitalStation(original.id(), original.name(), original.systemId(), original.planetOrbitId(),
                original.ownerEntityId(), original.ownershipType(), original.totalSlots(), original.modules(),
                packageMaterials, original.currentPowerGenerationKw(), original.currentPowerDemandKw(),
                original.currentShieldHealth(), original.maxShieldHealth(), original.currentHullHealth(),
                original.maxHullHealth(), original.armorMaterialId(), original.armorThicknessCm(),
                original.isOperational(), original.populations(), original.parkingAltitudeKm(),
                original.orbitalPhaseRadians(), original.storedOreInventory(), original.storedFuelKg(),
                original.fuelPreservation(), original.structuralMaterialId());
        state = state.toBuilder().orbitalStations(List.of(station)).build();

        assertTrue(ShipyardTechnology.oneShotConstructionPackagePresentAtSite(state, "owner", "sol", station.id()));
        assertTrue(ShipyardTechnology.orbitalConstructionYardPresentAtSite(state, "owner", "sol", station.id()));
    }

    @Test void anIndependentCargoShipAtTheOrbitCanBeAssignedAsStationCarrier() {
        var state = new SensorModuleTest().world(List.of("space_stations", "rocketry", "orbital_station_assembly"));
        var design = new ShipDesign("independent-carrier-design", "Independent carrier", "owner",
                "GENERAL_PURPOSE", "steel", List.of(), "steel", 0, 1000, 1000, 0, 0, 100, 0, 0, true, false);
        var ship = new ShipInstance("independent-carrier", design.id(), "owner", 100, 0, 0, Map.of());
        var independent = new com.spaceconquest.engine.ship.IndependentShip(ship, "sol", 0, 0,
                FleetLocation.at(FleetLocation.Site.orbit("earth")), "ALL");
        state = state.toBuilder().shipDesigns(List.of(design)).independentShips(List.of(independent)).build();
        var command = new BuildOrbitalStationCommand("Independent-carrier station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 26, "steel", 1.0, 500.0,
                "standard_orbital_station", "steel", ship.id(),
                ConstructionDeploymentProject.ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY);

        assertTrue(command.validate(state));
        assertEquals(ship.id(), command.apply(state).constructionProjects().getFirst().constructionShipId());
        var legacyDeployment = new com.spaceconquest.control.command.DeployConstructionShipCommand(
                ship.id(), "sol", "earth", ConstructionDeploymentProject.TYPE_ORBITAL_STATION, 3.0);
        assertTrue(legacyDeployment.validate(state));
        assertEquals(ConstructionDeploymentProject.OrbitalYardMethod.ONE_SHOT,
                legacyDeployment.apply(state).constructionProjects().getFirst().orbitalYardMethod());
    }

    @Test void orbitalHabitationConstructionKeepsItsAtmosphereProfile() {
        var state = new SensorModuleTest().world(List.of("space_stations", "orbital_station_assembly"));
        var command = AddStationModuleCommand.fromTemplate("yard", "orbital_habitation_block");

        assertTrue(command.validate(state));
        var project = command.apply(state).constructionProjects().getFirst();
        var planned = project.plannedModule();
        assertEquals(project.requiredMaterialsKg(), command.materialQuote(state));
        assertEquals(StationModule.TYPE_HABITATION, planned.type());
        assertEquals("oxygen", planned.habitationAtmosphereProfileId());
    }

    @Test void orbitalFactoryModuleRequiresAndCapturesAResearchedMicrogravityRecipe() {
        var locked = new SensorModuleTest().world(List.of("space_stations", "industrial_production", "electricity",
                "titanium_ore_mining", "titanium_ore_beneficiation"));
        var researched = new SensorModuleTest().world(List.of("space_stations", "industrial_production", "electricity",
                "orbital_station_assembly", "titanium_ore_mining", "titanium_ore_beneficiation",
                "orbital_titanium_ore_beneficiation"));
        var unavailablePlanetaryRecipe = AddStationModuleCommand.forFactoryApplication("yard", "titanium_ore_beneficiation");
        var command = AddStationModuleCommand.forFactoryApplication("yard", "orbital_titanium_ore_beneficiation");

        assertFalse(command.validate(locked));
        assertFalse(unavailablePlanetaryRecipe.validate(researched));
        assertTrue(command.validate(researched));
        var project = command.apply(researched).constructionProjects().getFirst();
        assertEquals(project.requiredMaterialsKg(), command.materialQuote(researched));
        assertEquals(StationModule.TYPE_ORBITAL_FACTORY, project.plannedModule().type());
        assertEquals("orbital_titanium_ore_beneficiation", project.plannedModule().productionApplicationId());
        assertEquals(1000, project.plannedModule().requiredWorkers());
        assertEquals("industrial_worker", project.plannedModule().workforceProfessionId());
        assertEquals(0.0, project.plannedModule().powerDrawKw());
        var design = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(
                "orbital_titanium_ore_beneficiation");
        assertEquals(8_000_000.0, design.generation().size(1).materialsKg().get("formed_ship_structure"));
        assertFalse(design.generation().size(1).materialsKg().containsKey("precast_concrete"));
        var planetaryGeneration = com.spaceconquest.engine.technology.DevelopmentKnowledge
                .definition("titanium_ore_beneficiation").generation(1);
        assertTrue(planetaryGeneration.size(1).materialsKg().containsKey("precast_concrete"));
        assertEquals(design.constructionMaterialsKg(), project.requiredMaterialsKg());
        assertEquals(design.constructionWork(), project.requiredProgressTurns(), 1e-9);
        assertEquals(design.dryMassKg(), project.plannedModule().dryMassKg(), 1e-9);
    }

    @Test void orbitalGasReclamationUsesTheGenericProcessDesignAndItsOwnModuleTemplate() {
        var design = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(
                "orbital_methane_gas_liquefaction");

        assertNotNull(design);
        assertEquals("orbital_gas_reclamation_module", design.templateId());
        assertEquals(StationModule.TYPE_ORBITAL_GAS_RECLAMATION, design.module("test-module").type());
        assertEquals("orbital_methane_gas_liquefaction", design.module("test-module").productionApplicationId());
        assertTrue(design.constructionMaterialsKg().containsKey("formed_ship_structure"));
        assertTrue(design.constructionMaterialsKg().containsKey("refined_iron"));

        String templateTechnology = com.spaceconquest.engine.ship.ShipyardTechnology
                .stationModuleApplication(design.templateId());
        var state = new SensorModuleTest().world(List.of("space_stations", "orbital_station_assembly",
                "methalox_propulsion", "electricity", "industrial_production", "methane_liquefaction",
                "orbital_sabatier_water_recovery", "orbital_methane_gas_liquefaction", templateTechnology));
        var command = AddStationModuleCommand.forFactoryApplication("yard", "orbital_methane_gas_liquefaction");
        assertTrue(command.validate(state));
        var project = command.apply(state).constructionProjects().getFirst();
        assertEquals(StationModule.TYPE_ORBITAL_GAS_RECLAMATION, project.plannedModule().type());
        assertEquals(design.constructionMaterialsKg(), project.requiredMaterialsKg());
    }

    @Test void orbitalOxygenAndHydrogenLiquefactionUseSeparateGasModuleRecipes() {
        assertOrbitalGasRecipe("orbital_oxygen_gas_liquefaction", "oxygen_gas", "liquid_oxygen", 1200);
        assertOrbitalGasRecipe("orbital_hydrogen_gas_liquefaction", "hydrogen_gas", "liquid_hydrogen", 12000);
    }

    private void assertOrbitalGasRecipe(String applicationId, String gasId, String liquidId, double energyKwh) {
        var recipe = com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(applicationId);
        var design = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(applicationId);

        assertNotNull(recipe);
        assertNotNull(design);
        assertEquals(StationModule.TYPE_ORBITAL_GAS_RECLAMATION, design.module("test-module").type());
        assertEquals(1000, recipe.inputsKg().get(gasId), 1e-9);
        assertEquals(1000, recipe.outputsKg().get(liquidId), 1e-9);
        assertEquals(energyKwh, recipe.work().energyKwhPerBatch(), 1e-9);
        assertEquals(energyKwh / 24, recipe.powerDrawKw(), 1e-9);
        var researched = new java.util.ArrayList<>(List.of("space_stations", "orbital_station_assembly",
                "methalox_propulsion", "hydrolox_propulsion", "electricity", "methane_liquefaction",
                "hydrogen_liquefaction", "orbital_sabatier_water_recovery", "orbital_water_electrolysis",
                applicationId));
        researched.add(com.spaceconquest.engine.ship.ShipyardTechnology.stationModuleApplication(design.templateId()));
        var state = new SensorModuleTest().world(researched);
        var command = AddStationModuleCommand.forFactoryApplication("yard", applicationId);
        assertTrue(command.validate(state), applicationId + " should be buildable when its technologies are researched");
    }

    @Test void orbitalChromiteFactoryUsesStructuralStockAndCanBeBuiltFromItsResearchedApplication() {
        var state = new SensorModuleTest().world(List.of("space_stations", "orbital_station_assembly",
                "industrial_production", "electricity", "chromite_ore_mining", "chromite_beneficiation",
                "orbital_chromite_beneficiation"));
        var command = AddStationModuleCommand.forFactoryApplication("yard", "orbital_chromite_beneficiation");

        assertTrue(command.validate(state));
        var project = command.apply(state).constructionProjects().getFirst();
        assertTrue(project.requiredMaterialsKg().containsKey("formed_ship_structure"));
        assertFalse(project.requiredMaterialsKg().containsKey("precast_concrete"));
        assertEquals("orbital_chromite_beneficiation", project.plannedModule().productionApplicationId());
    }

    @Test void orbitalHeavySandsFactoryUsesStructuralStockAndCanBeBuiltFromItsResearchedApplication() {
        var state = new SensorModuleTest().world(List.of("space_stations", "orbital_station_assembly",
                "industrial_production", "electricity", "titanium_ore_mining",
                "orbital_heavy_sands_beneficiation"));
        var command = AddStationModuleCommand.forFactoryApplication("yard", "orbital_heavy_sands_beneficiation");

        assertTrue(command.validate(state));
        var project = command.apply(state).constructionProjects().getFirst();
        assertTrue(project.requiredMaterialsKg().containsKey("formed_ship_structure"));
        assertFalse(project.requiredMaterialsKg().containsKey("precast_concrete"));
        assertEquals("orbital_heavy_sands_beneficiation", project.plannedModule().productionApplicationId());
    }

    @Test void orbitalReactorConstructionRequiresItsTechnologyAndPreservesFuelCapability() {
        var locked = new SensorModuleTest().world(List.of("space_stations", "orbital_station_assembly"));
        assertFalse(AddStationModuleCommand.fromTemplate("yard", "orbital_fission_reactor").validate(locked));

        var researched = new SensorModuleTest().world(List.of("space_stations", "orbital_station_assembly", "nuclear_fission"));
        var command = AddStationModuleCommand.fromTemplate("yard", "orbital_fission_reactor");
        assertTrue(command.validate(researched));
        var module = command.apply(researched).constructionProjects().getFirst().plannedModule();
        assertEquals("refined_uranium", module.powerFuelMaterialId());
        assertEquals(10, module.powerFuelKgPerDay(), 1e-9);
        assertEquals(10_000, module.fuelStorageCapacityKg(), 1e-9);
    }

    @Test void orbitalBatteryConstructionPreservesApplicationDefinedChargeAndDischargeRates() {
        var state = new SensorModuleTest().world(List.of("space_stations", "orbital_station_assembly"));
        var command = AddStationModuleCommand.fromTemplate("yard", "orbital_power_storage");

        assertTrue(command.validate(state));
        var module = command.apply(state).constructionProjects().getFirst().plannedModule();

        assertEquals(1000, module.powerStorageCapacityKwh(), 1e-9);
        assertEquals(200, module.powerStorageChargeKw(), 1e-9);
        assertEquals(400, module.powerStorageDischargeKw(), 1e-9);
    }

    @Test void cargoHangarConstructionUsesItsApplicationDefinedMaterialBill() {
        var state = new SensorModuleTest().world(List.of("space_stations", "orbital_station_assembly"));
        var command = AddStationModuleCommand.fromTemplate("yard", "small_cargo_hangar");
        assertTrue(command.validate(state));
        var project = command.apply(state).constructionProjects().getFirst();
        assertEquals(Map.of("formed_ship_structure", 4000.0, "steel", 2500.0, "refined_aluminum", 1500.0,
                "refined_copper", 800.0, "electronics", 800.0, "electronic_computers", 400.0),
                project.requiredMaterialsKg());
        assertEquals(100000, project.plannedModule().fuelStorageCapacityKg(), 1e-9);
    }

    @Test void orbitalMilitaryHangarUsesTheSharedShipComponentAndKeepsItsCapabilityAfterConstruction() {
        var state = new SensorModuleTest().world(List.of("space_stations", "orbital_station_assembly",
                "auxiliary_warfare", "military_hangar", "industrial_production", "electricity"))
                .toBuilder().developmentKnowledge(com.spaceconquest.engine.technology.DevelopmentKnowledge.empty()
                        .learn("owner", "electronics", 2).learn("owner", "electronic_computers", 1)).build();
        var command = AddStationModuleCommand.fromTemplate("yard", "military_hangar");
        assertTrue(command.validate(state));
        var queued = command.apply(state);
        var project = queued.constructionProjects().getFirst();
        assertEquals(10_000.0, project.requiredMaterialsKg().get("mod_military_hangar"));

        var cargoDesign = new ShipDesign("hangar-freighter", "Hangar freighter", "owner",
                ShipRole.CARGO_TRANSPORT, "steel", List.of(), "steel", 0,
                1_000, 20_000, 0, 1, 0, 0, true, false);
        var loadedShip = cargoShip("hangar-delivery", cargoDesign, project.requiredMaterialsKg());
        queued = queued.toBuilder().shipDesigns(List.of(cargoDesign)).fleets(List.of(
                new Fleet("hangar-supplies", "Hangar supplies", "owner", "sol", "", 0, 0,
                        0, false, "PASSIVE", List.of(loadedShip),
                        FleetLocation.at(FleetLocation.Site.docked("yard"))))).build();

        var processor = new MacroStructureProcessor();
        for (int day = 0; day < 4; day++) queued = processor.advanceConstructionProjects(queued);

        var station = queued.orbitalStations().stream().filter(item -> item.id().equals("yard"))
                .findFirst().orElseThrow();
        var installed = station.modules().stream()
                .filter(module -> StationModule.TYPE_MILITARY_HANGAR.equals(module.type()))
                .findFirst().orElseThrow();
        assertEquals("mod_military_hangar", installed.combatModule().id());
        assertTrue(installed.constructionApplicationIds().contains(
                com.spaceconquest.engine.ship.ShipyardTechnology.stationModuleApplication("military_hangar")));
        assertEquals(6.0, installed.combatModule().operationalStats().get("hangarCraftCapacity"));
        assertEquals(0.0, queued.fleets().getFirst().ships().getFirst().storedCargoKg()
                .getOrDefault("mod_military_hangar", 0.0), 1e-9);
    }

    @Test void miningStationBlueprintQueuesItsLargerSharedModuleComposition() {
        var state = new SensorModuleTest().world(List.of("space_stations", "rocketry", "orbital_station_assembly"));
        var command = new BuildOrbitalStationCommand("Mining station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 44, "steel", 1.0, 500.0, "asteroid_mining_station");
        assertTrue(command.validate(state));
        var project = command.apply(state).constructionProjects().getFirst();
        assertEquals("asteroid_mining_station", project.stationBlueprintId());
        assertEquals(22000.0, project.requiredMaterialsKg().get("refined_iron"));
        assertEquals(2200.0, project.requiredMaterialsKg().get("refined_copper"));
        assertEquals(880.0, project.requiredMaterialsKg().get("steel"), 1e-9);
        assertEquals(44 * 6400.0, project.requiredMaterialsKg().get("formed_ship_structure"), 1e-9);
        assertEquals("formed_ship_structure", project.structuralMaterialId());
        assertFalse(new BuildOrbitalStationCommand("Invalid armor", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 44, "steel", 10.1, 500.0,
                "asteroid_mining_station").validate(state));
    }

    @Test void deliveredConstructionPackageDeploysTemporaryYardAndFreighterCargoBuildsStation() {
        var fixture = new SensorModuleTest();
        var state = fixture.world(List.of("space_stations", "rocketry", "orbital_station_assembly"));
        var command = new BuildOrbitalStationCommand("New station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 26, "steel", 1.0);
        assertTrue(command.validate(state));
        var queued = command.apply(state);
        var project = queued.constructionProjects().getFirst();
        assertEquals(5000.0, project.requiredMaterialsKg().get("mod_orbital_construction_module"));
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        try {
            var save = mapper.readValue(mapper.writeValueAsBytes(SaveGame.fromGameState(queued, "now", 1, "now")),
                    SaveGame.class);
            queued = save.toGameState(0, "RUNNING");
            assertEquals("standard_orbital_station", queued.constructionProjects().getFirst().stationBlueprintId());
        } catch (Exception exception) {
            fail(exception);
        }

        var supplies = new java.util.HashMap<>(project.requiredMaterialsKg());
        supplies.remove("mod_orbital_construction_module");
        var cargoDesign = new ShipDesign("cargo", "Cargo freighter", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 1000, 1_000_000, 0, 1, 0, 0, true, false);
        var yardPackage = cargoShip("yard-package", cargoDesign,
                Map.of("mod_orbital_construction_module", 7500.0));
        var freight = cargoShip("freight", cargoDesign, supplies);
        queued = queued.toBuilder().shipDesigns(List.of(cargoDesign)).fleets(List.of(
                cargoFleet("yard-delivery", yardPackage), cargoFleet("station-supplies", freight))).build();

        var processor = new MacroStructureProcessor();
        var deployed = processor.advanceConstructionProjects(queued);
        var activeYardProject = deployed.constructionProjects().getFirst();
        assertEquals(5000.0, activeYardProject.consumedMaterialsKg().get("mod_orbital_construction_module"));
        assertEquals(2.0, activeYardProject.accumulatedProgressTurns(), 1e-9);
        assertEquals(2500.0, deployed.fleets().stream().filter(fleet -> fleet.id().equals("yard-delivery"))
                .findFirst().orElseThrow().ships().getFirst().storedCargoKg()
                .get("mod_orbital_construction_module"), 1e-9);
        for (int day = 0; day < 100 && deployed.orbitalStations().stream()
                .noneMatch(station -> station.name().equals("New station")); day++)
            deployed = processor.advanceConstructionProjects(deployed);
        var builtStation = deployed.orbitalStations().stream()
                .filter(station -> station.name().equals("New station")).findFirst().orElseThrow();
        var blueprint = ShipyardTechnology.stationBlueprint("standard_orbital_station");
        assertEquals(blueprint.modules().stream().map(StationModule::type).toList(), builtStation.modules().stream()
                .map(StationModule::type).toList());
        assertEquals(blueprint.modules().stream().mapToDouble(StationModule::dryMassKg).sum(),
                builtStation.modules().stream().mapToDouble(StationModule::dryMassKg).sum(), 1e-9);
        var constructorBacklog = deployed.constructionProjects().getFirst();
        assertTrue(constructorBacklog.isCompleted());
        assertEquals(1250.0, constructorBacklog.stagedMaterialsKg()
                .get("mod_orbital_construction_module"), 1e-9);
        assertEquals(1250.0, constructorBacklog.recyclableMaterialsKg()
                .get("orbital_construction_scrap"), 1e-9);
        assertEquals(2500.0, deployed.fleets().stream().filter(fleet -> fleet.id().equals("yard-delivery"))
                .findFirst().orElseThrow().ships().getFirst().storedCargoKg()
                .get("mod_orbital_construction_module"), 1e-9);
    }

    @Test void stationBuildCanAssignConstructorAndPersistItsDeliveryOrder() {
        var state = new SensorModuleTest().world(List.of("space_stations", "rocketry", "orbital_station_assembly"));
        var design = new ShipDesign("carrier-design", "Cargo carrier", "owner", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 1000, 50_000, 0, 1, 0, 0, true, false);
        var ship = new ShipInstance("carrier", design.id(), "owner", 100, 0, 0, Map.of());
        var fleet = new Fleet("carrier-fleet", "Carrier fleet", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.orbit("earth")));
        state = state.toBuilder().shipDesigns(List.of(design)).fleets(List.of(fleet)).build();
        var command = new BuildOrbitalStationCommand("Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 26, "steel", 1, 500.0,
                "standard_orbital_station", "formed_ship_structure", "carrier",
                ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_RELEASE);

        assertTrue(command.validate(state));
        assertEquals(ConstructionDeploymentProject.ConstructorDeliveryOrder.UNLOAD_ALL_AND_RELEASE,
                command.apply(state).constructionProjects().getFirst().constructorDeliveryOrder());
    }

    private ShipInstance cargoShip(String id, ShipDesign design, Map<String, Double> cargo) {
        return new ShipInstance(id, design.id(), "owner", 1000, 0, 0, cargo);
    }

    private Fleet cargoFleet(String id, ShipInstance ship) {
        return new Fleet(id, id, "owner", "sol", "", 0, 0, 0, false, "PASSIVE", List.of(ship),
                FleetLocation.at(FleetLocation.Site.orbit("earth")));
    }

    @Test void reusableStationAssemblyInstallationRequiresItsResearchAndFinishedFactoryProduct() {
        var fixture = new SensorModuleTest();
        var withoutResearch = fixture.world(List.of("space_stations"));
        var researched = fixture.world(List.of("space_stations", "rocketry", "orbital_station_assembly", "robotics",
                ShipyardTechnology.REUSABLE_ORBITAL_CONSTRUCTION_APPLICATION));
        assertTrue(ShipyardTechnology.reusableConstructionResearched(researched, "owner"));
        assertNotNull(ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY));
        var station = researched.orbitalStations().getFirst();
        var command = new AddStationModuleCommand(station.id(), "Override", StationModule.TYPE_COMPONENT_ASSEMBLY,
                99, 1, 0, 999, "unqualified", 0);

        assertFalse(command.validate(withoutResearch));
        assertTrue(command.validate(researched));
        var project = command.apply(researched).constructionProjects().getFirst();
        var module = project.plannedModule();
        assertEquals("Reusable orbital station assembly module", module.name());
        assertEquals(1, module.slotSize());
        assertEquals(6000, module.dryMassKg(), 1e-9);
        assertEquals(50, module.powerDrawKw(), 1e-9);
        assertEquals(50, module.requiredWorkers());
        assertEquals("engineer", module.workforceProfessionId());
        assertEquals(Map.of("mod_reusable_orbital_construction_module", 6000.0), project.requiredMaterialsKg());
    }
}
