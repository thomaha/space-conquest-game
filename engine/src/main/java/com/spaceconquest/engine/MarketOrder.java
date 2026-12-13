package com.spaceconquest.engine;

/**
 * Represents a market order or commodity price state at a commercial hub.
 *
 * @param resourceId        material or product identifier
 * @param supplyKg          available supply in kilograms
 * @param demandKg          local demand in kilograms
 * @param pricePerKg        calculated spot price per kilogram
 * @param shortcomingScore  shortcoming score (S_m) indicating deficit severity
 */
public record MarketOrder(
        String resourceId,
        double supplyKg,
        double demandKg,
        double pricePerKg,
        double shortcomingScore,
        com.spaceconquest.engine.industry.OreInventory oreInventory
) {
    public MarketOrder {
        supplyKg = PhysicalUnitRounding.kilograms(supplyKg);
        demandKg = PhysicalUnitRounding.kilograms(demandKg);
        oreInventory = oreInventory == null ? com.spaceconquest.engine.industry.OreInventory.empty() : oreInventory;
        oreInventory = oreInventory.aligned(java.util.Map.of(resourceId, Math.max(0, supplyKg)));
    }
    public MarketOrder(String resourceId, double supplyKg, double demandKg, double pricePerKg, double shortcomingScore) {
        this(resourceId, supplyKg, demandKg, pricePerKg, shortcomingScore, null);
    }
    public MarketOrder withSupply(double kg) {
        return new MarketOrder(resourceId, kg, demandKg, pricePerKg, shortcomingScore,
                oreInventory.remove(resourceId, Math.max(0, supplyKg - kg), supplyKg));
    }
    public MarketOrder withInventory(com.spaceconquest.engine.industry.OreInventory inventory) {
        return new MarketOrder(resourceId, supplyKg, demandKg, pricePerKg, shortcomingScore, inventory);
    }
}
