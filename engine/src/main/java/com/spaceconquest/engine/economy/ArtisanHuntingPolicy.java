package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.ecology.WildResourceStock;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Data-defined household hunting against a terrestrial habitat's shared wildlife stock. */
public record ArtisanHuntingPolicy(String biomassResourceId, String foodMaterialId,
        String hideMaterialId, String residueMaterialId, double biomassKgPerWorkerDay,
        double foodShare, double hideShare, double workerShare,
        int harvestSeasonStartDay, int harvestSeasonDays) {
    public record HarvestResult(Map<String, WildResourceStock> stocks, Map<String, Double> outputsKg,
                                long workers, double biomassKg) {
        public HarvestResult { stocks = Map.copyOf(stocks); outputsKg = Map.copyOf(outputsKg); }
    }

    public ArtisanHuntingPolicy {
        if (blank(biomassResourceId) || blank(foodMaterialId) || blank(hideMaterialId)
                || blank(residueMaterialId) || foodMaterialId.equals(hideMaterialId)
                || foodMaterialId.equals(residueMaterialId) || hideMaterialId.equals(residueMaterialId)
                || !positive(biomassKgPerWorkerDay) || !fraction(foodShare) || foodShare <= 0
                || !fraction(hideShare) || hideShare <= 0 || foodShare + hideShare >= 1
                || !fraction(workerShare) || workerShare <= 0
                || harvestSeasonStartDay < 0 || harvestSeasonStartDay >= 365
                || harvestSeasonDays < 1 || harvestSeasonDays > 365)
            throw new IllegalArgumentException("Invalid artisanal hunting policy");
    }

    public static ArtisanHuntingPolicy load() {
        try (var input = ArtisanHuntingPolicy.class.getResourceAsStream("/artisan_hunting_policy.json")) {
            if (input == null) throw new IOException("Missing artisanal hunting policy");
            return new ObjectMapper().readValue(input, ArtisanHuntingPolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public boolean hasHarvestableStock(String bodyId, List<WildResourceStock> stocks, long turn) {
        return seasonOpen(turn) && stocks.stream().anyMatch(stock -> bodyId.equals(stock.bodyId())
                && biomassResourceId.equals(stock.resourceId()) && stock.biomassKg() > 0);
    }

    public long viableWorkers(String bodyId, long availableWorkers, List<WildResourceStock> stocks, long turn) {
        if (availableWorkers <= 0 || !seasonOpen(turn)) return 0;
        double available = stocks.stream().filter(stock -> bodyId.equals(stock.bodyId())
                        && biomassResourceId.equals(stock.resourceId()))
                .mapToDouble(WildResourceStock::dailyHarvestRemainingKg).sum();
        double perWorker = biomassKgPerWorkerDay;
        return Math.min(availableWorkers, perWorker <= 0 ? 0
                : (long) Math.floor((available + 1e-9) / perWorker));
    }

    public HarvestResult harvest(String bodyId, long turn, long workers,
                                 Map<String, WildResourceStock> availableStocks) {
        if (bodyId == null || bodyId.isBlank() || turn < 0 || workers < 0
                || availableStocks == null) throw new IllegalArgumentException("Invalid artisan hunting request");
        if (workers <= 0 || !seasonOpen(turn)) return new HarvestResult(Map.of(), Map.of(), 0, 0);
        long huntingWorkers = viableWorkers(bodyId, workers,
                availableStocks.values().stream().toList(), turn);
        if (huntingWorkers <= 0) return new HarvestResult(Map.of(), Map.of(), 0, 0);
        var stocks = new HashMap<String, WildResourceStock>();
        availableStocks.values().stream().filter(stock -> bodyId.equals(stock.bodyId()))
                .forEach(stock -> stocks.put(stock.id(), stock));
        double remaining = biomassKgPerWorkerDay * huntingWorkers;
        double harvested = 0;
        for (var stock : stocks.values().stream().filter(item -> biomassResourceId.equals(item.resourceId()))
                .sorted(java.util.Comparator.comparing(WildResourceStock::id)).toList()) {
            var result = stock.harvest(remaining);
            stocks.put(stock.id(), result.remainingStock());
            harvested += result.harvestedKg();
            remaining -= result.harvestedKg();
            if (remaining <= 1e-9) break;
        }
        if (harvested <= 0) return new HarvestResult(Map.of(), Map.of(), 0, 0);
        double food = harvested * foodShare;
        double hide = harvested * hideShare;
        return new HarvestResult(stocks, Map.of(foodMaterialId, food, hideMaterialId, hide,
                residueMaterialId, harvested - food - hide), huntingWorkers, harvested);
    }

    private boolean seasonOpen(long turn) {
        int day = Math.floorMod(Math.floorMod(turn, 365) - harvestSeasonStartDay, 365);
        return day < harvestSeasonDays;
    }
    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static boolean positive(double value) { return Double.isFinite(value) && value > 0; }
    private static boolean fraction(double value) { return Double.isFinite(value) && value >= 0 && value <= 1; }
}
