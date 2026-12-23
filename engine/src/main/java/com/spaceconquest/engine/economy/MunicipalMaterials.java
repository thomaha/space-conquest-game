package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.PhysicalUnitRounding;
import java.util.Map;

/** Durable local public assets, recoverable stock and retained waste, all independent of fiscal estimates. */
public record MunicipalMaterials(long lastProcessedTurn, Map<String, OreInventory> sectorAssets,
        OreInventory recoveredStock, Map<String, Double> wasteElementsKg,
        Map<String, Double> purchasesKg, Map<String, Double> recoveredKg,
        double purchaseCredits, double recyclingSalesCredits, Map<String, ServiceCoverage> serviceCoverage) {
    public record ServiceCoverage(double requiredCredits, double purchasedCredits) {
        public ServiceCoverage {
            if (!Double.isFinite(requiredCredits) || requiredCredits < 0 || !Double.isFinite(purchasedCredits)
                    || purchasedCredits < 0 || purchasedCredits > requiredCredits + 1e-6)
                throw new IllegalArgumentException("Invalid municipal service coverage");
        }
        public double fraction() { return requiredCredits == 0 ? 1 : Math.clamp(purchasedCredits / requiredCredits, 0, 1); }
    }
    public MunicipalMaterials(long lastProcessedTurn, Map<String, OreInventory> sectorAssets,
            OreInventory recoveredStock, Map<String, Double> wasteElementsKg, Map<String, Double> purchasesKg,
            Map<String, Double> recoveredKg, double purchaseCredits, double recyclingSalesCredits) {
        this(lastProcessedTurn, sectorAssets, recoveredStock, wasteElementsKg, purchasesKg, recoveredKg,
                purchaseCredits, recyclingSalesCredits, Map.of());
    }
    public MunicipalMaterials {
        sectorAssets = sectorAssets == null ? Map.of() : Map.copyOf(sectorAssets);
        recoveredStock = recoveredStock == null ? OreInventory.empty() : recoveredStock;
        // Retired goods are whole kg. Their elemental composition must still sum to that mass.
        wasteElementsKg = wasteElementsKg == null ? Map.of() : Map.copyOf(wasteElementsKg);
        if (wasteElementsKg.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0))
            throw new IllegalArgumentException("Invalid municipal waste composition");
        purchasesKg = amounts(purchasesKg); recoveredKg = amounts(recoveredKg);
        serviceCoverage = serviceCoverage == null ? Map.of() : Map.copyOf(serviceCoverage);
        if (!Double.isFinite(purchaseCredits) || purchaseCredits < 0
                || !Double.isFinite(recyclingSalesCredits) || recyclingSalesCredits < 0)
            throw new IllegalArgumentException("Invalid municipal material settlement");
    }
    private static Map<String, Double> amounts(Map<String, Double> values) {
        var result = PhysicalUnitRounding.kilograms(values);
        if (result.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0))
            throw new IllegalArgumentException("Invalid municipal material quantity");
        return result;
    }
    public static MunicipalMaterials empty() {
        return new MunicipalMaterials(-1, Map.of(), OreInventory.empty(), Map.of(), Map.of(), Map.of(), 0, 0);
    }
    public boolean hasAssets() { return !sectorAssets.isEmpty() || !recoveredStock.lots().isEmpty() || !wasteElementsKg.isEmpty(); }
}
