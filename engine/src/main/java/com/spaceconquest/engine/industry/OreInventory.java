package com.spaceconquest.engine.industry;

import java.util.*;

/** Sparse assayed stock. Untracked bulk has the commodity's reference composition.
 * Withdrawals blend proportionally, so the quoted grade equals the transferred grade. */
public record OreInventory(List<OreLot> lots) {
    public OreInventory {
        lots = lots == null ? List.of() : List.copyOf(lots);
        if (!Double.isFinite(lots.stream().mapToDouble(OreLot::massKg).sum()))
            throw new IllegalArgumentException("Assayed inventory overflow");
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
    /** Reconcile a bulk withdrawal without changing the remaining grade. Additions remain reference stock. */
    public OreInventory aligned(Map<String, Double> bulkKg) {
        var result = new ArrayList<OreLot>();
        for (var lot : lots) {
            double available = bulkKg.getOrDefault(lot.materialId(), 0.0);
            double tracked = massKg(lot.materialId());
            if (tracked > available + Math.max(1e-6, Math.abs(available) * 1e-10))
                throw new IllegalArgumentException("Assayed stock exceeds its bulk mass: " + lot.materialId());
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
        if (!Double.isFinite(kg) || !Double.isFinite(bulkKg) || kg < 0 || bulkKg < 0 || kg > bulkKg + 1e-6
                || massKg(material) > bulkKg + 1e-6) throw new IllegalArgumentException("Invalid assayed withdrawal for "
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
    public OreInventory remove(String material, double kg, double bulkKg) {
        if (kg < 0 || kg > bulkKg + 1e-6 || !Double.isFinite(kg) || !Double.isFinite(bulkKg))
            throw new IllegalArgumentException("Invalid assayed withdrawal");
        double ratio = bulkKg <= 0 ? 0 : Math.max(0, 1 - kg / bulkKg);
        var result = new ArrayList<OreLot>();
        for (var lot : lots) {
            if (!lot.materialId().equals(material)) result.add(lot);
            else if (ratio > 0) result.add(lot.scale(ratio));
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
