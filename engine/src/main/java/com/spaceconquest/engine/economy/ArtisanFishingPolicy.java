package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.ecology.WildResourceStock;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.ProcessInput;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Household fishing reuses the artisanal capture application and each body's renewable stock. */
public record ArtisanFishingPolicy(String applicationId, double workerShare) {
    public ArtisanFishingPolicy(String applicationId) { this(applicationId, 0.15); }
    public record CatchResult(Map<String, WildResourceStock> stocks,
                              Map<String, Double> outputsKg, long workers, double catchKg) {
        public CatchResult {
            stocks = Map.copyOf(stocks);
            outputsKg = Map.copyOf(outputsKg);
        }
    }

    public ArtisanFishingPolicy {
        if (applicationId == null || applicationId.isBlank() || !fraction(workerShare) || workerShare <= 0)
            throw new IllegalArgumentException("Artisanal fisheries application is required");
    }

    public static ArtisanFishingPolicy load() {
        try (var input = ArtisanFishingPolicy.class.getResourceAsStream("/artisan_fishing_policy.json")) {
            if (input == null) throw new IOException("Missing artisan fishing policy");
            return new ObjectMapper().readValue(input, ArtisanFishingPolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public java.util.Set<String> outputMaterialIds() {
        return recipe().outputsKg().keySet();
    }

    public java.util.Set<String> harvestResourceIds() {
        return wildFishInputs(recipe()).stream().map(ProcessInput::materialId)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    public boolean hasHarvestableStock(String bodyId, List<WildResourceStock> stocks, long turn) {
        return seasonOpen(bodyId, stocks, turn) && stocks.stream().anyMatch(stock ->
                stock.bodyId().equals(bodyId) && stock.biomassKg() > 0
                        && wildFishInputs(recipe()).stream().anyMatch(input -> input.materialId().equals(stock.resourceId())));
    }

    public double maximumCatchKgPerWorkerDay() {
        var recipe = recipe();
        double batchesPerWorkerDay = recipe.work().equipment().workUnitsPerDay()
                * recipe.work().equipment().operatorSkill() / recipe.work().workPerBatch();
        return wildFishInputs(recipe).stream().mapToDouble(input -> input.kgPerBatch() * batchesPerWorkerDay).sum();
    }

    public long viableArtisanCapacity(String bodyId, long availableWorkers,
                                      List<WildResourceStock> stocks, long turn) {
        if (availableWorkers <= 0 || !seasonOpen(bodyId, stocks, turn)) return 0;
        double dailyAllowance = stocks.stream().filter(stock -> stock.bodyId().equals(bodyId)
                && stock.artisanFishingOpen(turn)
                && wildFishInputs(recipe()).stream().anyMatch(input -> input.materialId().equals(stock.resourceId())))
                .mapToDouble(WildResourceStock::dailyHarvestRemainingKg).sum();
        double catchPerArtisan = maximumCatchKgPerWorkerDay();
        // A partial quota that cannot support a full workday is not a viable fisher assignment.
        // The remaining artisan workers can then take another eligible activity.
        long supportedWorkers = catchPerArtisan <= 0 ? 0
                : (long) Math.floor((dailyAllowance + 1e-9) / catchPerArtisan);
        return Math.min(availableWorkers, supportedWorkers);
    }

    public CatchResult catchForHousehold(String bodyId, long turn, long workers,
            Map<String, WildResourceStock> availableStocks) {
        if (bodyId == null || bodyId.isBlank() || turn < 0 || workers < 0
                || availableStocks == null)
            throw new IllegalArgumentException("Invalid household fishing request");
        if (workers <= 0 || !seasonOpen(bodyId, availableStocks.values().stream().toList(), turn))
            return new CatchResult(Map.of(), Map.of(), 0, 0);
        long fishingWorkers = viableArtisanCapacity(bodyId, workers,
                availableStocks.values().stream().toList(), turn);
        if (fishingWorkers <= 0) return new CatchResult(Map.of(), Map.of(), 0, 0);
        var stocks = new HashMap<String, WildResourceStock>();
        availableStocks.values().stream().filter(stock -> stock.bodyId().equals(bodyId))
                .forEach(stock -> stocks.put(stock.id(), stock));
        var recipe = recipe();
        double requestedCatch = maximumCatchKgPerWorkerDay() * fishingWorkers;
        double harvested = harvest(bodyId, turn, requestedCatch, recipe, stocks);
        if (harvested <= 0) return new CatchResult(Map.of(), Map.of(), 0, 0);
        double batches = harvested / totalWildFishInputKg(recipe);
        var outputs = new HashMap<String, Double>();
        recipe.outputsKg().forEach((material, kg) -> outputs.put(material, kg * batches));
        return new CatchResult(stocks, outputs, fishingWorkers, harvested);
    }

    private boolean seasonOpen(String bodyId, List<WildResourceStock> stocks, long turn) {
        return stocks.stream().anyMatch(stock -> stock.bodyId().equals(bodyId)
                && wildFishInputs(recipe()).stream().anyMatch(input -> input.materialId().equals(stock.resourceId()))
                && stock.artisanFishingOpen(turn));
    }

    private double harvest(String bodyId, long turn, double requestedKg, IndustryRecipeCatalog.Recipe recipe,
                           Map<String, WildResourceStock> stocks) {
        double remaining = requestedKg;
        double harvested = 0;
        var fishIds = wildFishInputs(recipe).stream().map(ProcessInput::materialId).collect(java.util.stream.Collectors.toSet());
        for (var stock : stocks.values().stream().filter(item -> item.bodyId().equals(bodyId)
                        && fishIds.contains(item.resourceId()) && item.artisanFishingOpen(turn))
                .sorted(Comparator.comparing(WildResourceStock::id)).toList()) {
            var result = stock.harvest(remaining);
            stocks.put(stock.id(), result.remainingStock());
            harvested += result.harvestedKg();
            remaining -= result.harvestedKg();
            if (remaining <= 1e-9) break;
        }
        return harvested;
    }

    private IndustryRecipeCatalog.Recipe recipe() {
        var recipe = IndustryRecipeCatalog.find(applicationId);
        if (recipe == null || recipe.work() == null || recipe.inputSources().stream()
                .noneMatch(input -> input.source() == ProcessInput.Source.WILD_RESOURCE_STOCK))
            throw new IllegalStateException("Artisanal fisheries application must define wild-stock inputs and work");
        return recipe;
    }

    private List<ProcessInput> wildFishInputs(IndustryRecipeCatalog.Recipe recipe) {
        return recipe.inputSources().stream()
                .filter(input -> input.source() == ProcessInput.Source.WILD_RESOURCE_STOCK).toList();
    }

    private double totalWildFishInputKg(IndustryRecipeCatalog.Recipe recipe) {
        return wildFishInputs(recipe).stream().mapToDouble(ProcessInput::kgPerBatch).sum();
    }

    private static boolean fraction(double value) { return Double.isFinite(value) && value >= 0 && value <= 1; }
}
