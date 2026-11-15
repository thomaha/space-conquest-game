package com.spaceconquest.engine;

import com.spaceconquest.engine.technology.ResearchVarianceResult;

import java.util.List;

/**
 * Represents a practical application unlocked and improved by researching technologies.
 *
 * @param id                   unique identifier of the technical application
 * @param name                 display name of the application
 * @param description          detailed description of the application and its function
 * @param requiredTechnologies list of prerequisite technology IDs required for this application
 * @param affectedFactors      list of gameplay factors/metrics affected (e.g. power_production, food_production)
 * @param costToBuildPerUnit   base construction/production cost in work hours per unit
 * @param requiredMaterials    list of material IDs required to manufacture the application
 * @param complexity           how challenging the application is to produce
 * @param combatModule         optional application-defined installed combat hardware
 * @param effectStats          operational capabilities scaled by researched performance modifiers
 * @param productionRecipe     optional application-defined industrial input and output recipe
 */
public record TechnicalApplication(
    String id,
    String name,
    String description,
    List<String> requiredTechnologies,
    List<String> affectedFactors,
    double costToBuildPerUnit,
    List<String> requiredMaterials,
    int complexity,
    com.spaceconquest.engine.ship.ShipModule combatModule,
    List<String> effectStats,
    com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
    com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware,
    Double researchPoints,
    Double refinementResearchPoints,
    com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
    com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve,
    com.spaceconquest.engine.ship.ShipyardTechnology shipyardTechnology,
    com.spaceconquest.engine.ship.HullTechnology hullTechnology,
    com.spaceconquest.engine.ship.ShipModule miningModule,
    com.spaceconquest.engine.logistics.InfrastructureService infrastructureService,
    com.spaceconquest.engine.industry.SurveyCapability surveyCapability,
    com.spaceconquest.engine.technology.DevelopmentDefinition development,
    com.spaceconquest.engine.ship.ShipFuelCapability shipFuelCapability,
    com.spaceconquest.engine.technology.AsteroidMiningBaseCapability asteroidMiningBase,
    java.util.Map<String, java.util.Map<String, Double>> shipComponentMaterialsKg,
    com.spaceconquest.engine.ship.ShipModule shipModule,
    com.spaceconquest.engine.ship.ShipTankCapability shipTankCapability,
    com.spaceconquest.engine.ship.ShipDriveCapability shipDriveCapability,
    com.spaceconquest.engine.economy.ResidentialBuildingCapability residentialBuildingCapability
) {
    /** Preserves the prior canonical data shape for applications without housing capability data. */
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
            List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials, int complexity,
            com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
            com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
            com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware, Double researchPoints, Double refinementResearchPoints,
            com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
            com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve,
            com.spaceconquest.engine.ship.ShipyardTechnology shipyardTechnology,
            com.spaceconquest.engine.ship.HullTechnology hullTechnology,
            com.spaceconquest.engine.ship.ShipModule miningModule,
            com.spaceconquest.engine.logistics.InfrastructureService infrastructureService,
            com.spaceconquest.engine.industry.SurveyCapability surveyCapability,
            com.spaceconquest.engine.technology.DevelopmentDefinition development,
            com.spaceconquest.engine.ship.ShipFuelCapability shipFuelCapability,
            com.spaceconquest.engine.technology.AsteroidMiningBaseCapability asteroidMiningBase,
            java.util.Map<String, java.util.Map<String, Double>> shipComponentMaterialsKg,
            com.spaceconquest.engine.ship.ShipModule shipModule,
            com.spaceconquest.engine.ship.ShipTankCapability shipTankCapability,
            com.spaceconquest.engine.ship.ShipDriveCapability shipDriveCapability) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials,
                complexity, combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints,
                refinementResearchPoints, powerPlant, operatingReserve, shipyardTechnology, hullTechnology,
                miningModule, infrastructureService, surveyCapability, development, shipFuelCapability,
                asteroidMiningBase, shipComponentMaterialsKg, shipModule, shipTankCapability, shipDriveCapability, null);
    }
    /** Keeps the current canonical data shape available while drive data moves into applications. */
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
            List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials, int complexity,
            com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
            com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
            com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware, Double researchPoints, Double refinementResearchPoints,
            com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
            com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve,
            com.spaceconquest.engine.ship.ShipyardTechnology shipyardTechnology,
            com.spaceconquest.engine.ship.HullTechnology hullTechnology,
            com.spaceconquest.engine.ship.ShipModule miningModule,
            com.spaceconquest.engine.logistics.InfrastructureService infrastructureService,
            com.spaceconquest.engine.industry.SurveyCapability surveyCapability,
            com.spaceconquest.engine.technology.DevelopmentDefinition development,
            com.spaceconquest.engine.ship.ShipFuelCapability shipFuelCapability,
            com.spaceconquest.engine.technology.AsteroidMiningBaseCapability asteroidMiningBase,
            java.util.Map<String, java.util.Map<String, Double>> shipComponentMaterialsKg,
            com.spaceconquest.engine.ship.ShipModule shipModule,
            com.spaceconquest.engine.ship.ShipTankCapability shipTankCapability) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials,
                complexity, combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints,
                refinementResearchPoints, powerPlant, operatingReserve, shipyardTechnology, hullTechnology,
                miningModule, infrastructureService, surveyCapability, development, shipFuelCapability,
                asteroidMiningBase, shipComponentMaterialsKg, shipModule, shipTankCapability, null);
    }
    /** Keeps the prior canonical data shape available to Java callers during module data migration. */
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
            List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials, int complexity,
            com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
            com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
            com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware, Double researchPoints, Double refinementResearchPoints,
            com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
            com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve,
            com.spaceconquest.engine.ship.ShipyardTechnology shipyardTechnology,
            com.spaceconquest.engine.ship.HullTechnology hullTechnology,
            com.spaceconquest.engine.ship.ShipModule miningModule,
            com.spaceconquest.engine.logistics.InfrastructureService infrastructureService,
            com.spaceconquest.engine.industry.SurveyCapability surveyCapability,
            com.spaceconquest.engine.technology.DevelopmentDefinition development,
            com.spaceconquest.engine.ship.ShipFuelCapability shipFuelCapability,
            com.spaceconquest.engine.technology.AsteroidMiningBaseCapability asteroidMiningBase,
            java.util.Map<String, java.util.Map<String, Double>> shipComponentMaterialsKg,
            com.spaceconquest.engine.ship.ShipModule shipModule) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials,
                complexity, combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints,
                refinementResearchPoints, powerPlant, operatingReserve, shipyardTechnology, hullTechnology,
                miningModule, infrastructureService, surveyCapability, development, shipFuelCapability,
                asteroidMiningBase, shipComponentMaterialsKg, shipModule, null);
    }
    /** Keeps the former canonical data shape available to Java callers during capability migration. */
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
            List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials, int complexity,
            com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
            com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
            com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware, Double researchPoints, Double refinementResearchPoints,
            com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
            com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve,
            com.spaceconquest.engine.ship.ShipyardTechnology shipyardTechnology,
            com.spaceconquest.engine.ship.HullTechnology hullTechnology,
            com.spaceconquest.engine.ship.ShipModule miningModule,
            com.spaceconquest.engine.logistics.InfrastructureService infrastructureService,
            com.spaceconquest.engine.industry.SurveyCapability surveyCapability,
            com.spaceconquest.engine.technology.DevelopmentDefinition development,
            com.spaceconquest.engine.ship.ShipFuelCapability shipFuelCapability,
            com.spaceconquest.engine.technology.AsteroidMiningBaseCapability asteroidMiningBase,
            java.util.Map<String, java.util.Map<String, Double>> shipComponentMaterialsKg) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials,
                complexity, combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints,
                refinementResearchPoints, powerPlant, operatingReserve, shipyardTechnology, hullTechnology,
                miningModule, infrastructureService, surveyCapability, development, shipFuelCapability,
                asteroidMiningBase, shipComponentMaterialsKg, null, null);
    }
    /** Backward-compatible full constructor for applications without component material overrides. */
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
            List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials, int complexity,
            com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
            com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
            com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware, Double researchPoints, Double refinementResearchPoints,
            com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
            com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve,
            com.spaceconquest.engine.ship.ShipyardTechnology shipyardTechnology,
            com.spaceconquest.engine.ship.HullTechnology hullTechnology,
            com.spaceconquest.engine.ship.ShipModule miningModule,
            com.spaceconquest.engine.logistics.InfrastructureService infrastructureService,
            com.spaceconquest.engine.industry.SurveyCapability surveyCapability,
            com.spaceconquest.engine.technology.DevelopmentDefinition development,
            com.spaceconquest.engine.ship.ShipFuelCapability shipFuelCapability,
            com.spaceconquest.engine.technology.AsteroidMiningBaseCapability asteroidMiningBase) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials,
                complexity, combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints,
                refinementResearchPoints, powerPlant, operatingReserve, shipyardTechnology, hullTechnology,
                miningModule, infrastructureService, surveyCapability, development, shipFuelCapability,
                asteroidMiningBase, null);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
            List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials, int complexity,
            com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
            com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
            com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware, Double researchPoints, Double refinementResearchPoints,
            com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
            com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve,
            com.spaceconquest.engine.ship.ShipyardTechnology shipyardTechnology,
            com.spaceconquest.engine.ship.HullTechnology hullTechnology,
            com.spaceconquest.engine.ship.ShipModule miningModule,
            com.spaceconquest.engine.logistics.InfrastructureService infrastructureService,
            com.spaceconquest.engine.industry.SurveyCapability surveyCapability,
            com.spaceconquest.engine.technology.DevelopmentDefinition development,
            com.spaceconquest.engine.ship.ShipFuelCapability shipFuelCapability) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials,
                complexity, combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints,
                refinementResearchPoints, powerPlant, operatingReserve, shipyardTechnology, hullTechnology,
                miningModule, infrastructureService, surveyCapability, development, shipFuelCapability, null);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
            List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials, int complexity,
            com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
            com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
            com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware, Double researchPoints, Double refinementResearchPoints,
            com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
            com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve,
            com.spaceconquest.engine.ship.ShipyardTechnology shipyardTechnology,
            com.spaceconquest.engine.ship.HullTechnology hullTechnology, com.spaceconquest.engine.ship.ShipModule miningModule,
            com.spaceconquest.engine.logistics.InfrastructureService infrastructureService,
            com.spaceconquest.engine.industry.SurveyCapability surveyCapability,
            com.spaceconquest.engine.technology.DevelopmentDefinition development) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials, complexity,
                combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints, refinementResearchPoints,
                powerPlant, operatingReserve, shipyardTechnology, hullTechnology, miningModule, infrastructureService, surveyCapability, development, null);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
            List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials, int complexity,
            com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
            com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
            com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware, Double researchPoints, Double refinementResearchPoints,
            com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
            com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve,
            com.spaceconquest.engine.ship.ShipyardTechnology shipyardTechnology,
            com.spaceconquest.engine.ship.HullTechnology hullTechnology, com.spaceconquest.engine.ship.ShipModule miningModule,
            com.spaceconquest.engine.logistics.InfrastructureService infrastructureService,
            com.spaceconquest.engine.industry.SurveyCapability surveyCapability) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials, complexity,
                combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints, refinementResearchPoints,
                powerPlant, operatingReserve, shipyardTechnology, hullTechnology, miningModule, infrastructureService, surveyCapability, null);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
            List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials, int complexity,
            com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
            com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
            com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware, Double researchPoints, Double refinementResearchPoints,
            com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
            com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve,
            com.spaceconquest.engine.ship.ShipyardTechnology shipyardTechnology,
            com.spaceconquest.engine.ship.HullTechnology hullTechnology, com.spaceconquest.engine.ship.ShipModule miningModule,
            com.spaceconquest.engine.logistics.InfrastructureService infrastructureService) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials, complexity,
                combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints, refinementResearchPoints,
                powerPlant, operatingReserve, shipyardTechnology, hullTechnology, miningModule, infrastructureService, null);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
            List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials, int complexity,
            com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
            com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
            com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware, Double researchPoints, Double refinementResearchPoints,
            com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
            com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve,
            com.spaceconquest.engine.ship.ShipyardTechnology shipyardTechnology,
            com.spaceconquest.engine.ship.HullTechnology hullTechnology, com.spaceconquest.engine.ship.ShipModule miningModule) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials, complexity,
                combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints, refinementResearchPoints,
                powerPlant, operatingReserve, shipyardTechnology, hullTechnology, miningModule, null);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
            List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials, int complexity,
            com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
            com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
            com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware, Double researchPoints, Double refinementResearchPoints,
            com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
            com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve,
            com.spaceconquest.engine.ship.ShipyardTechnology shipyardTechnology, com.spaceconquest.engine.ship.HullTechnology hullTechnology) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials, complexity,
                combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints, refinementResearchPoints, powerPlant,
                operatingReserve, shipyardTechnology, hullTechnology, null);
    }
    public TechnicalApplication {
        if (development != null && powerPlant != null && (development.generation(1) == null
                || !powerPlant.equals(development.generation(1).powerPlant())))
            throw new IllegalArgumentException("Default generator must match generation one: " + id);
        if (development != null && productionRecipe != null && (development.generation(1) == null
                || !productionRecipe.equals(development.generation(1).recipe())))
            throw new IllegalArgumentException("Default factory recipe must match generation one: " + id);
        requiredTechnologies = requiredTechnologies == null ? List.of() : List.copyOf(requiredTechnologies);
        affectedFactors = affectedFactors == null ? List.of() : List.copyOf(affectedFactors);
        requiredMaterials = requiredMaterials == null ? List.of() : List.copyOf(requiredMaterials);
        effectStats = effectStats == null ? List.of() : List.copyOf(effectStats);
        if (shipComponentMaterialsKg == null) shipComponentMaterialsKg = java.util.Map.of();
        else {
            var componentBills = new java.util.HashMap<String, java.util.Map<String, Double>>();
            shipComponentMaterialsKg.forEach((moduleId, bill) -> {
                if (moduleId == null || moduleId.isBlank() || bill == null || bill.isEmpty()
                        || bill.values().stream().anyMatch(value -> value == null || !Double.isFinite(value) || value <= 0))
                    throw new IllegalArgumentException("Invalid ship component material bill for " + id);
                componentBills.put(moduleId, java.util.Map.copyOf(bill));
            });
            shipComponentMaterialsKg = java.util.Map.copyOf(componentBills);
        }
        if (shipModule != null) {
            var materialBill = shipComponentMaterialsKg.get(shipModule.id());
            double productKg = productionRecipe == null ? shipModule.dryMassKg()
                    : productionRecipe.outputsKg().getOrDefault(shipModule.id(), 0.0);
            double billKg = materialBill == null ? 0 : materialBill.values().stream().mapToDouble(Double::doubleValue).sum();
            boolean recipeProducesInstalledItem = materialBill != null && productionRecipe != null
                    && productionRecipe.outputsKg().entrySet().stream().anyMatch(output ->
                    materialBill.containsKey(output.getKey())
                            && Math.abs(materialBill.get(output.getKey()) - output.getValue()) <= 1e-6);
            if (materialBill == null
                    || !Double.isFinite(shipModule.dryMassKg()) || shipModule.dryMassKg() <= 0
                    || Math.abs(productKg - shipModule.dryMassKg()) > 1e-6 && !recipeProducesInstalledItem
                    || Math.abs(billKg - shipModule.dryMassKg()) > 1e-6
                    || productionRecipe == null && (Math.abs(billKg - shipModule.dryMassKg()) > 1e-6
                    || !materialBill.equals(shipModule.materialCostsKg())))
                throw new IllegalArgumentException("Application ship module must match its product mass and material bill: " + id);
        }
        if (shipTankCapability != null && shipModule == null)
            throw new IllegalArgumentException("Tank capability requires an application-defined ship module: " + id);
        if (shipDriveCapability != null && !shipComponentMaterialsKg.containsKey(shipDriveCapability.moduleId())
                && (shipModule == null || !shipDriveCapability.moduleId().equals(shipModule.id())))
            throw new IllegalArgumentException("Drive capability requires a produced ship component: " + id);
        for (Double points : new Double[]{researchPoints, refinementResearchPoints})
            if (points != null && (!Double.isFinite(points) || points <= 0))
                throw new IllegalArgumentException("Invalid application research cost for " + id);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
                                List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials,
                                int complexity, com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
                                com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
                                com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware, Double researchPoints, Double refinementResearchPoints,
                                com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
                                com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve,
                                com.spaceconquest.engine.ship.ShipyardTechnology shipyardTechnology) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials, complexity,
                combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints, refinementResearchPoints, powerPlant, operatingReserve, shipyardTechnology, null);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
                                List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials,
                                int complexity, com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
                                com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
                                com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware,
                                Double researchPoints, Double refinementResearchPoints,
                                com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant,
                                com.spaceconquest.engine.industry.OperatingReservePolicy operatingReserve) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials,
                complexity, combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints,
                refinementResearchPoints, powerPlant, operatingReserve, null);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
                                List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials,
                                int complexity, com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
                                com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
                                com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware,
                                Double researchPoints, Double refinementResearchPoints,
                                com.spaceconquest.engine.industry.PowerPlantCatalog.Plant powerPlant) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials,
                complexity, combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints, refinementResearchPoints, powerPlant, null);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
                                List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials,
                                int complexity, com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
                                com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
                                com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware,
                                Double researchPoints, Double refinementResearchPoints) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials,
                complexity, combatModule, effectStats, productionRecipe, auxiliaryHardware, researchPoints, refinementResearchPoints, null);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
                                List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials,
                                int complexity, com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
                                com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe,
                                com.spaceconquest.engine.combat.AuxiliaryHardware auxiliaryHardware) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials,
                complexity, combatModule, effectStats, productionRecipe, auxiliaryHardware, null, null);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
                                List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials,
                                int complexity, com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats,
                                com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe productionRecipe) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials,
                complexity, combatModule, effectStats, productionRecipe, null);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
                                List<String> affectedFactors, double costToBuildPerUnit,
                                List<String> requiredMaterials, int complexity) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials,
                complexity, null, List.of(), null);
    }
    public TechnicalApplication(String id, String name, String description, List<String> requiredTechnologies,
                                List<String> affectedFactors, double costToBuildPerUnit, List<String> requiredMaterials,
                                int complexity, com.spaceconquest.engine.ship.ShipModule combatModule, List<String> effectStats) {
        this(id, name, description, requiredTechnologies, affectedFactors, costToBuildPerUnit, requiredMaterials,
                complexity, combatModule, effectStats, null);
    }
    /** Work hours per unit after applying the selected development path. */
    public double calculateOptimizedUnitCost(ResearchVarianceResult modifiers) {
        return costToBuildPerUnit * modifiers.costMultiplier();
    }

    /** Manufacturing complexity after applying the path, with a minimum of one. */
    public int calculateOptimizedComplexity(ResearchVarianceResult modifiers) {
        return Math.max(1, complexity + modifiers.complexityShift());
    }

    /**
     * Calculates the optimized unit cost based on optimization level.
     * Formula: Optimized unit cost = Base cost * 0.9^Optimization level
     *
     * @param optimizationLevel the number of optimization levels applied
     * @return the optimized cost per unit in work hours
     */
    public double calculateOptimizedUnitCost(int optimizationLevel) {
        return costToBuildPerUnit * Math.pow(0.9, optimizationLevel);
    }

    /**
     * Calculates the optimized complexity based on optimization level and random factor R.
     * Formula: Optimized complexity = Base complexity - (optimization level * R)
     *
     * @param optimizationLevel the number of optimization levels applied
     * @param r                 random scaling factor
     * @return the optimized complexity rating (minimum 1)
     */
    public int calculateOptimizedComplexity(int optimizationLevel, double r) {
        int optimized = (int) Math.round(complexity - (optimizationLevel * r));
        return Math.max(1, optimized);
    }
}
