package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;
import java.util.HashMap;
import java.util.Map;

/** Daily output and fuel requirements for grid-connected generation facilities. */
public final class PowerPlantCatalog {
    public enum Environment { ANY, SOLAR, ATMOSPHERE, LIQUID_WATER, GEOTHERMAL }
    public enum DispatchMode { PRIORITY, FIRM, BALANCING }
    public record Plant(double kwPerTier, int requiredWorkers, String requiredTechnology,
                        String fuelMaterialId, double fuelKgPerTierDay, Environment environment,
                        double atmosphericTransmission, String workerProfessionId,
                        Map<String, Double> constructionMaterialsKg, double constructionWorkHoursPerTier,
                        double operatingCapitalCredits, int shortageObservationTurns, double expansionWorkHoursPerTier,
                        String outputMaterialGradeFamilyId, int outputReferenceGrade,
                        Map<Integer, Double> outputKwByMaterialGrade, DispatchMode dispatchMode) {
        public Plant(double kwPerTier, int requiredWorkers, String requiredTechnology,
                     String fuelMaterialId, double fuelKgPerTierDay, Environment environment,
                     double atmosphericTransmission, String workerProfessionId,
                     Map<String, Double> constructionMaterialsKg, double constructionWorkHoursPerTier,
                     double operatingCapitalCredits, int shortageObservationTurns,
                     double expansionWorkHoursPerTier) {
            this(kwPerTier, requiredWorkers, requiredTechnology, fuelMaterialId, fuelKgPerTierDay,
                    environment, atmosphericTransmission, workerProfessionId, constructionMaterialsKg,
                    constructionWorkHoursPerTier, operatingCapitalCredits, shortageObservationTurns,
                    expansionWorkHoursPerTier, null, 0, Map.of(), DispatchMode.FIRM);
        }

        public Plant {
            kwPerTier = com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(kwPerTier);
            fuelKgPerTierDay = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(fuelKgPerTierDay);
            constructionMaterialsKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(constructionMaterialsKg);
            outputKwByMaterialGrade = outputKwByMaterialGrade == null ? Map.of()
                    : outputKwByMaterialGrade.entrySet().stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                    Map.Entry::getKey, entry -> com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(entry.getValue())));
            dispatchMode = dispatchMode == null ? DispatchMode.FIRM : dispatchMode;
            if (!Double.isFinite(kwPerTier) || kwPerTier <= 0 || requiredWorkers <= 0 || requiredTechnology == null
                    || !Double.isFinite(fuelKgPerTierDay) || fuelKgPerTierDay < 0
                    || (fuelMaterialId == null ? fuelKgPerTierDay != 0 : fuelKgPerTierDay <= 0) || environment == null
                    || !Double.isFinite(atmosphericTransmission) || atmosphericTransmission < 0 || atmosphericTransmission > 1
                    || workerProfessionId == null || constructionMaterialsKg.isEmpty()
                    || constructionMaterialsKg.values().stream().anyMatch(kg -> kg == null || !Double.isFinite(kg) || kg <= 0)
                    || !Double.isFinite(constructionWorkHoursPerTier) || constructionWorkHoursPerTier <= 0
                    || !Double.isFinite(expansionWorkHoursPerTier) || expansionWorkHoursPerTier <= 0
                    || !Double.isFinite(operatingCapitalCredits) || operatingCapitalCredits <= 0 || shortageObservationTurns < 1
                    || outputReferenceGrade < 0 || outputKwByMaterialGrade.entrySet().stream().anyMatch(entry ->
                    entry.getKey() < 1 || !Double.isFinite(entry.getValue()) || entry.getValue() <= 0)
                    || (outputMaterialGradeFamilyId == null) != outputKwByMaterialGrade.isEmpty()
                    || (outputMaterialGradeFamilyId == null && outputReferenceGrade != 0)
                    || (outputMaterialGradeFamilyId != null && (outputReferenceGrade < 1
                    || !outputKwByMaterialGrade.containsKey(outputReferenceGrade)))
                    )
                throw new IllegalArgumentException("Invalid power plant application data");
        }

        public Plant withDispatchMode(DispatchMode mode) {
            return new Plant(kwPerTier, requiredWorkers, requiredTechnology, fuelMaterialId, fuelKgPerTierDay,
                    environment, atmosphericTransmission, workerProfessionId, constructionMaterialsKg,
                    constructionWorkHoursPerTier, operatingCapitalCredits, shortageObservationTurns,
                    expansionWorkHoursPerTier, outputMaterialGradeFamilyId, outputReferenceGrade,
                    outputKwByMaterialGrade, mode);
        }
    }
    private static final Map<String, Plant> PLANTS = load();
    private static Map<String, Plant> load() {
        var plants = new HashMap<String, Plant>();
        try {
            for (var technology : DataModelLoader.loadTechnologies()) for (var application : technology.applications())
                if (application.powerPlant() != null && plants.put(application.id(), application.powerPlant()) != null)
                    throw new IllegalArgumentException("Duplicate power plant application: " + application.id());
        } catch (java.io.IOException exception) { throw new IllegalStateException("Cannot load power plant applications", exception); }
        return Map.copyOf(plants);
    }

    private PowerPlantCatalog() {}

    public static Plant find(String applicationId) {
        return applicationId == null ? null : PLANTS.get(applicationId);
    }
    public static Plant forFacility(IndustrialFacility facility) {
        var installed = DevelopedFactory.installation(facility);
        if (installed == null) return find(facility.applicationId());
        var definition = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(facility.applicationId());
        var generation = definition == null ? null : definition.generation(installed.sophistication());
        var applicationPlant = find(facility.applicationId());
        var plant = generation == null || generation.powerPlant() == null ? applicationPlant : generation.powerPlant();
        return plant == null || applicationPlant == null ? plant : plant.withDispatchMode(applicationPlant.dispatchMode());
    }

    public static double installedMaterialOutputMultiplier(Plant plant, IndustrialFacility facility) {
        if (plant == null || facility == null || plant.outputMaterialGradeFamilyId() == null) return 1.0;
        var installation = DevelopedFactory.installation(facility);
        if (installation == null) return 1.0;
        var grades = installation.installedMaterialGradeMassKg()
                .getOrDefault(plant.outputMaterialGradeFamilyId(), Map.of());
        double totalMass = grades.values().stream().mapToDouble(Double::doubleValue).sum();
        if (totalMass <= 0) return 1.0;
        double referenceOutput = plant.outputKwByMaterialGrade().get(plant.outputReferenceGrade());
        if (referenceOutput <= 0) return 1.0;
        return grades.entrySet().stream().mapToDouble(entry -> entry.getValue()
                * plant.outputKwByMaterialGrade().getOrDefault(entry.getKey(), referenceOutput)
                / referenceOutput).sum() / totalMass;
    }

    public static double effectiveKwPerTier(Plant plant, IndustrialFacility facility) {
        return plant.kwPerTier() * installedMaterialOutputMultiplier(plant, facility);
    }

    public static Map<String, Plant> all() {
        return PLANTS;
    }
}
