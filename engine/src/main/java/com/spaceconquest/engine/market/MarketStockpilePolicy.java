package com.spaceconquest.engine.market;

import com.spaceconquest.engine.MarketOrder;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

/** Shared minimum inventory targets used by market demand and physical freight sales. */
public final class MarketStockpilePolicy {
    private static final com.spaceconquest.engine.market.MarketStockpileConfiguration CONFIG = loadConfiguration();
    private static final Map<String, Double> BASE_TARGETS_KG = loadTargets();

    private MarketStockpilePolicy() {}

    private static com.spaceconquest.engine.market.MarketStockpileConfiguration loadConfiguration() {
        try { return com.spaceconquest.engine.DataModelLoader.loadMarketStockpileConfiguration(); }
        catch (IOException failure) { throw new UncheckedIOException(failure); }
    }

    private static Map<String, Double> loadTargets() {
        Map<String, Double> targets = new HashMap<>();
        try {
            var materials = com.spaceconquest.engine.DataModelLoader.loadMaterials();
            var ids = materials.stream().map(com.spaceconquest.engine.Material::id).collect(Collectors.toSet());
            if (!ids.containsAll(CONFIG.targetStockKgByMaterial().keySet()))
                throw new IllegalArgumentException("Market stockpile target references an unknown material");
            materials.forEach(material ->
                    targets.put(material.id(), CONFIG.targetStockKgByMaterial()
                            .getOrDefault(material.id(), CONFIG.defaultTargetStockKg())));
        } catch (IOException failure) { throw new UncheckedIOException(failure); }
        CONFIG.targetStockKgByMaterial().forEach(targets::put);
        return Map.copyOf(targets);
    }

    public static double baseTargetKg(String resourceId) {
        return BASE_TARGETS_KG.getOrDefault(resourceId, CONFIG.defaultTargetStockKg());
    }

    public static Map<String, Double> baseTargetsKg() {
        return BASE_TARGETS_KG;
    }

    public static double refillHorizonDays() {
        return CONFIG.refillDays();
    }

    /** Prices use one shared availability horizon; replenishment has its own shared reserve horizon. */
    public static double priceTargetDays() {
        return CONFIG.priceTargetDays();
    }

    public static double initialHubAccountCredits() {
        return CONFIG.initialHubAccountCredits();
    }

    public static double defaultTransactionProfitMarginRate() {
        return CONFIG.defaultTransactionProfitMarginRate();
    }

    public static double minimumTransactionProfitMarginRate() {
        return CONFIG.minimumTransactionProfitMarginRate();
    }

    public static double maximumTransactionProfitMarginRate() {
        return CONFIG.maximumTransactionProfitMarginRate();
    }

    public static double targetStockKg(MarketOrder order) {
        if (order == null || !Double.isFinite(order.demandKg()) || order.demandKg() <= 0.0)
            return 0.0;
        double supply = Math.max(0.0, order.supplyKg());
        double base = baseTargetKg(order.resourceId());
        double totalDemand = order.demandKg();
        double refillDays = CONFIG.refillDays();
        double directTarget = totalDemand * refillDays;
        if (supply >= directTarget) return Math.max(base, directTarget);
        double fixedTargetUse = Math.max(0.0, totalDemand
                - Math.max(0.0, base - supply) / refillDays);
        if (fixedTargetUse * refillDays <= base) return base;
        double replenishmentUse = (totalDemand + supply / refillDays) / 2.0;
        return Math.max(base, replenishmentUse * refillDays);
    }

    /** Extends the decoded use-based target for production or delivery lead time. */
    public static double targetStockKg(MarketOrder order, double horizonDays) {
        if (order == null || !Double.isFinite(horizonDays) || horizonDays <= 0) return 0.0;
        double target = targetStockKg(order);
        double base = baseTargetKg(order.resourceId());
        if (target <= base) return target;
        return target / CONFIG.refillDays() * horizonDays;
    }
}
