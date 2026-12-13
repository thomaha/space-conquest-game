package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.PhysicalUnitRounding;

import java.util.Map;
import java.util.TreeMap;

/** Persistent household food stocks retained from its own production. */
public record HouseholdFoodPantry(Map<String, Double> stockKg) {
    public HouseholdFoodPantry {
        var checked = new TreeMap<String, Double>();
        if (stockKg != null) stockKg.forEach((material, kg) -> {
            if (material == null || material.isBlank() || kg == null || !Double.isFinite(kg) || kg < 0)
                throw new IllegalArgumentException("Invalid household pantry stock");
            double rounded = PhysicalUnitRounding.kilograms(kg);
            if (rounded > 0) checked.put(material, rounded);
        });
        stockKg = Map.copyOf(checked);
    }

    public static HouseholdFoodPantry empty() { return new HouseholdFoodPantry(Map.of()); }

    public HouseholdFoodPantry withStock(Map<String, Double> remainingKg) {
        return new HouseholdFoodPantry(remainingKg);
    }

    public boolean isEmpty() { return stockKg.isEmpty(); }
}
