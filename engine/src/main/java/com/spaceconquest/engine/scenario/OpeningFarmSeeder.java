package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.industry.FarmingState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustryRecipeCatalog;
import com.spaceconquest.engine.industry.ProductionWork;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Seeds standing field crops and perennial yields that exist at campaign start. */
public final class OpeningFarmSeeder {
    public GameState seed(GameState state) {
        var accounts = new LinkedHashMap<String, IndustryAccount>();
        var renewableQuota = renewableQuota(state);
        state.industryAccounts().forEach(account -> accounts.put(account.facilityId(), account));
        var farms = state.industrialFacilities().stream().filter(facility -> {
            var recipe = IndustryRecipeCatalog.find(facility.applicationId());
            return recipe != null && recipe.farming() != null && supportsStandingHarvest(recipe);
        }).toList();
        for (var hub : state.commercialHubs()) {
            var localFarms = farms.stream().filter(farm -> farm.planetId().equals(hub.entityId()))
                    .sorted(Comparator.comparing(farm -> farm.id())).toList();
            if (localFarms.isEmpty()) continue;
            var producersByOutput = producersByOutput(localFarms);
            for (var farm : localFarms) {
                var previous = accounts.getOrDefault(farm.id(), IndustryAccount.empty(farm.id()));
                if (previous.farmingState().cultivatedBatches() > 0) continue;
                var recipe = IndustryRecipeCatalog.find(farm.applicationId());
                double requestedBatchesPerDay = requestedBatchesPerDay(farm, recipe, hub.activeOrders(), producersByOutput);
                double installedCapacityBatchesPerDay = ProductionWork.nominalBatches(state, farm, recipe);
                double batchesPerDay = reserveRenewableInputs(farm, recipe,
                        Math.min(requestedBatchesPerDay, installedCapacityBatchesPerDay), renewableQuota);
                if (batchesPerDay <= 0) continue;
                var standingCrop = FarmingState.openingStandingCrop(farm.applicationId(),
                        recipe.farming().growingDays(), batchesPerDay);
                accounts.put(farm.id(), previous.withFarmingState(standingCrop));
            }
        }
        return state.toBuilder().industryAccounts(accounts.values().stream().toList()).build();
    }

    private Map<String, Double> renewableQuota(GameState state) {
        var quota = new HashMap<String, Double>();
        for (var stock : state.wildResourceStocks())
            quota.merge(quotaKey(stock.bodyId(), stock.resourceId()), stock.dailyHarvestRemainingKg(), Double::sum);
        return quota;
    }

    private double reserveRenewableInputs(IndustrialFacility farm, IndustryRecipeCatalog.Recipe recipe,
            double requestedBatches, Map<String, Double> quota) {
        var needs = new HashMap<String, Double>();
        recipe.inputSources().stream()
                .filter(input -> input.source() == com.spaceconquest.engine.industry.ProcessInput.Source.WILD_RESOURCE_STOCK)
                .forEach(input -> needs.merge(quotaKey(farm.planetId(), input.materialId()), input.kgPerBatch(), Double::sum));
        double batches = requestedBatches;
        for (var need : needs.entrySet())
            batches = Math.min(batches, quota.getOrDefault(need.getKey(), 0.0) / need.getValue());
        double reservedBatches = batches;
        for (var need : needs.entrySet())
            quota.computeIfPresent(need.getKey(), (key, available) -> Math.max(0.0,
                    available - need.getValue() * reservedBatches));
        return batches;
    }

    private String quotaKey(String bodyId, String resourceId) {
        return bodyId + "\u0000" + resourceId;
    }

    private boolean supportsStandingHarvest(IndustryRecipeCatalog.Recipe recipe) {
        return recipe.work() != null && Set.of("SOIL_CULTIVATION", "FIBER_CULTIVATION", "FORESTRY")
                .contains(recipe.work().processType());
    }

    private Map<String, List<IndustrialFacility>> producersByOutput(List<IndustrialFacility> farms) {
        var result = new HashMap<String, List<IndustrialFacility>>();
        for (var farm : farms) {
            var recipe = IndustryRecipeCatalog.find(farm.applicationId());
            recipe.primaryOutputMaterials().forEach(material -> result.computeIfAbsent(material, ignored -> new java.util.ArrayList<>())
                    .add(farm));
        }
        return result;
    }

    private double requestedBatchesPerDay(IndustrialFacility farm, IndustryRecipeCatalog.Recipe recipe,
                                          Map<String, MarketOrder> orders,
                                          Map<String, List<IndustrialFacility>> producersByOutput) {
        double requested = 0;
        for (var output : recipe.outputsKg().entrySet()) {
            if (!recipe.primaryOutputMaterials().contains(output.getKey())) continue;
            var order = orders.get(output.getKey());
            if (order == null || order.demandKg() <= 0 || output.getValue() <= 0) continue;
            var producers = producersByOutput.getOrDefault(output.getKey(), List.of());
            double totalWorkers = producers.stream().mapToDouble(value -> Math.max(1, value.allocatedWorkers())).sum();
            double share = Math.max(1, farm.allocatedWorkers()) / totalWorkers;
            requested = Math.max(requested, order.demandKg() * share / output.getValue());
        }
        return requested;
    }
}
