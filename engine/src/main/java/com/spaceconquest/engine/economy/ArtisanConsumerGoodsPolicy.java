package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.TreeMap;

/** Data-defined fallback and improved routes for household-scale consumer-goods making. */
public record ArtisanConsumerGoodsPolicy(String outputMaterialId,
        double fallbackOutputKgPerWorkerDay, double formalInputOutputKgPerWorkerDay,
        Map<String, Double> fallbackInputsKgPerOutputKg, Map<String, Double> formalInputsKgPerOutputKg,
        Map<String, Map<String, Double>> fallbackAlternativeInputsKgPerOutputKg,
        Map<String, CollectionCraftSeason> inputSeasonProfiles,
        double minimumInputReserveDays, double consumerGoodsWorkerShare,
        double helperConsumerGoodsWorkerShare) {

    public record CollectionCraftSeason(int collectionDaysPerYear, int craftingDaysPerYear) {
        public CollectionCraftSeason {
            if (collectionDaysPerYear < 1 || collectionDaysPerYear > 365
                    || craftingDaysPerYear < 1 || craftingDaysPerYear > 365)
                throw new IllegalArgumentException("Invalid artisan collection or crafting season");
        }
        public int uncoveredCraftingDays() {
            return Math.max(0, craftingDaysPerYear - collectionDaysPerYear);
        }
    }

    public record Plan(double outputKg, double formalWorkerDays, double fallbackWorkerDays,
                       Map<String, Double> inputKgByMaterial, double unservedWorkerDays) {
        public Plan { inputKgByMaterial = Map.copyOf(inputKgByMaterial); }
    }

    public ArtisanConsumerGoodsPolicy {
        if (outputMaterialId == null || outputMaterialId.isBlank()
                || !positive(fallbackOutputKgPerWorkerDay)
                || !positive(formalInputOutputKgPerWorkerDay)
                || formalInputOutputKgPerWorkerDay < fallbackOutputKgPerWorkerDay)
            throw new IllegalArgumentException("Invalid artisan consumer-goods policy");
        fallbackInputsKgPerOutputKg = checkedRecipe(fallbackInputsKgPerOutputKg);
        formalInputsKgPerOutputKg = checkedRecipe(formalInputsKgPerOutputKg);
        fallbackAlternativeInputsKgPerOutputKg = checkedRoutes(fallbackAlternativeInputsKgPerOutputKg);
        inputSeasonProfiles = inputSeasonProfiles == null ? Map.of() : Map.copyOf(inputSeasonProfiles);
        var eligibleMaterials = new java.util.HashSet<String>(fallbackInputsKgPerOutputKg.keySet());
        eligibleMaterials.addAll(formalInputsKgPerOutputKg.keySet());
        fallbackAlternativeInputsKgPerOutputKg.values().forEach(route -> eligibleMaterials.addAll(route.keySet()));
        if (inputSeasonProfiles.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getKey().isBlank() || entry.getValue() == null
                || !eligibleMaterials.contains(entry.getKey())))
            throw new IllegalArgumentException("Season profiles must refer to consumer-goods inputs");
        if (!Double.isFinite(minimumInputReserveDays) || minimumInputReserveDays < 0
                || minimumInputReserveDays > 365
                || !Double.isFinite(consumerGoodsWorkerShare) || consumerGoodsWorkerShare < 0
                || consumerGoodsWorkerShare > 1
                || !Double.isFinite(helperConsumerGoodsWorkerShare)
                || helperConsumerGoodsWorkerShare < 0 || helperConsumerGoodsWorkerShare > 1)
            throw new IllegalArgumentException("Invalid household artisan input reserve settings");
    }

    public static ArtisanConsumerGoodsPolicy load() {
        return Loaded.VALUE;
    }

    private static final class Loaded {
        private static final ArtisanConsumerGoodsPolicy VALUE = read();
    }

    private static ArtisanConsumerGoodsPolicy read() {
        try (var input = ArtisanConsumerGoodsPolicy.class.getResourceAsStream(
                "/artisan_consumer_goods_policy.json")) {
            if (input == null) throw new IOException("Missing artisan consumer-goods policy");
            return new ObjectMapper().readValue(input, ArtisanConsumerGoodsPolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** Uses stocked formal inputs first, then spends remaining workdays on the raw-material route. */
    public Plan plan(double availableWorkerDays, Map<String, Double> localStockKg) {
        if (!Double.isFinite(availableWorkerDays) || availableWorkerDays < 0)
            throw new IllegalArgumentException("Invalid artisan worker-days");
        Map<String, Double> remaining = new TreeMap<>();
        if (localStockKg != null) localStockKg.forEach((id, kg) -> {
            if (id != null && kg != null && Double.isFinite(kg) && kg > 0) remaining.put(id, kg);
        });
        var inputs = new TreeMap<String, Double>();
        double formalDays = supportedWorkerDays(availableWorkerDays,
                formalInputOutputKgPerWorkerDay, formalInputsKgPerOutputKg, remaining);
        double formalOutput = formalDays * formalInputOutputKgPerWorkerDay;
        consume(formalDays, formalInputOutputKgPerWorkerDay, formalInputsKgPerOutputKg, remaining, inputs);
        double fallbackDays = 0, fallbackOutput = 0;
        double remainingDays = availableWorkerDays - formalDays;
        var alternatives = new TreeMap<>(fallbackAlternativeInputsKgPerOutputKg);
        while (remainingDays > 1e-9) {
            String route = bestSupportedRoute(remainingDays, alternatives, remaining);
            if (route == null) break;
            var recipe = alternatives.remove(route);
            double days = supportedWorkerDays(remainingDays, fallbackOutputKgPerWorkerDay, recipe, remaining);
            consume(days, fallbackOutputKgPerWorkerDay, recipe, remaining, inputs);
            fallbackDays += days;
            fallbackOutput += days * fallbackOutputKgPerWorkerDay;
            remainingDays -= days;
        }
        double ordinaryFallbackDays = supportedWorkerDays(remainingDays,
                fallbackOutputKgPerWorkerDay, fallbackInputsKgPerOutputKg, remaining);
        consume(ordinaryFallbackDays, fallbackOutputKgPerWorkerDay,
                fallbackInputsKgPerOutputKg, remaining, inputs);
        fallbackDays += ordinaryFallbackDays;
        fallbackOutput += ordinaryFallbackDays * fallbackOutputKgPerWorkerDay;
        return new Plan(formalOutput + fallbackOutput, formalDays, fallbackDays, inputs,
                Math.max(0, availableWorkerDays - formalDays - fallbackDays));
    }

    public java.util.Set<String> potentialInputMaterials() {
        var materials = new java.util.TreeSet<String>();
        materials.addAll(fallbackInputsKgPerOutputKg.keySet());
        materials.addAll(formalInputsKgPerOutputKg.keySet());
        fallbackAlternativeInputsKgPerOutputKg.values().forEach(route -> materials.addAll(route.keySet()));
        return java.util.Set.copyOf(materials);
    }

    public double fallbackInputRatio(String materialId) {
        double ratio = fallbackInputsKgPerOutputKg.getOrDefault(materialId, 0.0);
        for (var route : fallbackAlternativeInputsKgPerOutputKg.values())
            ratio = Math.max(ratio, route.getOrDefault(materialId, 0.0));
        return ratio;
    }

    /** Target stock for a household's future consumer-goods work, separate from edible pantry reserves. */
    public double householdInputReserveKg(String materialId, long artisanWorkers) {
        return Math.max(0, artisanWorkers) * consumerGoodsWorkerShare * householdInputReserveDays(materialId)
                * fallbackOutputKgPerWorkerDay * fallbackInputRatio(materialId);
    }

    public double householdInputReserveDays(String materialId) {
        var season = inputSeasonProfiles.get(materialId);
        if (season == null) season = new CollectionCraftSeason(365, 365);
        return Math.max(minimumInputReserveDays, season.uncoveredCraftingDays());
    }

    /** Reserves a configurable share of unpaid household help for cottage consumer-goods work. */
    public long helperConsumerGoodsWorkerDays(long helperWorkerDays) {
        return Math.round(Math.max(0, helperWorkerDays) * helperConsumerGoodsWorkerShare);
    }

    private String bestSupportedRoute(double requestedDays, Map<String, Map<String, Double>> routes,
                                      Map<String, Double> stock) {
        String selected = null;
        double selectedDays = 0;
        for (var route : routes.entrySet()) {
            double days = supportedWorkerDays(requestedDays, fallbackOutputKgPerWorkerDay,
                    route.getValue(), stock);
            if (days > selectedDays + 1e-9) { selected = route.getKey(); selectedDays = days; }
        }
        return selected;
    }

    private double supportedWorkerDays(double requestedDays, double outputPerDay,
            Map<String, Double> recipe, Map<String, Double> stock) {
        double days = requestedDays;
        for (var input : recipe.entrySet()) {
            double kgPerWorkerDay = input.getValue() * outputPerDay;
            if (kgPerWorkerDay > 0)
                days = Math.min(days, stock.getOrDefault(input.getKey(), 0.0) / kgPerWorkerDay);
        }
        return Math.max(0, days);
    }

    private void consume(double workerDays, double outputPerDay, Map<String, Double> recipe,
                         Map<String, Double> stock, Map<String, Double> consumed) {
        recipe.forEach((material, ratio) -> {
            double kg = workerDays * outputPerDay * ratio;
            if (kg <= 0) return;
            consumed.merge(material, kg, Double::sum);
            stock.computeIfPresent(material, (ignored, available) -> Math.max(0, available - kg));
        });
    }

    private static Map<String, Double> checkedRecipe(Map<String, Double> recipe) {
        if (recipe == null || recipe.isEmpty()) throw new IllegalArgumentException("Artisan recipe is empty");
        var result = new TreeMap<String, Double>();
        recipe.forEach((material, ratio) -> {
            if (material == null || material.isBlank() || ratio == null || !positive(ratio))
                throw new IllegalArgumentException("Invalid artisan recipe input");
            result.put(material, ratio);
        });
        double total = result.values().stream().mapToDouble(Double::doubleValue).sum();
        if (Math.abs(total - 1.0) > 1e-6)
            throw new IllegalArgumentException("Artisan recipe inputs must balance output mass");
        return Map.copyOf(result);
    }

    private static Map<String, Map<String, Double>> checkedRoutes(Map<String, Map<String, Double>> routes) {
        if (routes == null) return Map.of();
        var checked = new TreeMap<String, Map<String, Double>>();
        routes.forEach((id, recipe) -> {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("Invalid artisan route ID");
            checked.put(id, checkedRecipe(recipe));
        });
        return Map.copyOf(checked);
    }

    private static boolean positive(double value) { return Double.isFinite(value) && value > 0; }
}
