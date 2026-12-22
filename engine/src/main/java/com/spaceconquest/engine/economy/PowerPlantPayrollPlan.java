package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.FacilityManufacturingCapacity;
import com.spaceconquest.engine.industry.GenerationCapacity;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.PowerPlantCatalog;
import com.spaceconquest.engine.industry.PowerGenerationProcessor;
import com.spaceconquest.engine.industry.PowerGridState;
import com.spaceconquest.engine.market.FacilitySupplyPricing;
import com.spaceconquest.engine.technology.ApplicationProduction;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Scales generator payroll to the latest local load while preserving dispatch order. */
final class PowerPlantPayrollPlan {
    record PlantCapacity(String facilityId, PowerPlantCatalog.DispatchMode dispatchMode,
                         int workersAtFullCapacity, double capacityKw) {}

    private PowerPlantPayrollPlan() {}

    static Map<String, Integer> requestedWorkers(GameState state, Map<String, Double> forecastDemandKw) {
        var capacities = new ArrayList<PlantCapacity>();
        for (IndustrialFacility facility : state.industrialFacilities()) {
            PowerPlantCatalog.Plant plant = PowerPlantCatalog.forFacility(facility);
            if (plant == null || facility.tier() <= 0 || !FacilityManufacturingCapacity.canOperate(state, facility)
                    || !PowerGenerationProcessor.researchAllows(state, facility, plant)) continue;
            int fullWorkers = fullWorkers(facility, plant);
            if (fullWorkers <= 0) continue;
            if (FacilitySupplyPricing.cash(state, facility) <= 0) continue;
            double environment = PowerGenerationProcessor.environmentFactor(state.solarSystems(), facility, plant);
            if (environment <= 0) continue;
            double condition = state.industryAccounts().stream()
                    .filter(account -> account.facilityId().equals(facility.id()))
                    .mapToDouble(account -> account.assetConditionFraction()).findFirst().orElse(1.0);
            double scale = GenerationCapacity.scale(facility, plant, fullWorkers) * condition;
            double fuelAvailability = PowerGenerationProcessor.availableFuelFraction(state, facility, plant, scale);
            if (fuelAvailability <= 0) continue;
            double capacityKw = PowerPlantCatalog.effectiveKwPerTier(plant, facility) * scale * environment
                    * fuelAvailability * ApplicationProduction.modifiersForFacility(state, facility).effectMultiplier();
            if (Double.isFinite(capacityKw) && capacityKw > 0)
                capacities.add(new PlantCapacity(facility.id(), plant.dispatchMode(), fullWorkers, capacityKw));
        }
        var demandByBody = new HashMap<String, Double>();
        for (PowerGridState grid : state.powerGrids()) demandByBody.putIfAbsent(grid.entityId(), grid.totalDemandKw());
        for (var station : state.orbitalStations()) demandByBody.putIfAbsent(station.id(),
                Math.max(0, station.currentPowerDemandKw()));
        var result = new HashMap<String, Integer>();
        var capacitiesByBody = new HashMap<String, List<PlantCapacity>>();
        var facilitiesById = new HashMap<String, IndustrialFacility>();
        for (IndustrialFacility facility : state.industrialFacilities()) facilitiesById.put(facility.id(), facility);
        for (PlantCapacity capacity : capacities) {
            IndustrialFacility facility = facilitiesById.get(capacity.facilityId());
            capacitiesByBody.computeIfAbsent(facility.planetId(), ignored -> new ArrayList<>()).add(capacity);
        }
        for (var entry : capacitiesByBody.entrySet()) {
            double requiredKw = forecastDemandKw.getOrDefault(entry.getKey(),
                    demandByBody.getOrDefault(entry.getKey(),
                            entry.getValue().stream().mapToDouble(PlantCapacity::capacityKw).sum()));
            double stationGeneration = state.orbitalStations().stream()
                    .filter(station -> station.id().equals(entry.getKey()))
                    .mapToDouble(station -> Math.max(0, station.currentPowerGenerationKw())).sum();
            result.putAll(allocate(entry.getValue(), Math.max(0, requiredKw - stationGeneration)));
        }
        return Map.copyOf(result);
    }

    static Map<String, Integer> allocate(List<PlantCapacity> plants, double requiredKw) {
        var result = new HashMap<String, Integer>();
        double remainingKw = Math.max(0, requiredKw);
        for (PowerPlantCatalog.DispatchMode mode : List.of(PowerPlantCatalog.DispatchMode.PRIORITY,
                PowerPlantCatalog.DispatchMode.FIRM, PowerPlantCatalog.DispatchMode.BALANCING)) {
            List<PlantCapacity> group = plants.stream().filter(plant -> plant.dispatchMode() == mode)
                    .sorted(Comparator.comparing(PlantCapacity::facilityId)).toList();
            double groupCapacity = group.stream().mapToDouble(PlantCapacity::capacityKw).sum();
            if (groupCapacity <= 0 || remainingKw <= 0) {
                group.forEach(plant -> result.put(plant.facilityId(), 0));
                continue;
            }
            double fraction = Math.min(1.0, remainingKw / groupCapacity);
            for (PlantCapacity plant : group) {
                int workers = Math.min(plant.workersAtFullCapacity(),
                        (int) Math.ceil(plant.workersAtFullCapacity() * fraction));
                result.put(plant.facilityId(), workers);
            }
            remainingKw = Math.max(0, remainingKw - groupCapacity * fraction);
        }
        return Map.copyOf(result);
    }

    private static int fullWorkers(IndustrialFacility facility, PowerPlantCatalog.Plant plant) {
        long required = GenerationCapacity.workers(facility, plant);
        int allocated = facility.allocatedWorkers();
        return (int) Math.min(Math.max(0, allocated), Math.min(Integer.MAX_VALUE, required));
    }
}
