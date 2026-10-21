package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.industry.*;
import java.util.*;

/** Finite private possessions, collected discarded goods and unrecovered elemental waste. */
public record HouseholdDurables(long lastRetirementTurn, OreInventory assets, OreInventory collected,
                                Map<String, Double> wasteElementsKg, Map<String, Double> retiredKg,
                                double recyclingSalesCredits) {
    public HouseholdDurables {
        assets = assets == null ? OreInventory.empty() : assets;
        collected = collected == null ? OreInventory.empty() : collected;
        wasteElementsKg = wasteElementsKg == null ? Map.of() : Map.copyOf(wasteElementsKg);
        retiredKg = retiredKg == null ? Map.of() : Map.copyOf(retiredKg);
        if (!Double.isFinite(recyclingSalesCredits) || recyclingSalesCredits < 0
                || wasteElementsKg.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0)
                || retiredKg.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0))
            throw new IllegalArgumentException("Invalid household durable custody");
    }
    public static HouseholdDurables empty() { return new HouseholdDurables(-1, null, null, Map.of(), Map.of(), 0); }
    public boolean hasCustody() { return !assets.lots().isEmpty() || !collected.lots().isEmpty() || !wasteElementsKg.isEmpty(); }

    public HouseholdDurables retire(long turn, String profession) {
        if (turn <= lastRetirementTurn) return this;
        var retained = new ArrayList<OreLot>(); var discarded = collected;
        var waste = new TreeMap<>(wasteElementsKg); var retired = new TreeMap<String, Double>();
        for (var lot : assets.lots()) {
            var rule = HouseholdDemandPolicy.load().durables().get(lot.materialId());
            if (rule == null) { retained.add(lot); continue; }
            double wear = 1 / HouseholdDemandPolicy.load().serviceLifeDays(lot.materialId(), profession);
            if (wear < 1) retained.add(lot.scale(1 - wear));
            double kg = lot.massKg() * wear;
            retired.merge(lot.materialId(), kg, Double::sum);
            if (rule.collectionFraction() > 0) discarded = discarded.plus(new OreInventory(List.of(new OreLot(
                    rule.discardedMaterialId(), "household:" + rule.discardedMaterialId(), kg * rule.collectionFraction(), lot.assay()))));
            lot.assay().elementsKg(kg * (1 - rule.collectionFraction())).forEach((e, amount) -> waste.merge(e, amount, Double::sum));
        }
        return new HouseholdDurables(turn, new OreInventory(retained), discarded, waste, retired, 0);
    }
    public HouseholdDurables acquired(OreInventory goods) {
        return new HouseholdDurables(lastRetirementTurn, assets.plus(goods), collected, wasteElementsKg, retiredKg, recyclingSalesCredits);
    }
    public HouseholdDurables afterSale(OreInventory remaining, double credits) {
        return new HouseholdDurables(lastRetirementTurn, assets, remaining, wasteElementsKg, retiredKg, recyclingSalesCredits + credits);
    }
    public HouseholdDurables scale(double fraction) {
        var waste = new TreeMap<String, Double>(); var retired = new TreeMap<String, Double>();
        wasteElementsKg.forEach((e, kg) -> { if (fraction > 0) waste.put(e, kg * fraction); });
        retiredKg.forEach((id, kg) -> { if (fraction > 0) retired.put(id, kg * fraction); });
        return new HouseholdDurables(lastRetirementTurn, scaled(assets, fraction), scaled(collected, fraction), waste, retired, recyclingSalesCredits * fraction);
    }
    public HouseholdDurables plus(HouseholdDurables other) {
        var waste = new TreeMap<>(wasteElementsKg); var retired = new TreeMap<>(retiredKg);
        other.wasteElementsKg.forEach((e, kg) -> waste.merge(e, kg, Double::sum));
        other.retiredKg.forEach((id, kg) -> retired.merge(id, kg, Double::sum));
        return new HouseholdDurables(Math.max(lastRetirementTurn, other.lastRetirementTurn), assets.plus(other.assets),
                collected.plus(other.collected), waste, retired, recyclingSalesCredits + other.recyclingSalesCredits);
    }
    private static OreInventory scaled(OreInventory inventory, double fraction) {
        return fraction == 0 ? OreInventory.empty() : new OreInventory(inventory.lots().stream().map(l -> l.scale(fraction)).toList());
    }
}
