package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.PhysicalUnitRounding;

import java.util.List;
import java.util.Map;

/** Facility-owned physical residue and a bounded latest receipt; intake selection is tick-owned state. */
public record RefineryState(String feedstockMaterialId, String selectedTailingsId,
                           List<RefineryLot> tailings, Receipt latestReceipt,
                           Map<String, Double> operatingConditionOverrides) {
    public RefineryState(String feedstockMaterialId, String selectedTailingsId,
                         List<RefineryLot> tailings, Receipt latestReceipt) {
        this(feedstockMaterialId, selectedTailingsId, tailings, latestReceipt, Map.of());
    }
    public record Receipt(long turn, String recoveryApplicationId, RefineryLot intake,
                          Map<String, Double> purchasedInputsKg, Map<String, Double> productsKg,
                          RefineryLot residue, double batches) {
        public Receipt {
            purchasedInputsKg = PhysicalUnitRounding.kilograms(purchasedInputsKg);
            productsKg = PhysicalUnitRounding.kilograms(productsKg);
        }
    }
    public RefineryState {
        tailings = tailings == null ? List.of() : List.copyOf(tailings);
        operatingConditionOverrides = operatingConditionOverrides == null ? Map.of() : Map.copyOf(operatingConditionOverrides);
        if (tailings.stream().map(RefineryLot::id).distinct().count() != tailings.size())
            throw new IllegalArgumentException("Duplicate refinery tailings lot");
    }
    public static RefineryState empty() { return new RefineryState(null, null, List.of(), null); }
    public double storedKg() { return tailings.stream().mapToDouble(RefineryLot::massKg).sum(); }
    public RefineryState select(String material, String tailingsId) {
        return new RefineryState(material, tailingsId, tailings, latestReceipt, operatingConditionOverrides);
    }
    public RefineryState withOperatingCondition(String parameter, double value) {
        var updated = new java.util.HashMap<>(operatingConditionOverrides);
        updated.put(parameter, value);
        return new RefineryState(feedstockMaterialId, selectedTailingsId, tailings, latestReceipt, updated);
    }
}
