package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.PhysicalUnitRounding;
import com.spaceconquest.engine.industry.ConstructionMaterialMaintenance;
import com.spaceconquest.engine.market.MarketHubPricing;
import com.spaceconquest.engine.market.MarketProcessor;
import java.util.*;

/** Daily physical replacement demand from recorded municipal assets and their material service lives. */
public final class MunicipalAssetReplacementDemand {
    private MunicipalAssetReplacementDemand() {}

    /** Local household and public asset upkeep, excluding construction and unfunded sector shares. */
    public static Map<String, Double> plannedDailyUse(GameState state, String bodyId) {
        var demand = new TreeMap<String, Double>();
        for (var sheet : state.planetaryBalanceSheets()) {
            if (!bodyId.equals(sheet.planetId())) continue;
            var housingMass = new HashMap<String, Double>();
            sheet.residentialHousing().installedMaterials().lots().forEach(lot ->
                    housingMass.merge(lot.materialId(), lot.massKg(), Double::sum));
            ConstructionMaterialMaintenance.dailyHousingReplacementRequirements(housingMass)
                    .forEach((material, kg) -> demand.merge(material, kg, Double::sum));
            var economy = state.systemEconomies().stream().filter(e -> e.systemId().equals(sheet.systemId())
                    && e.empireId().equals(sheet.empireId())).findFirst().orElse(null);
            if (economy == null) continue;
            bySector(sheet.municipalMaterials().sectorAssets(), state.turn()).forEach((sector, materials) -> {
                double share = economy.allocationForSector(sector);
                if (share > 0) materials.forEach((material, kg) -> demand.merge(material, kg * share, Double::sum));
            });
        }
        return Map.copyOf(demand);
    }

    public static Map<String, Map<String, Double>> bySector(Map<String, com.spaceconquest.engine.industry.OreInventory> assets) {
        return bySector(assets, 0);
    }

    /** Turn zero forecasts average use. Settlement schedules whole kg without a per-lot wear ledger. */
    static Map<String, Map<String, Double>> bySector(Map<String, com.spaceconquest.engine.industry.OreInventory> assets,
                                                    long turn) {
        var result = new TreeMap<String, Map<String, Double>>();
        if (assets == null) return Map.of();
        var policy = MunicipalMaterialPolicy.load();
        for (var sector : assets.entrySet()) {
            var rule = policy.sectors().get(sector.getKey());
            if (rule == null) continue;
            var materials = new TreeMap<String, Double>();
            for (var lot : sector.getValue().lots()) {
                double dailyKg = lot.massKg() * policy.dailyReplacementFraction(lot.materialId());
                if (dailyKg > 0 && Double.isFinite(dailyKg)) materials.merge(lot.materialId(), dailyKg, Double::sum);
            }
            if (turn > 0) materials.replaceAll((id, kg) -> scheduledKg(kg, turn));
            if (!materials.isEmpty()) result.put(sector.getKey(), Map.copyOf(materials));
        }
        return Map.copyOf(result);
    }

    private static double scheduledKg(double dailyKg, long turn) {
        return PhysicalUnitRounding.kilograms(dailyKg * turn)
                - PhysicalUnitRounding.kilograms(dailyKg * (turn - 1));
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
