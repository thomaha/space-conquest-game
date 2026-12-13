package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.market.MarketHubPricing;
import com.spaceconquest.engine.market.MarketProcessor;
import java.util.*;

/** Daily physical replacement demand from recorded municipal assets and their material service lives. */
public final class MunicipalAssetReplacementDemand {
    private MunicipalAssetReplacementDemand() {}

    public static Map<String, Map<String, Double>> bySector(Map<String, com.spaceconquest.engine.industry.OreInventory> assets) {
        var result = new TreeMap<String, Map<String, Double>>();
        if (assets == null) return Map.of();
        var policy = MunicipalMaterialPolicy.load();
        for (var sector : assets.entrySet()) {
            var rule = policy.sectors().get(sector.getKey());
            if (rule == null) continue;
            var materials = new TreeMap<String, Double>();
            for (var lot : sector.getValue().lots()) {
                double dailyKg = lot.massKg() * policy.annualReplacementRate()
                        / com.spaceconquest.engine.industry.ConstructionMaterialMaintenance.daysPerYear();
                if (dailyKg > 0 && Double.isFinite(dailyKg)) materials.merge(lot.materialId(), dailyKg, Double::sum);
            }
            if (!materials.isEmpty()) result.put(sector.getKey(), Map.copyOf(materials));
        }
        return Map.copyOf(result);
    }

    public static double unitPrice(GameState state, String bodyId, String materialId) {
        double quote = state.commercialHubs().stream().filter(hub -> bodyId.equals(hub.entityId()))
                .mapToDouble(hub -> {
                    var order = hub.activeOrders().get(materialId);
                    return order == null ? Double.NaN : MarketHubPricing.buyerPrice(hub, order.pricePerKg());
                }).filter(price -> Double.isFinite(price) && price > 0).min().orElse(Double.NaN);
        return Double.isFinite(quote) ? quote : MarketProcessor.basePricePerKg(materialId);
    }

    public static double cost(GameState state, String bodyId, Map<String, Double> materials) {
        return materials.entrySet().stream().mapToDouble(entry -> entry.getValue()
                * unitPrice(state, bodyId, entry.getKey())).sum();
    }

    /** Stable reference-price cost used to size budgets without feeding spot-price spikes back into demand. */
    public static double budgetCost(Map<String, Double> materials) {
        if (materials == null || materials.isEmpty()) return 0.0;
        return materials.entrySet().stream().mapToDouble(entry -> entry.getValue()
                * MarketProcessor.basePricePerKg(entry.getKey())).sum();
    }
}
