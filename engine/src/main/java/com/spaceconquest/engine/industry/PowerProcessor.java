package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.logistics.LaunchServiceActivity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

/**
 * Resolves turn-based planetary electrical grid balance sheets, battery buffering and brownout load shedding.
 */
public class PowerProcessor {
    public static final double HOURS_PER_DAY = 24.0;

    public record DayResult(List<PowerGridState> grids, Map<String, Integer> poweredWorkers,
                            Map<String, Double> productionEnergyKwh) {
        public DayResult { grids = List.copyOf(grids); poweredWorkers = Map.copyOf(poweredWorkers); productionEnergyKwh = Map.copyOf(productionEnergyKwh); }
        public DayResult(List<PowerGridState> grids, Map<String, Integer> poweredWorkers) {
            this(grids, poweredWorkers, Map.of());
        }
    }

    /**
     * Balances the planetary power grid for one turn cycle.
     */
    public PowerGridState balanceGrid(
            String entityId,
            double totalGenerationKw,
            double totalDemandKw,
            double currentBatteryKwh,
            double maxBatteryCapacityKwh
    ) {
        double gen = Math.max(0.0, totalGenerationKw);
        double dem = Math.max(0.0, totalDemandKw);
        double netBalance = gen - dem;
        double maxCap = Math.max(0.0, maxBatteryCapacityKwh);
        double stored = Math.max(0.0, currentBatteryKwh);
        boolean brownout = false;

        if (netBalance >= 0.0) {
            stored = Math.min(maxCap, stored + netBalance * HOURS_PER_DAY);
            brownout = false;
        } else {
            double deficit = -netBalance * HOURS_PER_DAY;
            if (stored >= deficit) {
                stored -= deficit;
                brownout = false;
            } else {
                stored = 0.0;
                brownout = true;
            }
        }

        return new PowerGridState(
                entityId,
                gen,
                dem,
                netBalance,
                maxCap,
                stored,
                brownout
        );
    }

    /** Balances generated plant output against local demand and caps industrial shifts during shortages. */
    public DayResult balanceDay(GameState state, Map<String, Double> generationKw,
                                Map<String, Integer> paidWorkers) {
        Map<String, Integer> powered = new HashMap<>(paidWorkers);
        Map<String, Double> workEnergy = new HashMap<>();
        List<PowerGridState> grids = new ArrayList<>();
        Map<String, PowerGridState> priorByBody = new HashMap<>();
        state.powerGrids().forEach(grid -> priorByBody.putIfAbsent(grid.entityId(), grid));
        Map<String, List<LaunchServiceActivity>> launchesByBody = new HashMap<>();
        state.launchActivities().forEach(activity -> launchesByBody
                .computeIfAbsent(activity.bodyId(), ignored -> new ArrayList<>()).add(activity));
        Map<String, List<IndustrialFacility>> consumersByBody = consumersByBody(state);
        Map<String, Double> baselineDemandByBody = baselineDemandByBody(state);
        Map<String, Double> stationStorageByBody = stationStorageByBody(state);
        Set<String> bodies = new HashSet<>(generationKw.keySet());
        bodies.addAll(priorByBody.keySet());
        bodies.addAll(launchesByBody.keySet());
        bodies.addAll(consumersByBody.keySet());
        for (String bodyId : bodies) {
            PowerGridState prior = priorByBody.get(bodyId);
            double launchInstantKw = launchesByBody.getOrDefault(bodyId, List.of()).stream()
                    .mapToDouble(LaunchServiceActivity::powerKwh).sum();
            double baseKw = baselineDemandByBody.getOrDefault(bodyId, prior == null ? 0.0
                    : Math.max(0.0, prior.totalDemandKw() - launchInstantKw))
                    + launchInstantKw / HOURS_PER_DAY;
            double generated = generationKw.getOrDefault(bodyId, 0.0);
            double battery = prior == null ? 0.0 : prior.currentStoredKwh();
            double capacity = Math.max(prior == null ? 0.0 : prior.batteryCapacityKwh(),
                    stationStorageByBody.getOrDefault(bodyId, 0.0));
            double availableKw = Math.max(0.0, generated + battery / HOURS_PER_DAY - baseKw);
            double demandKw = baseKw;
            List<IndustrialFacility> consumers = consumersByBody.getOrDefault(bodyId, List.of());
            int first = 0;
            while (first < consumers.size()) {
                int end = priorityGroupEnd(consumers, first);
                var allocation = allocatePowerPriorityGroup(state, consumers, first, end, paidWorkers,
                        powered, workEnergy, availableKw);
                availableKw = allocation.remainingKw();
                demandKw += allocation.requestedKw();
                first = end;
            }
            PowerGridState grid = balanceGrid(bodyId, generated, demandKw, battery, capacity);
            grids.add(prior == null ? grid : grid.withLastCombatBatteryDrawKwh(prior.lastCombatBatteryDrawKwh()));
        }
        return new DayResult(grids, powered, workEnergy);
    }

    private Map<String, List<IndustrialFacility>> consumersByBody(GameState state) {
        Map<String, List<IndustrialFacility>> indexed = new HashMap<>();
        for (IndustrialFacility facility : state.industrialFacilities()) {
            if (IndustryRecipeCatalog.find(facility.applicationId()) == null
                    && !workBasedDemand(state, facility)) continue;
            indexed.computeIfAbsent(facility.planetId(), ignored -> new ArrayList<>()).add(facility);
        }
        indexed.replaceAll((body, consumers) -> consumers.stream()
                .sorted(Comparator.comparingInt(this::powerPriority)).toList());
        return indexed;
    }

    private boolean workBasedDemand(GameState state, IndustrialFacility facility) {
        return IndustryRecipeCatalog.find(facility.applicationId()) == null
                ? ProductionWork.definition(state, facility) != null
                : ProductionWork.definition(facility.applicationId()) != null;
    }

    private int priorityGroupEnd(List<IndustrialFacility> consumers, int first) {
        int priority = powerPriority(consumers.get(first));
        int end = first + 1;
        while (end < consumers.size() && powerPriority(consumers.get(end)) == priority) end++;
        return end;
    }

    private GroupPowerAllocation allocatePowerPriorityGroup(GameState state, List<IndustrialFacility> consumers,
            int first, int end, Map<String, Integer> paidWorkers, Map<String, Integer> powered,
            Map<String, Double> workEnergy, double availableKw) {
        var requests = new ArrayList<FacilityPowerRequest>();
        double totalRequestedKw = 0;
        for (int index = first; index < end; index++) {
            var facility = consumers.get(index);
            int workers = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                    ? Math.max(0, facility.allocatedWorkers()) : paidWorkers.getOrDefault(facility.id(), 0);
            boolean workBased = workBasedDemand(state, facility);
            var plan = workBased ? IndustryRecipeCatalog.planForFacility(state, facility) : null;
            IndustryRecipeCatalog.Recipe recipe = plan == null
                    ? IndustryRecipeCatalog.find(facility.applicationId()) : plan.recipe();
            if (recipe == null || workers <= 0 && (!workBased || facility.productionEquipment() == null
                    || facility.productionEquipment().autonomousFraction() <= 0)) continue;
            double requested = workBased ? ProductionWork.requestedKw(state, facility, workers, plan)
                    : requestedIndustryKw(facility, workers);
            requests.add(new FacilityPowerRequest(facility, workers, workBased, requested));
            totalRequestedKw += requested;
        }
        double fraction = totalRequestedKw <= availableKw || totalRequestedKw <= 0
                ? 1.0 : Math.clamp(availableKw / totalRequestedKw, 0.0, 1.0);
        for (var request : requests) {
            if (request.workBased()) workEnergy.put(request.facility().id(), request.requestedKw() * fraction * HOURS_PER_DAY);
            powered.put(request.facility().id(), request.workBased() && request.requestedKw() <= 0
                    ? 0 : (int) Math.floor(request.workers() * fraction));
        }
        return new GroupPowerAllocation(Math.max(0, availableKw - totalRequestedKw * fraction), totalRequestedKw);
    }

    private record GroupPowerAllocation(double remainingKw, double requestedKw) {}
    private record FacilityPowerRequest(IndustrialFacility facility, int workers, boolean workBased,
                                        double requestedKw) {}

    private Map<String, Double> baselineDemandByBody(GameState state) {
        Map<String, Empire> owners = new HashMap<>();
        for (Empire empire : state.empires())
            empire.controlledSystemIds().forEach(system -> owners.putIfAbsent(system, empire));
        Map<String, Double> demand = new HashMap<>();
        for (SolarSystem system : state.solarSystems()) {
            Empire owner = owners.get(system.id());
            for (Planet planet : system.planets()) {
                demand.putIfAbsent(planet.id(), PowerBillingProcessor.householdDemandKwh(
                        owner, people(planet.populations())) / HOURS_PER_DAY);
                for (Moon moon : planet.moons()) demand.putIfAbsent(moon.id(),
                        PowerBillingProcessor.householdDemandKwh(owner, people(moon.populations())) / HOURS_PER_DAY);
            }
        }
        for (var station : state.orbitalStations()) demand.putIfAbsent(station.id(),
                Math.max(0, station.currentPowerDemandKw()));
        return demand;
    }

    private Map<String, Double> stationStorageByBody(GameState state) {
        Map<String, Double> storage = new HashMap<>();
        for (var station : state.orbitalStations()) {
            double capacity = station.modules().stream()
                    .filter(com.spaceconquest.engine.macrostructure.StationModule::isOnline)
                    .mapToDouble(com.spaceconquest.engine.macrostructure.StationModule::powerStorageCapacityKwh)
                    .sum();
            storage.put(station.id(), capacity);
        }
        return storage;
    }

    private int powerPriority(IndustrialFacility facility) {
        var infrastructure = factoryDefinition(facility);
        return infrastructure != null && !infrastructure.shedDuringBrownout() ? 0 : 1;
    }

    static FactoryDefinition factoryDefinition(IndustrialFacility facility) {
        FactoryDefinition catalogDefinition = FactoryDefinition.find(facility.applicationId());
        if (catalogDefinition != null) return catalogDefinition;
        IndustryRecipeCatalog.Recipe recipe = DevelopedFactory.recipe(facility);
        if (recipe != null && recipe.infrastructure() != null) return recipe.infrastructure();
        var development = com.spaceconquest.engine.technology.DevelopmentKnowledge
                .definition(facility.applicationId());
        var generation = development == null ? null : development.generation(1);
        return generation == null || generation.recipe() == null
                ? FactoryDefinition.find(facility.applicationId()) : generation.recipe().infrastructure();
    }

    public static double requestedIndustryKw(IndustrialFacility facility, int workers) {
        if (ProductionWork.definition(facility.applicationId()) != null) return ProductionWork.nominalKw(facility, workers);
        IndustryRecipeCatalog.Recipe recipe = IndustryRecipeCatalog.find(facility.applicationId());
        return recipe == null || workers <= 0 ? 0.0 : recipe.powerDrawKw()
                * Math.max(1, facility.tier())
                * Math.clamp((double) workers / recipe.workersPerBatch(), 0.0, 1.0);
    }

    public static double stationStorageCapacityKwh(GameState state, String stationId) {
        return state.orbitalStations().stream().filter(station -> station.id().equals(stationId))
                .flatMap(station -> station.modules().stream())
                .filter(com.spaceconquest.engine.macrostructure.StationModule::isOnline)
                .mapToDouble(com.spaceconquest.engine.macrostructure.StationModule::powerStorageCapacityKwh)
                .sum();
    }

    private long people(List<Population> populations) {
        return populations.stream().mapToLong(Population::totalCount).sum();
    }

    /**
     * Executes emergency load-shedding during power deficit brownouts.
     * Heavy metallurgy and manufacturing facilities are throttled to 0 output while protecting life support and farming.
     */
    public List<IndustrialFacility> applyEmergencyLoadShedding(
            List<IndustrialFacility> facilities,
            boolean isBrownoutActive
    ) {
        if (facilities == null || !isBrownoutActive) {
            return facilities != null ? facilities : List.of();
        }

        List<IndustrialFacility> processed = new ArrayList<>();
        for (IndustrialFacility facility : facilities) {
            String appId = facility.applicationId().toLowerCase();
            var definition = FactoryDefinition.find(facility.applicationId());
            boolean isHeavyIndustry = definition != null ? definition.shedDuringBrownout() : appId.contains("refin") || appId.contains("foundry")
                    || appId.contains("metallurgy") || appId.contains("nanotube") || appId.contains("heavy");

            if (isHeavyIndustry) {
                // Shed load by idling workers / pausing throughput
                processed.add(new IndustrialFacility(
                        facility.id(),
                        facility.planetId(),
                        facility.applicationId(),
                        facility.ownerEntityId(),
                        facility.ownershipType(),
                        facility.tier(),
                        0, // Idled during brownout
                        facility.workerProfessionId(),
                        facility.isUndergoingExpansion(),
                        facility.expansionProgress(), facility.productionEquipment()
                ));
            } else {
                processed.add(facility);
            }
        }
        return processed;
    }
}
