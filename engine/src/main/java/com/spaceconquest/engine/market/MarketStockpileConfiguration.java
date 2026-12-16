package com.spaceconquest.engine.market;

import com.spaceconquest.engine.PhysicalUnitRounding;

import java.util.Map;

/** Data-defined local stockpile targets and market account startup capital. */
public record MarketStockpileConfiguration(double defaultTargetStockKg, double refillDays,
                                            double initialHubAccountCredits,
                                            double defaultTransactionProfitMarginRate,
                                            double minimumTransactionProfitMarginRate,
                                            double maximumTransactionProfitMarginRate,
                                            Map<String, Double> targetStockKgByMaterial,
                                            double priceTargetDays) {
    public MarketStockpileConfiguration {
        defaultTargetStockKg = PhysicalUnitRounding.kilograms(defaultTargetStockKg);
        targetStockKgByMaterial = PhysicalUnitRounding.kilograms(targetStockKgByMaterial);
        if (!Double.isFinite(defaultTargetStockKg) || defaultTargetStockKg <= 0
                || !Double.isFinite(refillDays) || refillDays <= 0
                || !Double.isFinite(priceTargetDays) || priceTargetDays <= 0
                || !Double.isFinite(initialHubAccountCredits) || initialHubAccountCredits < 0
                || !Double.isFinite(minimumTransactionProfitMarginRate)
                || !Double.isFinite(defaultTransactionProfitMarginRate)
                || !Double.isFinite(maximumTransactionProfitMarginRate)
                || minimumTransactionProfitMarginRate < -1 || maximumTransactionProfitMarginRate > 1
                || minimumTransactionProfitMarginRate > defaultTransactionProfitMarginRate
                || defaultTransactionProfitMarginRate > maximumTransactionProfitMarginRate
                || targetStockKgByMaterial.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                || entry.getKey().isBlank() || entry.getValue() == null
                || !Double.isFinite(entry.getValue()) || entry.getValue() < 0))
            throw new IllegalArgumentException("Invalid market stockpile configuration");
    }
}
