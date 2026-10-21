package com.spaceconquest.frontend;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.util.*;

/** Bounded read-only presentation model built off the FX thread from a supplied snapshot. */
final class LocalSupplyChain {
    record Input(String material, String name, String source, double requiredKg, Double availableKg,
                 Double days, double localDemandKg, Double localOutputKg, String supply, List<String> producers) {
        Input { producers = List.copyOf(producers); }
    }
    record Stage(String facility, String name, String status, String capacity, String report,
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
        var names = new HashMap<String, String>(); DataModelLoader.loadMaterials().forEach(m -> names.put(m.id(), m.name()));
        var local = state.industrialFacilities().stream().filter(f -> f.planetId().equals(body))
                .sorted(Comparator.comparing(IndustrialFacility::applicationId).thenComparing(IndustrialFacility::id)).toList();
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
        state.commercialHubs().stream().filter(h -> h.entityId().equals(body)).forEach(h ->
                h.activeOrders().forEach((id, order) -> stock.merge(id, order.supplyKg(), Double::sum)));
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
                var links = flow.source() == ProcessInput.Source.MARKET ? producers.getOrDefault(flow.material(), List.of()) : List.<String>of();
                Double available = flow.source() == ProcessInput.Source.MARKET ? stock.getOrDefault(flow.material(), 0.0)
                        : flow.source() == ProcessInput.Source.DEPOSIT ? deposits.getOrDefault(flow.material(), 0.0) : null;
                double daily = demand.getOrDefault(key(flow.source(), flow.material()), 0.0);
                Double days = available == null || daily <= 0 ? null : available / daily;
                String supply = available == null ? "Environment; availability is not measured as stock"
                        : flow.source() == ProcessInput.Source.DEPOSIT ? "Discovered deposits on this body"
                        : links.isEmpty() ? "No installed local producer; imports or recovered goods required" : links.size() + " local producer(s)";
                inputs.add(new Input(flow.material(), names.getOrDefault(flow.material(), flow.material().replace('_', ' ')),
                        sourceName(flow.source()), flow.dailyKg(), available, days, daily,
                        flow.source() == ProcessInput.Source.MARKET ? output.getOrDefault(flow.material(), 0.0) : null, supply, links));
                links.stream().filter(next -> !visited.contains(next)).forEach(queue::addLast);
            }
            var summary = FacilityOperatingStatus.summarize(state, facility);
            var limits = state.businessLedger().operatingDecisions().get(facility.id());
            String report = limits == null ? "No operating decision has been reported."
                    : limits.reason() + (limits.constraints().isEmpty() ? "" : "; " + limits.constraints().stream()
                    .filter(c -> c.required() > c.available()).map(c -> c.kind() + ": " + c.resource().replace('_', ' ')).distinct().collect(java.util.stream.Collectors.joining("; ")));
            stages.add(new Stage(id, IndustryRecipeCatalog.applicationName(facility.applicationId()), summary.status(),
                    capacity(facility, names), report, energy(facility), inputs));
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

    private static String capacity(IndustrialFacility facility, Map<String, String> names) {
        var recipe = DevelopedFactory.recipe(facility);
        if (recipe != null) return recipe.outputsKg().entrySet().stream()
                .filter(e -> !recipe.infrastructure().byproductMaterialIds().contains(e.getKey()))
                .sorted(Map.Entry.comparingByKey()).map(e -> names.getOrDefault(e.getKey(), e.getKey()) + " "
                        + number(e.getValue() * batches(facility, recipe)) + " kg/day").collect(java.util.stream.Collectors.joining("; "));
        var plant = PowerPlantCatalog.forFacility(facility);
        return plant == null || facility.productionEquipment() == null ? "No commodity capacity declared"
                : number(facility.tier() <= 0 ? 0 : plant.kwPerTier() * facility.productionEquipment().effectiveLines()) + " kW nameplate generation";
    }

    static String number(double value) { return String.format(Locale.ROOT, "%,.2f", value); }
    private static String key(ProcessInput.Source source, String material) { return source + ":" + material; }
    private static String sourceName(ProcessInput.Source source) {
        return switch (source) {
            case MARKET -> "Local market"; case DEPOSIT -> "Local deposit";
            case SURFACE_LIQUID_WATER -> "Surface water"; case AMBIENT_ATMOSPHERE -> "Atmosphere";
        };
    }
}
