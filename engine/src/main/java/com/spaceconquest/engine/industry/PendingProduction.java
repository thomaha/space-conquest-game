package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.PhysicalUnitRounding;

import java.util.Map;

/** Paid material held in an installed process line until passive residence is complete. */
public record PendingProduction(String applicationId, long readyTurn, double batches,
                                Map<String, Double> outputsKg, OreInventory oreInventory) {
    public PendingProduction {
        if (applicationId == null || applicationId.isBlank() || readyTurn < 0
                || !Double.isFinite(batches) || batches <= 0 || outputsKg == null || outputsKg.isEmpty()
                || outputsKg.values().stream().anyMatch(v -> v == null || !Double.isFinite(v) || v <= 0))
            throw new IllegalArgumentException("Invalid pending production");
        var roundedOutputs = new java.util.HashMap<String, Double>();
        PhysicalUnitRounding.kilograms(outputsKg).forEach((id, kg) -> {
            if (kg > 0) roundedOutputs.put(id, kg);
        });
        outputsKg = Map.copyOf(roundedOutputs);
        if (outputsKg.isEmpty()) throw new IllegalArgumentException("Pending production has no whole-kilogram output");
        oreInventory = oreInventory == null ? OreInventory.empty() : oreInventory.aligned(outputsKg);
    }

    public boolean ready(long turn) { return turn >= readyTurn; }
}
