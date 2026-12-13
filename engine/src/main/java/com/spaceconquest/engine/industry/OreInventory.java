package com.spaceconquest.engine.industry;

import java.util.*;

/** Assay and origin metadata for material already present in a general cargo manifest.
 * This record does not add storage capacity or physical mass. Untracked cargo has the
 * commodity's reference composition and withdrawals preserve the transferred blend. */
public record OreInventory(List<OreLot> lots) {
    private static final double RELATIVE_MASS_TOLERANCE = 1e-12;
    private static final double ABSOLUTE_MASS_TOLERANCE_KG = 1e-5;
    public OreInventory {
        lots = quantize(lots == null ? List.of() : lots);
        if (!Double.isFinite(lots.stream().mapToDouble(OreLot::massKg).sum()))
            throw new IllegalArgumentException("Assayed inventory overflow");
    }

    private static List<OreLot> quantize(List<OreLot> source) {
        var byMaterial = new LinkedHashMap<String, List<OreLot>>();
        for (var lot : source) byMaterial.computeIfAbsent(lot.materialId(), ignored -> new ArrayList<>()).add(lot);
        var result = new ArrayList<OreLot>();
        for (var materialLots : byMaterial.values()) {
            double exactTotal = materialLots.stream().mapToDouble(OreLot::massKg).sum();
            double targetTotal = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(exactTotal);
            var masses = materialLots.stream().mapToDouble(lot -> Math.floor(lot.massKg())).toArray();
            double wholeTotal = java.util.Arrays.stream(masses).sum();
            int remainingUnits = Math.clamp(Math.round(targetTotal - wholeTotal), 0, masses.length);
            var order = new ArrayList<Integer>();
            for (int index = 0; index < masses.length; index++) order.add(index);
            order.sort(Comparator.<Integer>comparingDouble(index ->
                    materialLots.get(index).massKg() - masses[index]).reversed().thenComparingInt(Integer::intValue));
            for (int index = 0; index < remainingUnits; index++) masses[order.get(index)] += 1.0;
            for (int index = 0; index < masses.length; index++) if (masses[index] >= 1.0) {
                OreLot lot = materialLots.get(index);
                result.add(new OreLot(lot.materialId(), lot.originId(), masses[index], lot.assay()));
            }
        }
        return List.copyOf(result);
    }
    public static OreInventory empty() { return new OreInventory(List.of()); }
    public double massKg(String material) {
        return lots.stream().filter(l -> l.materialId().equals(material)).mapToDouble(OreLot::massKg).sum();
    }
    public OreInventory plus(OreInventory incoming) {
        var merged = new LinkedHashMap<String, OreLot>();
        for (var lot : java.util.stream.Stream.concat(lots.stream(), incoming.lots.stream()).toList()) {
            String key = lot.materialId() + "\n" + lot.originId();
            var previous = merged.get(key);
            if (previous == null) merged.put(key, lot);
            else {
                double mass = previous.massKg() + lot.massKg();
                merged.put(key, new OreLot(lot.materialId(), lot.originId(), mass,
                        previous.assay().blend(previous.massKg(), lot.assay(), lot.massKg())));
            }
        }
        return new OreInventory(new ArrayList<>(merged.values()));
    }
    /** Reconcile assay metadata to authoritative bulk cargo without changing its remaining grade. */
    public OreInventory aligned(Map<String, Double> bulkKg) {
        var result = new ArrayList<OreLot>();
        for (var lot : lots) {
            double available = bulkKg.getOrDefault(lot.materialId(), 0.0);
            double tracked = massKg(lot.materialId());
            double ratio = Math.min(1, Math.max(0, available) / tracked);
            addScaledLot(result, lot, ratio);
        }
        return new OreInventory(result);
    }
    public OreInventory adjusted(Map<String, Double> before, Map<String, Double> after) {
        var result = this;
        for (var entry : before.entrySet()) {
            double removed = entry.getValue() - after.getOrDefault(entry.getKey(), 0.0);
            if (removed > 0) result = result.remove(entry.getKey(), removed, entry.getValue());
        }
        return result.aligned(after);
    }
    public OreInventory take(String material, double kg, double bulkKg) {
        double excessKg = massKg(material) - bulkKg;
        if (!Double.isFinite(kg) || !Double.isFinite(bulkKg) || kg < 0 || bulkKg < 0 || kg > bulkKg + massTolerance(bulkKg)
                || (excessKg > massTolerance(bulkKg)
                && com.spaceconquest.engine.PhysicalUnitRounding.kilograms(excessKg) > 1.0)) throw new IllegalArgumentException("Invalid assayed withdrawal for "
                + material + ": request=" + kg + ", bulk=" + bulkKg + ", tracked=" + massKg(material));
        if (kg == 0 || bulkKg == 0) return empty();
        var result = new ArrayList<OreLot>();
        double ratio = Math.min(1, kg / bulkKg);
        for (var lot : lots) if (lot.materialId().equals(material)) addScaledLot(result, lot, ratio);
        double untracked = Math.max(0, bulkKg - massKg(material)) * ratio;
        if (untracked > 0) result.add(new OreLot(material, "reference:" + material, untracked, OreAssay.standard(material)));
        return new OreInventory(result);
    }
    private static void addScaledLot(List<OreLot> target, OreLot lot, double fraction) {
        double scaledMass = lot.massKg() * fraction;
        if (scaledMass > 0) target.add(new OreLot(lot.materialId(), lot.originId(), scaledMass, lot.assay()));
    }
    private static double massTolerance(double massKg) {
        return Math.max(ABSOLUTE_MASS_TOLERANCE_KG, Math.abs(massKg) * RELATIVE_MASS_TOLERANCE);
    }
    public OreInventory remove(String material, double kg, double bulkKg) {
        if (kg < 0 || kg > bulkKg + massTolerance(bulkKg) || !Double.isFinite(kg) || !Double.isFinite(bulkKg))
            throw new IllegalArgumentException("Invalid assayed withdrawal");
        double ratio = bulkKg <= 0 ? 0 : Math.max(0, 1 - kg / bulkKg);
        var result = new ArrayList<OreLot>();
        for (var lot : lots) {
            if (!lot.materialId().equals(material)) result.add(lot);
            else if (ratio > 0) addScaledLot(result, lot, ratio);
        }
        return new OreInventory(result);
    }
    public Map<String, Double> elementsKg(String material, double bulkKg) {
        var result = new TreeMap<String, Double>();
        for (var lot : take(material, bulkKg, bulkKg).lots)
            lot.assay().elementsKg(lot.massKg()).forEach((element, kg) -> result.merge(element, kg, Double::sum));
        return Map.copyOf(result);
    }
    public OreAssay assay(String material, double bulkKg) {
        if (bulkKg <= 0) return OreAssay.standard(material);
        var lots = take(material, bulkKg, bulkKg).lots();
        if (lots.isEmpty()) return OreAssay.standard(material);
        if (lots.size() == 1 || lots.stream().allMatch(lot -> lots.getFirst().assay().sameComposition(lot.assay())))
            return lots.getFirst().assay();
        OreAssay combined = lots.getFirst().assay();
        double combinedMass = lots.getFirst().massKg();
        for (var lot : lots.stream().skip(1).toList()) {
            combined = combined.blend(combinedMass, lot.assay(), lot.massKg());
            combinedMass += lot.massKg();
        }
        return combined;
    }
}
