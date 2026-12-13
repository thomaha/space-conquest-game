package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.PhysicalUnitRounding;
import java.util.*;

/** Private wastewater and released-element custody; daily supply is measured, never inferred from population. */
public record HouseholdWater(long lastProcessedTurn, OreInventory wastewater, Map<String, Double> releasedElementsKg,
        double requiredKg, double purchasedKg, double salesCredits, double sanitationCoverage,
        double unmanagedWasteDisposedKg) {
    public HouseholdWater(long lastProcessedTurn, OreInventory wastewater, Map<String, Double> releasedElementsKg,
            double requiredKg, double purchasedKg, double salesCredits, double sanitationCoverage) {
        this(lastProcessedTurn, wastewater, releasedElementsKg, requiredKg, purchasedKg, salesCredits,
                sanitationCoverage, 0.0);
    }

    public HouseholdWater {
        wastewater = wastewater == null ? OreInventory.empty() : wastewater;
        releasedElementsKg = PhysicalUnitRounding.kilograms(releasedElementsKg);
        requiredKg = PhysicalUnitRounding.kilograms(requiredKg);
        purchasedKg = PhysicalUnitRounding.kilograms(purchasedKg);
        unmanagedWasteDisposedKg = PhysicalUnitRounding.kilograms(unmanagedWasteDisposedKg);
        if (!amount(requiredKg) || !amount(purchasedKg) || !amount(salesCredits)
                || !Double.isFinite(sanitationCoverage) || sanitationCoverage < 0 || sanitationCoverage > 1
                || !amount(unmanagedWasteDisposedKg)
                || releasedElementsKg.values().stream().anyMatch(v -> !amount(v)))
            throw new IllegalArgumentException("Invalid household water custody");
    }
    private static boolean amount(double v) { return Double.isFinite(v) && v >= 0; }
    public static HouseholdWater empty() { return new HouseholdWater(-1, null, Map.of(), 0, 0, 0, 1); }
    public boolean hasCustody() { return !wastewater.lots().isEmpty() || !releasedElementsKg.isEmpty(); }
    public double fulfillment() { return requiredKg == 0 ? 1 : Math.clamp(purchasedKg / requiredKg, 0, 1); }
    public HouseholdWater withSanitation(double coverage) {
        return new HouseholdWater(lastProcessedTurn, wastewater, releasedElementsKg, requiredKg, purchasedKg,
                salesCredits, coverage, unmanagedWasteDisposedKg);
    }
    public HouseholdWater consumed(long turn, double required, OreInventory supplied) {
        return consumed(turn, required, supplied, HouseholdWaterPolicy.load().wastewaterFraction());
    }
    public HouseholdWater consumed(long turn, double required, OreInventory supplied, double wastewaterFraction) {
        if (!Double.isFinite(wastewaterFraction) || wastewaterFraction < 0 || wastewaterFraction > 1)
            throw new IllegalArgumentException("Invalid wastewater capture fraction");
        var policy = HouseholdWaterPolicy.load(); var held = wastewater; var released = new TreeMap<>(releasedElementsKg);
        double kg = 0;
        for (var lot : supplied.lots()) {
            if (!policy.potableMaterialId().equals(lot.materialId()))
                throw new IllegalArgumentException("Households require the potable water grade");
            kg += lot.massKg();
            held = held.plus(new OreInventory(List.of(new OreLot(policy.wastewaterMaterialId(), "household:water",
                    lot.massKg() * wastewaterFraction, lot.assay()))));
            lot.assay().elementsKg(lot.massKg() * (1 - wastewaterFraction))
                    .forEach((e, value) -> released.merge(e, value, Double::sum));
        }
        return new HouseholdWater(turn, held, released, required, kg, 0, sanitationCoverage,
                unmanagedWasteDisposedKg);
    }
    public HouseholdWater withWastewater(OreInventory value) {
        return new HouseholdWater(lastProcessedTurn, value, releasedElementsKg, requiredKg, purchasedKg,
                salesCredits, sanitationCoverage, unmanagedWasteDisposedKg);
    }

    /** Models unmanaged monthly disposal, retaining the released elemental mass in the ledger. */
    public HouseholdWater disposeUnmanagedWastewater(double fraction) {
        if (!Double.isFinite(fraction) || fraction < 0 || fraction > 1)
            throw new IllegalArgumentException("Invalid wastewater disposal fraction");
        if (fraction == 0) return this;
        String materialId = HouseholdWaterPolicy.load().wastewaterMaterialId();
        double mass = wastewater.massKg(materialId);
        if (mass <= 0) return this;
        double disposedKg = mass * fraction;
        var released = new TreeMap<>(releasedElementsKg);
        wastewater.take(materialId, disposedKg, mass).lots().forEach(lot ->
                lot.assay().elementsKg(lot.massKg())
                        .forEach((element, kg) -> released.merge(element, kg, Double::sum)));
        return new HouseholdWater(lastProcessedTurn, wastewater.remove(materialId, disposedKg, mass), released,
                requiredKg, purchasedKg, salesCredits, sanitationCoverage,
                unmanagedWasteDisposedKg + disposedKg);
    }
}
