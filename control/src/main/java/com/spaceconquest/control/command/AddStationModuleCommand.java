package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterialCatalog;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Queues station module assembly against the station's available slots. */
public record AddStationModuleCommand(
        String stationId, String moduleName, String moduleType, int slotSize,
        double dryMassKg, double powerDrawKw, double powerOutputKw,
        String professionId, int requiredWorkers, double cargoCapacityKg, String templateId,
        String productionApplicationId,
        int productionSophistication,
        int productionSize
) implements GameCommand {
    public AddStationModuleCommand(String stationId, String moduleName, String moduleType, int slotSize,
                                   double dryMassKg, double powerDrawKw, double powerOutputKw,
                                   String professionId, int requiredWorkers, double cargoCapacityKg, String templateId) {
        this(stationId, moduleName, moduleType, slotSize, dryMassKg, powerDrawKw, powerOutputKw,
                professionId, requiredWorkers, cargoCapacityKg, templateId, null, 0, 1);
    }

    public AddStationModuleCommand(String stationId, String moduleName, String moduleType, int slotSize,
                                   double dryMassKg, double powerDrawKw, double powerOutputKw,
                                   String professionId, int requiredWorkers, double cargoCapacityKg, String templateId,
                                   String productionApplicationId) {
        this(stationId, moduleName, moduleType, slotSize, dryMassKg, powerDrawKw, powerOutputKw,
                professionId, requiredWorkers, cargoCapacityKg, templateId, productionApplicationId,
                productionApplicationId == null ? 0 : 1, 1);
    }

    public AddStationModuleCommand(String stationId, String moduleName, String moduleType, int slotSize,
                                   double dryMassKg, double powerDrawKw, double powerOutputKw,
                                   String professionId, int requiredWorkers) {
        this(stationId, moduleName, moduleType, slotSize, dryMassKg, powerDrawKw, powerOutputKw,
                professionId, requiredWorkers, 0, null);
    }

    public static AddStationModuleCommand fromTemplate(String stationId, String templateId) {
        var template = com.spaceconquest.engine.ship.ShipyardTechnology.stationModuleTemplate(templateId);
        if (template == null) return new AddStationModuleCommand(stationId, null, null, 0, 0, 0, 0, null, 0, 0, templateId);
        var module = template.module();
        return new AddStationModuleCommand(stationId, module.name(), module.type(), module.slotSize(),
                module.dryMassKg(), module.powerDrawKw(), module.powerOutputKw(), module.workforceProfessionId(),
                module.requiredWorkers(), module.cargoCapacityKg(), templateId);
    }

    public static AddStationModuleCommand forFactoryApplication(String stationId, String applicationId) {
        return forFactoryApplication(stationId, applicationId, 1, 1);
    }

    public static AddStationModuleCommand forFactoryApplication(String stationId, String applicationId,
                                                                  int sophistication, int size) {
        var design = com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign
                .create(applicationId, sophistication, size);
        if (design == null)
            return new AddStationModuleCommand(stationId, null, StationModule.TYPE_ORBITAL_FACTORY,
                    0, 0, 0, 0, null, 0, 0, null, applicationId, sophistication, size);
        var module = design.module("preview");
        return new AddStationModuleCommand(stationId, module.name(), module.type(), module.slotSize(),
                design.dryMassKg(), module.powerDrawKw(), module.powerOutputKw(), module.workforceProfessionId(),
                module.requiredWorkers(), module.cargoCapacityKg(), design.templateId(), applicationId,
                sophistication, size);
    }

    /** Returns the data-backed module construction bill without queuing or mutating game state. */
    public Map<String, Double> materialQuote(GameState state) {
        if (state == null) return Map.of();
        var factoryDesign = productionApplicationId == null ? null
                : com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(
                        productionApplicationId, productionSophistication, productionSize);
        if (productionApplicationId != null)
            return factoryDesign == null ? Map.of() : factoryDesign.constructionMaterialsKg();
        var template = templateId == null ? null
                : com.spaceconquest.engine.ship.ShipyardTechnology.stationModuleTemplate(templateId);
        if (templateId != null) return template == null ? Map.of() : template.constructionMaterialsKg();
        var yard = com.spaceconquest.engine.ship.ShipyardTechnology.yard(moduleType);
        if (yard != null) return yard.materialsKg();
        var sensor = com.spaceconquest.engine.ship.SensorModuleCatalog.stationModule(moduleType);
        if (StationModule.TYPE_REPAIR_WORKSHOP.equals(moduleType))
            sensor = com.spaceconquest.engine.ship.BaseRepairCatalog.module();
        double mass = sensor == null ? dryMassKg : sensor.dryMassKg();
        return ConstructionMaterialCatalog.stationModule(mass);
    }

    @Override
    public boolean validate(GameState state) {
        if (state == null || stationId == null || moduleType == null) return false;
        var templateDefinition = templateId == null ? null
                : com.spaceconquest.engine.ship.ShipyardTechnology.stationModuleTemplate(templateId);
        if (templateId != null && (templateDefinition == null
                || productionApplicationId == null && !matchesTemplate(templateDefinition.module()))) return false;
        if (templateId == null && cargoCapacityKg != 0) return false;
        var productionRecipe = productionApplicationId == null ? null
                : com.spaceconquest.engine.industry.IndustryRecipeCatalog.find(productionApplicationId);
        if (productionApplicationId != null && (productionRecipe == null || productionRecipe.factory() == null
                || !moduleType.equals(productionRecipe.factory().orbitalModuleType()) || productionRecipe.work() == null
                || !"MICROGRAVITY_NATIVE".equals(productionRecipe.factory().environment()))) return false;
        boolean processModule = com.spaceconquest.engine.industry.IndustryRecipeCatalog
                .isOrbitalProcessModuleType(moduleType);
        if (processModule != (productionApplicationId != null)) return false;
        var factoryDesign = productionApplicationId == null ? null
                : com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(
                        productionApplicationId, productionSophistication, productionSize);
        if (productionApplicationId != null && (factoryDesign == null || !templateId.equals(factoryDesign.templateId())
                || !matchesFactoryTemplate(factoryDesign.template().module())
                || Double.compare(dryMassKg, factoryDesign.dryMassKg()) != 0
                || slotSize != Math.max(1, (int) Math.ceil(factoryDesign.template().module().slotSize()
                        * com.spaceconquest.engine.industry.FactorySizing.multiplier(productionSize))))) return false;
        OrbitalStation station = state.orbitalStations().stream()
                .filter(item -> stationId.equals(item.id())).findFirst().orElse(null);
        if (station == null || !com.spaceconquest.engine.galaxy.CommandLinkCoverage
                .canReceiveStationOrders(state, station)) return false;
        if (StationModule.TYPE_COMPONENT_ASSEMBLY.equalsIgnoreCase(moduleType)
                && !com.spaceconquest.engine.ship.ShipyardTechnology
                .reusableConstructionResearched(state, station.ownerEntityId())) return false;
        boolean researched = state.empires().stream().anyMatch(empire ->
                empire.controlledSystemIds().contains(station.systemId())
                        && empire.unlockedTechIds().contains("space_stations")
                        && (templateId == null || empire.unlockedTechIds().contains(
                        com.spaceconquest.engine.ship.ShipyardTechnology.stationModuleApplication(templateId)))
                        && (templateDefinition == null || templateDefinition.requiredTechnologies().stream()
                        .allMatch(empire.unlockedTechIds()::contains))
                        && (templateDefinition == null || templateDefinition.requiredApplicationId().isBlank()
                        || com.spaceconquest.engine.technology.ApplicationProduction.isAvailable(
                        empire, templateDefinition.requiredApplicationId())
                        && state.developmentKnowledge().level(state, empire.id(),
                        templateDefinition.requiredApplicationId()) >= templateDefinition.minimumApplicationGeneration())
                        && (productionApplicationId == null
                        || com.spaceconquest.engine.technology.ApplicationProduction.isAvailable(empire, productionApplicationId)
                        && state.developmentKnowledge().level(state, empire.id(), productionApplicationId) >= productionSophistication
                        && com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(productionApplicationId)
                        .generation(productionSophistication) != null
                        && state.developmentKnowledge().meets(state, empire.id(),
                        com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(productionApplicationId)
                                .generation(productionSophistication).constructionRequirements()))
                        && (templateDefinition == null || templateDefinition.combatModuleId().isBlank()
                        || com.spaceconquest.engine.ship.CombatModuleCatalog.module(templateDefinition.combatModuleId()) != null
                        && com.spaceconquest.engine.ship.CombatModuleCatalog.researched(
                        List.of(templateDefinition.combatModuleId()), empire.unlockedTechIds())
                        && com.spaceconquest.engine.ship.ShipApplicationProduction.requirementsMet(
                        state, empire.id(), com.spaceconquest.engine.ship.CombatModuleCatalog.application(
                                templateDefinition.combatModuleId()).id()))
                        && com.spaceconquest.engine.ship.SensorModuleCatalog.researched(List.of(moduleType), empire.unlockedTechIds())
                        && com.spaceconquest.engine.ship.BaseRepairCatalog.researched(moduleType, empire.unlockedTechIds())
                        && (!StationModule.TYPE_SOLAR_ARRAY.equalsIgnoreCase(moduleType)
                        || empire.unlockedTechIds().contains("electricity") && empire.unlockedTechIds().contains("solar_power"))
                        && (empire.id().equals(station.ownerEntityId())
                        || state.corporations().stream().anyMatch(corporation ->
                        corporation.id().equals(station.ownerEntityId())
                                && empire.id().equals(corporation.empireId()))));
        if (!researched) return false;
        var yard = com.spaceconquest.engine.ship.ShipyardTechnology.yard(moduleType);
        if (yard != null && !state.empires().stream().anyMatch(empire ->
                empire.controlledSystemIds().contains(station.systemId())
                        && empire.unlockedTechIds().contains(com.spaceconquest.engine.ship.ShipyardTechnology.application(moduleType)))) return false;
        long reserved = com.spaceconquest.engine.industry.CultivationSpace.farmSlots(state, stationId, "")
                + com.spaceconquest.engine.industry.CultivationSpace.moduleSlots(state, station);
        int internalCultivationSlots = templateDefinition == null ? 0
                : templateDefinition.module().cultivationFacilityCapacitySlots();
        reserved = Math.max(0, reserved - internalCultivationSlots);
        var sensor = com.spaceconquest.engine.ship.SensorModuleCatalog.module(moduleType);
        if (StationModule.TYPE_REPAIR_WORKSHOP.equals(moduleType))
            return reserved + com.spaceconquest.engine.ship.BaseRepairCatalog.module().slotSize() <= station.totalSlots();
        return reserved + (templateDefinition != null ? templateDefinition.module().slotSize()
                : yard != null ? yard.slots() : sensor == null ? Math.max(1, slotSize) : sensor.slotCost()) <= station.totalSlots();
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        OrbitalStation station = state.orbitalStations().stream()
                .filter(item -> stationId.equals(item.id())).findFirst().orElseThrow();
        var template = templateId == null ? null
                : com.spaceconquest.engine.ship.ShipyardTechnology.stationModuleTemplate(templateId);
        double mass = template != null ? template.module().dryMassKg() : dryMassKg > 0.0 ? dryMassKg : 10_000.0;
        var factoryDesign = productionApplicationId == null ? null
                : com.spaceconquest.engine.macrostructure.OrbitalFactoryModuleDesign.create(
                        productionApplicationId, productionSophistication, productionSize);
        StationModule module = factoryDesign != null ? factoryDesign.module("mod_" + UUID.randomUUID())
                : template != null ? copyTemplate(template.module())
                : new StationModule("mod_" + UUID.randomUUID(), moduleName == null ? moduleType : moduleName, moduleType,
                Math.max(1, slotSize), mass, powerDrawKw, powerOutputKw, Map.of(),
                professionId == null ? "technician" : professionId, Math.max(0, requiredWorkers), true,
                0, 0, Math.max(0, cargoCapacityKg));
        if (template != null && template.combatModule() != null) {
            var combatModule = template.combatModule();
            String researchOwnerId = researchOwnerId(state, station.ownerEntityId());
            if (researchOwnerId != null) combatModule = com.spaceconquest.engine.ship.ShipApplicationProduction
                    .optimize(state, researchOwnerId, combatModule);
            module = module.withCombatModule(combatModule);
        }
        var yard = template == null ? com.spaceconquest.engine.ship.ShipyardTechnology.yard(moduleType) : null;
        if (template == null) {
            var sensor = com.spaceconquest.engine.ship.SensorModuleCatalog.stationModule(moduleType);
            if (StationModule.TYPE_REPAIR_WORKSHOP.equals(moduleType)) sensor = com.spaceconquest.engine.ship.BaseRepairCatalog.module();
            if (sensor != null) {
                module = new StationModule("mod_" + UUID.randomUUID(), sensor.name(), sensor.type(), sensor.slotSize(),
                        sensor.dryMassKg(), sensor.powerDrawKw(), 0, sensor.materialInputs(),
                        sensor.workforceProfessionId(), sensor.requiredWorkers(), true);
                mass = sensor.dryMassKg();
            }
            if (yard != null) { module = yard.module(moduleType); mass = yard.dryMassKg(); }
        }
        var constructionApplications = new ArrayList<String>();
        if (template != null) {
            constructionApplications.add(com.spaceconquest.engine.ship.ShipyardTechnology.stationModuleApplication(templateId));
            if (!template.requiredApplicationId().isBlank()) constructionApplications.add(template.requiredApplicationId());
        } else if (yard != null) {
            constructionApplications.add(com.spaceconquest.engine.ship.ShipyardTechnology.application(moduleType));
        } else {
            String moduleApplication = com.spaceconquest.engine.ship.ShipApplicationProduction.applicationId(moduleType);
            if (moduleApplication != null) constructionApplications.add(moduleApplication);
        }
        module = module.withConstructionApplicationIds(constructionApplications);
        ConstructionDeploymentProject project = new ConstructionDeploymentProject(
                "module_" + UUID.randomUUID(), "", station.systemId(),
                station.planetOrbitId(), ConstructionDeploymentProject.TYPE_STATION_MODULE,
                0.0, factoryDesign != null ? factoryDesign.constructionWork() : template != null ? template.constructionWork()
                : yard == null ? Math.max(2.0, Math.ceil(mass / 10_000.0)) : yard.constructionWork(), station.ownerEntityId(),
                factoryDesign != null ? factoryDesign.constructionMaterialsKg() : template != null ? template.constructionMaterialsKg()
                : yard == null ? ConstructionMaterialCatalog.stationModule(mass) : yard.materialsKg(), Map.of(),
                module.name(), station.ownershipType(), station.id(), module,
                0, station.armorMaterialId(), station.armorThicknessCm(), 0.0, false);
        List<ConstructionDeploymentProject> projects = new ArrayList<>(state.constructionProjects());
        projects.add(project);
        return state.withConstructionProjects(projects);
    }

    private boolean matchesTemplate(StationModule template) {
        return java.util.Objects.equals(moduleType, template.type())
                && Double.compare(dryMassKg, template.dryMassKg()) == 0
                && Double.compare(powerDrawKw, template.powerDrawKw()) == 0
                && Double.compare(powerOutputKw, template.powerOutputKw()) == 0
                && java.util.Objects.equals(professionId, template.workforceProfessionId())
                && Double.compare(cargoCapacityKg, template.cargoCapacityKg()) == 0;
    }

    private boolean matchesFactoryTemplate(StationModule template) {
        return java.util.Objects.equals(moduleType, template.type()) && slotSize == template.slotSize()
                && Double.compare(powerDrawKw, template.powerDrawKw()) == 0
                && Double.compare(powerOutputKw, template.powerOutputKw()) == 0
                && java.util.Objects.equals(professionId, template.workforceProfessionId())
                && Double.compare(cargoCapacityKg, template.cargoCapacityKg()) == 0;
    }

    private static StationModule copyTemplate(StationModule template) {
        return new StationModule("mod_" + UUID.randomUUID(), template.name(), template.type(), template.slotSize(),
                template.dryMassKg(), template.powerDrawKw(), template.powerOutputKw(),
                template.powerStorageCapacityKwh(), template.materialInputs(),
                template.workforceProfessionId(), template.requiredWorkers(), true, 0, 0,
                template.cargoCapacityKg(), template.fuelStorageCapacityKg(),
                template.habitationSupportCapacity(), template.foodProductionCapacityKgPerDay(),
                template.cultivationFacilityCapacitySlots(), template.resourceRecovery(), null, null,
                template.powerFuelMaterialId(), template.powerFuelKgPerDay(), template.productionApplicationId(),
                template.powerStorageChargeKw(), template.powerStorageDischargeKw(),
                template.powerOutputMaterialGradeFamilyId(), template.powerOutputKwByMaterialGrade(),
                template.installedMaterialGradeMassKg()).withHabitationAtmosphereProfile(
                        template.habitationAtmosphereProfileId());
    }

    private static String researchOwnerId(GameState state, String ownerEntityId) {
        if (state.empires().stream().anyMatch(empire -> empire.id().equals(ownerEntityId))) return ownerEntityId;
        return state.corporations().stream().filter(corporation -> corporation.id().equals(ownerEntityId))
                .map(com.spaceconquest.engine.Corporation::empireId).findFirst().orElse(null);
    }
}
