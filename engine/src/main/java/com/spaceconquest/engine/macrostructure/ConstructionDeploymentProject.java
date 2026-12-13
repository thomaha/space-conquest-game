package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.PhysicalUnitRounding;

import java.util.Map;

/**
 * Tracks daily assembly of orbital stations, elevators and station modules.
 *
 * @param projectId               unique project identifier
 * @param constructionShipId      construction ship platform ID
 * @param targetSystemId          target solar system ID
 * @param targetCelestialId       target planet, moon or orbit coordinate ID
 * @param targetStructureType     project type (ORBITAL_STATION, SPACE_ELEVATOR, STATION_MODULE)
 * @param accumulatedProgressTurns turns of construction completed
 * @param requiredProgressTurns    total turns required to complete assembly
 * @param requiredMaterialsKg     physical construction bill
 * @param consumedMaterialsKg     materials bought and incorporated during construction
 * @param isCompleted             true if deployment is finished
 * @param stagedMaterialsKg       unloaded usable stock awaiting storage capacity
 * @param recyclableMaterialsKg   recovered stock awaiting storage capacity
 * @param recoveredOreInventory   assay-preserving ore lots that overlay staged bulk stock
 */
public record ConstructionDeploymentProject(
        String projectId,
        String constructionShipId,
        String targetSystemId,
        String targetCelestialId,
        String targetStructureType,
        double accumulatedProgressTurns,
        double requiredProgressTurns,
        String ownerEntityId,
        Map<String, Double> requiredMaterialsKg,
        Map<String, Double> consumedMaterialsKg,
        String structureName,
        String ownershipType,
        String targetStationId,
        StationModule plannedModule,
        int totalSlots,
        String armorMaterialId,
        double armorThicknessCm,
        double throughputCapacityKgPerTurn,
        boolean isCompleted,
        Double parkingAltitudeKm,
        String stationBlueprintId,
        Map<String, Double> consumedMaterialSourcesKg,
        String structuralMaterialId,
        ConstructorDeliveryOrder constructorDeliveryOrder,
        Map<String, Double> stagedMaterialsKg,
        Map<String, Double> recyclableMaterialsKg,
        com.spaceconquest.engine.industry.OreInventory recoveredOreInventory,
        OrbitalYardMethod orbitalYardMethod
) {
    public enum OrbitalYardMethod { NONE, ONE_SHOT, REUSABLE }
    public enum ConstructorDeliveryOrder {
        REQUIRED_MATERIALS_ONLY,
        UNLOAD_ALL_AND_RELEASE,
        UNLOAD_ALL_AND_CONSUME
    }
    public static final String TYPE_ORBITAL_STATION = "ORBITAL_STATION";
    public static final String TYPE_SPACE_ELEVATOR = "SPACE_ELEVATOR";
    public static final String TYPE_OUTPOST = "OUTPOST";
    public static final String TYPE_STATION_MODULE = "STATION_MODULE";
    public static final String TYPE_STATION_FRAME_EXPANSION = "STATION_FRAME_EXPANSION";

    public ConstructionDeploymentProject {
        throughputCapacityKgPerTurn = PhysicalUnitRounding.kilograms(throughputCapacityKgPerTurn);
        if (parkingAltitudeKm != null && (!Double.isFinite(parkingAltitudeKm) || parkingAltitudeKm <= 0))
            throw new IllegalArgumentException("Parking altitude must be finite and positive");
        requiredMaterialsKg = PhysicalUnitRounding.kilograms(requiredMaterialsKg);
        consumedMaterialsKg = PhysicalUnitRounding.kilograms(consumedMaterialsKg);
        consumedMaterialSourcesKg = PhysicalUnitRounding.kilograms(consumedMaterialSourcesKg);
        structuralMaterialId = structuralMaterialId == null ? "" : structuralMaterialId.trim();
        constructorDeliveryOrder = constructorDeliveryOrder == null
                ? ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY : constructorDeliveryOrder;
        stagedMaterialsKg = cleanStock(stagedMaterialsKg);
        recyclableMaterialsKg = cleanStock(recyclableMaterialsKg);
        recoveredOreInventory = recoveredOreInventory == null
                ? com.spaceconquest.engine.industry.OreInventory.empty() : recoveredOreInventory;
        orbitalYardMethod = orbitalYardMethod == null ? OrbitalYardMethod.NONE : orbitalYardMethod;
        validateStock(stagedMaterialsKg);
        validateStock(recyclableMaterialsKg);
        validateRecoveredOre(recoveredOreInventory, stagedMaterialsKg, recyclableMaterialsKg);
    }

    public ConstructionDeploymentProject(String projectId, String constructionShipId, String targetSystemId,
            String targetCelestialId, String targetStructureType, double accumulatedProgressTurns,
            double requiredProgressTurns, String ownerEntityId, Map<String, Double> requiredMaterialsKg,
            Map<String, Double> consumedMaterialsKg, String structureName, String ownershipType,
            String targetStationId, StationModule plannedModule, int totalSlots, String armorMaterialId,
            double armorThicknessCm, double throughputCapacityKgPerTurn, boolean isCompleted,
            Double parkingAltitudeKm, String stationBlueprintId, Map<String, Double> consumedMaterialSourcesKg,
            String structuralMaterialId, ConstructorDeliveryOrder constructorDeliveryOrder,
            Map<String, Double> stagedMaterialsKg, Map<String, Double> recyclableMaterialsKg,
            com.spaceconquest.engine.industry.OreInventory recoveredOreInventory) {
        this(projectId, constructionShipId, targetSystemId, targetCelestialId, targetStructureType,
                accumulatedProgressTurns, requiredProgressTurns, ownerEntityId, requiredMaterialsKg,
                consumedMaterialsKg, structureName, ownershipType, targetStationId, plannedModule, totalSlots,
                armorMaterialId, armorThicknessCm, throughputCapacityKgPerTurn, isCompleted, parkingAltitudeKm,
                stationBlueprintId, consumedMaterialSourcesKg, structuralMaterialId, constructorDeliveryOrder,
                stagedMaterialsKg, recyclableMaterialsKg, recoveredOreInventory, OrbitalYardMethod.NONE);
    }

    public ConstructionDeploymentProject(String projectId, String constructionShipId, String targetSystemId,
            String targetCelestialId, String targetStructureType, double accumulatedProgressTurns,
            double requiredProgressTurns, String ownerEntityId, Map<String, Double> requiredMaterialsKg,
            Map<String, Double> consumedMaterialsKg, String structureName, String ownershipType,
            String targetStationId, StationModule plannedModule, int totalSlots, String armorMaterialId,
            double armorThicknessCm, double throughputCapacityKgPerTurn, boolean isCompleted,
            Double parkingAltitudeKm, String stationBlueprintId, Map<String, Double> consumedMaterialSourcesKg,
            String structuralMaterialId, ConstructorDeliveryOrder constructorDeliveryOrder,
            Map<String, Double> stagedMaterialsKg, Map<String, Double> recyclableMaterialsKg) {
        this(projectId, constructionShipId, targetSystemId, targetCelestialId, targetStructureType,
                accumulatedProgressTurns, requiredProgressTurns, ownerEntityId, requiredMaterialsKg,
                consumedMaterialsKg, structureName, ownershipType, targetStationId, plannedModule, totalSlots,
                armorMaterialId, armorThicknessCm, throughputCapacityKgPerTurn, isCompleted, parkingAltitudeKm,
                stationBlueprintId, consumedMaterialSourcesKg, structuralMaterialId, constructorDeliveryOrder,
                stagedMaterialsKg, recyclableMaterialsKg, com.spaceconquest.engine.industry.OreInventory.empty());
    }

    public ConstructionDeploymentProject(String projectId, String constructionShipId, String targetSystemId,
            String targetCelestialId, String targetStructureType, double accumulatedProgressTurns,
            double requiredProgressTurns, String ownerEntityId, Map<String, Double> requiredMaterialsKg,
            Map<String, Double> consumedMaterialsKg, String structureName, String ownershipType,
            String targetStationId, StationModule plannedModule, int totalSlots, String armorMaterialId,
            double armorThicknessCm, double throughputCapacityKgPerTurn, boolean isCompleted,
            Double parkingAltitudeKm, String stationBlueprintId, Map<String, Double> consumedMaterialSourcesKg,
            String structuralMaterialId) {
        this(projectId, constructionShipId, targetSystemId, targetCelestialId, targetStructureType,
                accumulatedProgressTurns, requiredProgressTurns, ownerEntityId, requiredMaterialsKg,
                consumedMaterialsKg, structureName, ownershipType, targetStationId, plannedModule,
                totalSlots, armorMaterialId, armorThicknessCm, throughputCapacityKgPerTurn, isCompleted,
                parkingAltitudeKm, stationBlueprintId, consumedMaterialSourcesKg, structuralMaterialId,
                ConstructorDeliveryOrder.REQUIRED_MATERIALS_ONLY, Map.of(), Map.of());
    }

    public ConstructionDeploymentProject(String projectId, String constructionShipId, String targetSystemId,
                                         String targetCelestialId, String targetStructureType, double accumulatedProgressTurns,
                                         double requiredProgressTurns, String ownerEntityId, Map<String, Double> requiredMaterialsKg,
                                         Map<String, Double> consumedMaterialsKg, String structureName, String ownershipType,
                                         String targetStationId, StationModule plannedModule, int totalSlots, String armorMaterialId,
                                         double armorThicknessCm, double throughputCapacityKgPerTurn, boolean isCompleted,
                                         Double parkingAltitudeKm, String stationBlueprintId,
                                         Map<String, Double> consumedMaterialSourcesKg) {
        this(projectId, constructionShipId, targetSystemId, targetCelestialId, targetStructureType,
                accumulatedProgressTurns, requiredProgressTurns, ownerEntityId, requiredMaterialsKg,
                consumedMaterialsKg, structureName, ownershipType, targetStationId, plannedModule,
                totalSlots, armorMaterialId, armorThicknessCm, throughputCapacityKgPerTurn, isCompleted,
                parkingAltitudeKm, stationBlueprintId, consumedMaterialSourcesKg, "");
    }

    public ConstructionDeploymentProject(String projectId, String constructionShipId, String targetSystemId,
                                         String targetCelestialId, String targetStructureType, double accumulatedProgressTurns,
                                         double requiredProgressTurns, String ownerEntityId, Map<String, Double> requiredMaterialsKg,
                                         Map<String, Double> consumedMaterialsKg, String structureName, String ownershipType,
                                         String targetStationId, StationModule plannedModule, int totalSlots, String armorMaterialId,
                                         double armorThicknessCm, double throughputCapacityKgPerTurn, boolean isCompleted) {
        this(projectId, constructionShipId, targetSystemId, targetCelestialId, targetStructureType, accumulatedProgressTurns,
                requiredProgressTurns, ownerEntityId, requiredMaterialsKg, consumedMaterialsKg, structureName, ownershipType,
                targetStationId, plannedModule, totalSlots, armorMaterialId, armorThicknessCm,
                throughputCapacityKgPerTurn, isCompleted, null, null, Map.of());
    }

    public ConstructionDeploymentProject(String projectId, String constructionShipId, String targetSystemId,
                                         String targetCelestialId, String targetStructureType, double accumulatedProgressTurns,
                                         double requiredProgressTurns, String ownerEntityId, Map<String, Double> requiredMaterialsKg,
                                         Map<String, Double> consumedMaterialsKg, String structureName, String ownershipType,
                                         String targetStationId, StationModule plannedModule, int totalSlots, String armorMaterialId,
                                         double armorThicknessCm, double throughputCapacityKgPerTurn, boolean isCompleted,
                                         Double parkingAltitudeKm) {
        this(projectId, constructionShipId, targetSystemId, targetCelestialId, targetStructureType,
                accumulatedProgressTurns, requiredProgressTurns, ownerEntityId, requiredMaterialsKg,
                consumedMaterialsKg, structureName, ownershipType, targetStationId, plannedModule, totalSlots,
                armorMaterialId, armorThicknessCm, throughputCapacityKgPerTurn, isCompleted, parkingAltitudeKm, null, Map.of());
    }

    public ConstructionDeploymentProject(String projectId, String constructionShipId, String targetSystemId,
                                         String targetCelestialId, String targetStructureType, double accumulatedProgressTurns,
                                         double requiredProgressTurns, String ownerEntityId, Map<String, Double> requiredMaterialsKg,
                                         Map<String, Double> consumedMaterialsKg, String structureName, String ownershipType,
                                         String targetStationId, StationModule plannedModule, int totalSlots, String armorMaterialId,
                                         double armorThicknessCm, double throughputCapacityKgPerTurn, boolean isCompleted,
                                         Double parkingAltitudeKm, String stationBlueprintId) {
        this(projectId, constructionShipId, targetSystemId, targetCelestialId, targetStructureType,
                accumulatedProgressTurns, requiredProgressTurns, ownerEntityId, requiredMaterialsKg,
                consumedMaterialsKg, structureName, ownershipType, targetStationId, plannedModule, totalSlots,
                armorMaterialId, armorThicknessCm, throughputCapacityKgPerTurn, isCompleted,
                parkingAltitudeKm, stationBlueprintId, Map.of());
    }

    public ConstructionDeploymentProject(String projectId, String constructionShipId,
                                         String targetSystemId, String targetCelestialId,
                                         String targetStructureType, double accumulatedProgressTurns,
                                         double requiredProgressTurns, Map<String, Double> consumedMaterialsKg,
                                         boolean isCompleted) {
        this(projectId, constructionShipId, targetSystemId, targetCelestialId,
                targetStructureType, accumulatedProgressTurns, requiredProgressTurns,
                null, Map.of(), consumedMaterialsKg, null, OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                null, null, 20, "steel", 5.0,
                100_000.0, isCompleted, null, null, Map.of());
    }

    private static void validateStock(Map<String, Double> stock) {
        if (stock.entrySet().stream().anyMatch(entry -> entry.getKey() == null || entry.getKey().isBlank()
                || entry.getValue() == null || !Double.isFinite(entry.getValue()) || entry.getValue() < 0))
            throw new IllegalArgumentException("Invalid staged construction material");
    }

    private static Map<String, Double> cleanStock(Map<String, Double> stock) {
        if (stock == null || stock.isEmpty()) return Map.of();
        Map<String, Double> cleaned = new java.util.HashMap<>();
        stock.forEach((material, kg) -> {
            if (material == null || material.isBlank() || kg == null || !Double.isFinite(kg) || kg < 0)
                throw new IllegalArgumentException("Invalid staged construction material");
            double rounded = PhysicalUnitRounding.kilograms(kg);
            if (rounded > 0) cleaned.put(material, rounded);
        });
        return Map.copyOf(cleaned);
    }

    private static void validateRecoveredOre(com.spaceconquest.engine.industry.OreInventory ore,
            Map<String, Double> staged, Map<String, Double> recyclable) {
        Map<String, Double> bulk = new java.util.HashMap<>(staged);
        recyclable.forEach((material, kg) -> bulk.merge(material, kg, Double::sum));
        if (ore.lots().stream().anyMatch(lot -> lot.massKg() > bulk.getOrDefault(lot.materialId(), 0.0) + 1e-6))
            throw new IllegalArgumentException("Recovered ore exceeds staged construction bulk stock");
    }

    public ConstructionDeploymentProject withConstructionProgress(double workHours, Map<String, Double> consumed,
            Map<String, Double> sources, Map<String, Double> staged, Map<String, Double> recyclable,
            com.spaceconquest.engine.industry.OreInventory remainingOre) {
        return new ConstructionDeploymentProject(projectId, constructionShipId, targetSystemId, targetCelestialId,
                targetStructureType, workHours, requiredProgressTurns, ownerEntityId, requiredMaterialsKg,
                consumed, structureName, ownershipType, targetStationId, plannedModule, totalSlots,
                armorMaterialId, armorThicknessCm, throughputCapacityKgPerTurn, false, parkingAltitudeKm,
                stationBlueprintId, sources, structuralMaterialId, constructorDeliveryOrder, staged, recyclable,
                remainingOre, orbitalYardMethod);
    }

    public ConstructionDeploymentProject withDeliveryOrder(ConstructorDeliveryOrder order) {
        return new ConstructionDeploymentProject(projectId, constructionShipId, targetSystemId, targetCelestialId,
                targetStructureType, accumulatedProgressTurns, requiredProgressTurns, ownerEntityId,
                requiredMaterialsKg, consumedMaterialsKg, structureName, ownershipType, targetStationId,
                plannedModule, totalSlots, armorMaterialId, armorThicknessCm, throughputCapacityKgPerTurn,
                isCompleted, parkingAltitudeKm, stationBlueprintId, consumedMaterialSourcesKg,
                structuralMaterialId, order, stagedMaterialsKg, recyclableMaterialsKg, recoveredOreInventory,
                orbitalYardMethod);
    }

    public ConstructionDeploymentProject withDeliveryState(boolean completed, Map<String, Double> staged,
            Map<String, Double> recyclable) {
        return withDeliveryState(completed, staged, recyclable, recoveredOreInventory);
    }

    public ConstructionDeploymentProject withDeliveryState(boolean completed, Map<String, Double> staged,
            Map<String, Double> recyclable, com.spaceconquest.engine.industry.OreInventory ore) {
        return new ConstructionDeploymentProject(projectId, constructionShipId, targetSystemId, targetCelestialId,
                targetStructureType, accumulatedProgressTurns, requiredProgressTurns, ownerEntityId,
                requiredMaterialsKg, consumedMaterialsKg, structureName, ownershipType, targetStationId,
                plannedModule, totalSlots, armorMaterialId, armorThicknessCm, throughputCapacityKgPerTurn,
                completed, parkingAltitudeKm, stationBlueprintId, consumedMaterialSourcesKg,
                structuralMaterialId, constructorDeliveryOrder, staged, recyclable, ore, orbitalYardMethod);
    }

    public ConstructionDeploymentProject withOrbitalYardMethod(OrbitalYardMethod method) {
        return new ConstructionDeploymentProject(projectId, constructionShipId, targetSystemId, targetCelestialId,
                targetStructureType, accumulatedProgressTurns, requiredProgressTurns, ownerEntityId,
                requiredMaterialsKg, consumedMaterialsKg, structureName, ownershipType, targetStationId,
                plannedModule, totalSlots, armorMaterialId, armorThicknessCm, throughputCapacityKgPerTurn,
                isCompleted, parkingAltitudeKm, stationBlueprintId, consumedMaterialSourcesKg,
                structuralMaterialId, constructorDeliveryOrder, stagedMaterialsKg, recyclableMaterialsKg,
                recoveredOreInventory, method);
    }
}
