package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.PhysicalUnitRounding;

import java.util.Map;
import java.util.HashMap;
import java.util.TreeMap;

/** Household-owned inputs set aside for later cottage production. */
public record HouseholdArtisanInventory(Map<String, Double> stockKg, double farmlandHectares) {
    public record ProductionResult(ArtisanConsumerGoodsPolicy.Plan plan,
                                  HouseholdArtisanInventory remainingInventory) { }

    public HouseholdArtisanInventory {
        if (!Double.isFinite(farmlandHectares) || farmlandHectares < 0)
            throw new IllegalArgumentException("Invalid household artisan farmland");
        var checked = new TreeMap<String, Double>();
        if (stockKg != null) stockKg.forEach((material, kg) -> {
            if (material == null || material.isBlank() || kg == null || !Double.isFinite(kg) || kg < 0)
                throw new IllegalArgumentException("Invalid household artisan input stock");
            double rounded = PhysicalUnitRounding.kilograms(kg);
            if (rounded > 0) checked.put(material, rounded);
        });
        stockKg = Map.copyOf(checked);
    }

    public HouseholdArtisanInventory(Map<String, Double> stockKg) { this(stockKg, 0); }

    public static HouseholdArtisanInventory empty() { return new HouseholdArtisanInventory(Map.of()); }

    /** Plans craft work from this population group's shared activity stock and debits consumed inputs. */
    public ProductionResult produceConsumerGoods(ArtisanConsumerGoodsPolicy policy, double workerDays) {
        if (policy == null) throw new IllegalArgumentException("Artisan production policy is required");
        ArtisanConsumerGoodsPolicy.Plan plan = policy.plan(workerDays, stockKg);
        Map<String, Double> remaining = new HashMap<>(stockKg);
        plan.inputKgByMaterial().forEach((material, used) ->
                remaining.computeIfPresent(material, (ignored, available) -> Math.max(0, available - used)));
        return new ProductionResult(plan, new HouseholdArtisanInventory(remaining, farmlandHectares));
    }

    public HouseholdArtisanInventory withFarmlandHectares(double hectares) {
        return new HouseholdArtisanInventory(stockKg, hectares);
    }

    public HouseholdArtisanInventory withStockKg(Map<String, Double> stock) {
        return new HouseholdArtisanInventory(stock, farmlandHectares);
    }

    public boolean isEmpty() { return stockKg.isEmpty() && farmlandHectares <= 0; }
}
