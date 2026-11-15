package com.spaceconquest.engine.ship;

/** Per-resource direct-sale totals for one miner, owner and asteroid belt. */
public record MiningResourceEconomics(int directSales, int salesWithoutCostQuote, double soldKg,
                                      double revenueCredits, double estimatedMinerFuelCostCredits,
                                      long firstSaleTurn, long lastSaleTurn, long elapsedBetweenSalesTurns) {
    public MiningResourceEconomics {
        if (directSales < 0 || salesWithoutCostQuote < 0 || salesWithoutCostQuote > directSales
                || !Double.isFinite(soldKg) || soldKg < 0
                || !Double.isFinite(revenueCredits) || revenueCredits < 0
                || !Double.isFinite(estimatedMinerFuelCostCredits) || estimatedMinerFuelCostCredits < 0
                || firstSaleTurn < 0 || lastSaleTurn < firstSaleTurn || elapsedBetweenSalesTurns < 0)
            throw new IllegalArgumentException("Invalid per-resource mining economics");
    }

    public static MiningResourceEconomics empty() {
        return new MiningResourceEconomics(0, 0, 0, 0, 0, 0, 0, 0);
    }

    public MiningResourceEconomics withSale(long turn, double quantityKg, double saleCredits,
                                             double estimatedFuelCostCredits, boolean hasCostQuote) {
        long first = directSales == 0 ? turn : firstSaleTurn;
        long elapsed = elapsedBetweenSalesTurns + (directSales == 0 ? 0 : Math.max(0, turn - lastSaleTurn));
        return new MiningResourceEconomics(directSales + 1, salesWithoutCostQuote + (hasCostQuote ? 0 : 1),
                soldKg + quantityKg, revenueCredits + saleCredits,
                estimatedMinerFuelCostCredits + estimatedFuelCostCredits,
                first, turn, elapsed);
    }
}
