package com.spaceconquest.frontend;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.util.*;

/** Bounded read-only presentation model built off the FX thread from a supplied snapshot. */
final class LocalSupplyChain {
    enum Availability { ENVIRONMENT, DEPOSIT, LOCAL_PRODUCERS, IMPORTS_OR_RECOVERY }
    record OutputRate(String materialName, double kgPerDay) {}
    record Capacity(List<OutputRate> outputs, Double generationKw, boolean declared) {
        Capacity { outputs = List.copyOf(outputs); }
    }
    record Shortage(String kind, String resource) {}
    record DecisionReport(String reason, List<Shortage> shortages) {
        DecisionReport { shortages = List.copyOf(shortages); }
    }
    record Input(String material, String name, ProcessInput.Source source, double requiredKg, Double availableKg,
                 Double days, double localDemandKg, Double localOutputKg, Availability availability,
                 int producerCount, List<String> producers) {
        Input { producers = List.copyOf(producers); }
    }
    record Stage(String facility, String name, String status, Capacity capacity, DecisionReport report,
                 double energyKwh, List<Input> inputs) {
        Stage { inputs = List.copyOf(inputs); }
    }
    record Snapshot(String body, long turn, List<Stage> stages, boolean truncated) {
        Snapshot { stages = List.copyOf(stages); }
    }
    private record Flow(String material, ProcessInput.Source source, double dailyKg) {}
    private LocalSupplyChain() {}

    static Snapshot build(GameState state, String body, String selected) throws java.io.IOException {
        if (state == null) return new Snapshot(body, 0, List.of(), false);
        var local = state.industrialFacilities().stream().filter(f -> f.planetId().equals(body))
                .sorted(Comparator.comparing(IndustrialFacility::applicationId).thenComparing(IndustrialFacility::id)).toList();
        var facilityNames = facilityNames(local);
        var byId = new LinkedHashMap<String, IndustrialFacility>(); local.forEach(f -> byId.put(f.id(), f));
        var producers = new HashMap<String, List<String>>();
        var flows = new HashMap<String, List<Flow>>(); var demand = new HashMap<String, Double>();
        var output = new HashMap<String, Double>();
        for (var facility : local) {
            var recipe = DevelopedFactory.recipe(facility);
            if (recipe != null) recipe.outputsKg().forEach((id, kg) -> {
                producers.computeIfAbsent(id, key -> new ArrayList<>()).add(facility.id());
                output.merge(id, kg * batches(facility, recipe), Double::sum);
            });
            var inputs = flows(facility); flows.put(facility.id(), inputs);
            inputs.forEach(input -> demand.merge(key(input.source(), input.material()), input.dailyKg(), Double::sum));
        }
        var stock = new HashMap<String, Double>();
        var marketFacility = byId.getOrDefault(selected, local.isEmpty() ? null : local.getFirst());
        var market = LocalIndustryMarket.forFacility(state, marketFacility);
        if (market != null) market.activeOrders().forEach((id, order) -> stock.put(id, order.supplyKg()));
        var deposits = new HashMap<String, Double>();
        state.geologicalDeposits().stream().filter(d -> d.planetId().equals(body) && d.isDiscovered())
                .forEach(d -> deposits.merge(d.materialId(), Math.max(0, d.remainingVolumeKg()), Double::sum));
        var queue = new ArrayDeque<String>();
        if (byId.containsKey(selected)) queue.add(selected);
        else if (!local.isEmpty()) queue.add(local.getFirst().id());
        var stages = new ArrayList<Stage>(); var visited = new HashSet<String>();
        boolean addedGrid = false;
        while (!queue.isEmpty() && stages.size() < 80) {
            String id = queue.removeFirst(); if (!visited.add(id)) continue;
            var facility = byId.get(id); var inputs = new ArrayList<Input>();
            for (var flow : flows.get(id)) {
                var eligible = flow.source() == ProcessInput.Source.MARKET
                        ? MaterialGradePolicy.qualifyingMaterialIds(flow.material(), MaterialGradePolicy.catalog())
                        : List.of(flow.material());
                var links = eligible.stream().flatMap(material -> producers.getOrDefault(material, List.of()).stream())
                        .distinct().sorted().toList();
                Double available = null;
                if (flow.source() == ProcessInput.Source.MARKET) {
                    available = eligible.stream().mapToDouble(material -> stock.getOrDefault(material, 0.0)).sum();
                } else if (flow.source() == ProcessInput.Source.DEPOSIT) {
                    available = deposits.getOrDefault(flow.material(), 0.0);
                }
                double daily = demand.getOrDefault(key(flow.source(), flow.material()), 0.0);
                Double days = available == null || daily <= 0 ? null : available / daily;
                Availability availability = available == null ? Availability.ENVIRONMENT
                        : flow.source() == ProcessInput.Source.DEPOSIT ? Availability.DEPOSIT
                        : links.isEmpty() ? Availability.IMPORTS_OR_RECOVERY : Availability.LOCAL_PRODUCERS;
                Double localOutput = null;
                if (flow.source() == ProcessInput.Source.MARKET) {
                    localOutput = eligible.stream().mapToDouble(material -> output.getOrDefault(material, 0.0)).sum();
                }
                inputs.add(new Input(flow.material(), MaterialDisplayNames.name(flow.material()),
                        flow.source(), flow.dailyKg(), available, days, daily,
                        localOutput,
                        availability, links.size(), links));
                links.stream().filter(next -> !visited.contains(next)).forEach(queue::addLast);
            }
            var summary = FacilityOperatingStatus.summarize(state, facility);
            var limits = state.businessLedger().operatingDecisions().get(facility.id());
            var shortages = limits == null ? List.<Shortage>of() : limits.constraints().stream()
                    .filter(c -> c.required() > c.available()).map(c -> new Shortage(c.kind(), c.resource())).distinct().toList();
            var report = new DecisionReport(limits == null ? "" : OperatingDecisionText.reason(limits.reason()), shortages);
            stages.add(new Stage(id, facilityNames.get(id), summary.status(),
                    capacity(facility), report, energy(facility), inputs));
            if (!addedGrid && energy(facility) > 0) {
                local.stream().filter(f -> PowerPlantCatalog.forFacility(f) != null).forEach(f -> queue.addLast(f.id())); addedGrid = true;
            }
        }
        return new Snapshot(body, state.turn(), stages, queue.stream().anyMatch(id -> !visited.contains(id)));
    }

    private static List<Flow> flows(IndustrialFacility facility) {
        var recipe = DevelopedFactory.recipe(facility); var result = new ArrayList<Flow>();
        if (recipe != null) {
            double batches = batches(facility, recipe);
            recipe.inputSources().forEach(input -> result.add(new Flow(input.materialId(), input.source(), input.kgPerBatch() * batches)));
        }
        var plant = PowerPlantCatalog.forFacility(facility);
        if (plant != null && plant.fuelMaterialId() != null) result.add(new Flow(plant.fuelMaterialId(), ProcessInput.Source.MARKET,
                facility.tier() <= 0 || facility.productionEquipment() == null ? 0 : plant.fuelKgPerTierDay() * facility.productionEquipment().effectiveLines()));
        result.sort(Comparator.comparing(Flow::material)); return List.copyOf(result);
    }

    private static double batches(IndustrialFacility facility, IndustryRecipeCatalog.Recipe recipe) {
        if (facility.tier() <= 0 || facility.productionEquipment() == null || recipe.work() == null) return 0;
        double batches = facility.productionEquipment().ratedWorkPerDay() / recipe.work().workPerBatch();
        double days = recipe.farming() == null ? recipe.work().minimumProcessingDays() : recipe.farming().growingDays();
        return days > 0 ? Math.min(batches, facility.productionEquipment().effectiveLines() / days) : batches;
    }

    private static double energy(IndustrialFacility facility) {
        var recipe = DevelopedFactory.recipe(facility);
        return recipe == null || recipe.work() == null ? 0 : batches(facility, recipe) * recipe.work().energyKwhPerBatch();
    }

    private static Capacity capacity(IndustrialFacility facility) {
        var recipe = DevelopedFactory.recipe(facility);
        if (recipe != null) return new Capacity(recipe.outputsKg().entrySet().stream()
                .filter(e -> !recipe.infrastructure().byproductMaterialIds().contains(e.getKey()))
                .sorted(Map.Entry.comparingByKey()).map(e -> new OutputRate(MaterialDisplayNames.name(e.getKey()),
                        e.getValue() * batches(facility, recipe))).toList(), null, true);
        var plant = PowerPlantCatalog.forFacility(facility);
        return plant == null || facility.productionEquipment() == null ? new Capacity(List.of(), null, false)
                : new Capacity(List.of(), facility.tier() <= 0 ? 0 : plant.kwPerTier() * facility.productionEquipment().effectiveLines(), true);
    }

    static String number(double value) { return String.format(Locale.getDefault(), "%,.2f", value); }

    static Map<String, String> facilityNames(List<IndustrialFacility> facilities) {
        var counts = new HashMap<String, Long>();
        facilities.forEach(f -> counts.merge(f.applicationId(), 1L, Long::sum));
        var instances = new HashMap<String, Integer>();
        var names = new LinkedHashMap<String, String>();
        for (var facility : facilities) {
            String application = TechnologyDisplayNames.application(facility.applicationId());
            int instance = instances.merge(facility.applicationId(), 1, Integer::sum);
            names.put(facility.id(), counts.get(facility.applicationId()) == 1 ? application
                    : LocalizationCatalog.format("ui.planet.supply_chain.facility_instance", application, instance));
        }
        return Map.copyOf(names);
    }

    private static String key(ProcessInput.Source source, String material) { return source + ":" + material; }
}
