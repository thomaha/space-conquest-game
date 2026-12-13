package com.spaceconquest.engine.industry;

/** Parallel installed generator units using application ratings and the existing immutable equipment pool. */
public final class GenerationCapacity {
    private GenerationCapacity() {}
    public static int units(IndustrialFacility facility) {
        return facility.productionEquipment() == null ? 1 : (int) Math.ceil(facility.productionEquipment().effectiveLines());
    }
    public static long workers(IndustrialFacility facility, PowerPlantCatalog.Plant plant) {
        return (long) Math.ceil(plant.requiredWorkers() * capacityUnits(facility));
    }
    public static double capacityUnits(IndustrialFacility facility) {
        return DevelopedFactory.installation(facility) == null ? units(facility) : facility.productionEquipment().effectiveLines();
    }
    public static double scale(IndustrialFacility facility, PowerPlantCatalog.Plant plant, int paidWorkers) {
        if (DevelopedFactory.installation(facility) != null) return facility.tier() <= 0 ? 0
                : facility.productionEquipment().effectiveLines() * facility.productionEquipment().staffedFraction(paidWorkers)
                * facility.getEffectiveThroughputMultiplier();
        return facility.tier() * Math.clamp((double) paidWorkers / workers(facility, plant), 0, 1)
                * facility.getEffectiveThroughputMultiplier() / Math.pow(1.5, Math.max(0, facility.tier() - 1)) * units(facility);
    }
    public static IndustrialFacility pool(IndustrialFacility facility, int units) {
        var plant = PowerPlantCatalog.find(facility.applicationId());
        if (plant == null || units < 1) throw new IllegalArgumentException("A generator pool needs an installed application and positive units");
        int lines = Math.min(units, ProductionEquipment.MAX_PRODUCTION_LINES);
        int lineSize = Math.max(1, (int) Math.ceil(units / (double) lines));
        var equipment = new ProductionEquipment(facility.applicationId() + "_units", "GENERATION", plant.kwPerTier() * 24,
                plant.requiredWorkers(), plant.workerProfessionId(), 0, 1, lines, null, lineSize);
        int workers = Math.toIntExact((long) facility.allocatedWorkers() * units);
        return new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(), facility.ownershipType(),
                facility.tier(), workers, facility.workerProfessionId(), facility.isUndergoingExpansion(), facility.expansionProgress(), equipment);
    }
}
