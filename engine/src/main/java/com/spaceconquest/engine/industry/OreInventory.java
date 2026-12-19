package com.spaceconquest.engine.industry;

import java.util.*;

/** Assay and origin metadata for material already present in a general cargo manifest.
 * This record does not add storage capacity or physical mass. Untracked cargo has the
 * commodity's reference composition and withdrawals preserve the transferred blend. */
public record OreInventory(List<OreLot> lots) {
    private static final double RELATIVE_MASS_TOLERANCE = 1e-12;
    private static final double ABSOLUTE_MASS_TOLERANCE_KG = 1e-5;
    private static final OreInventory EMPTY = new OreInventory(List.of());
    public OreInventory {
        lots = lots == null || lots.isEmpty() ? List.of() : quantize(lots);
        double totalMassKg = 0;
        for (var lot : lots) totalMassKg += lot.massKg();
        if (!Double.isFinite(totalMassKg)) throw new IllegalArgumentException("Assayed inventory overflow");
    }

    private static List<OreLot> quantize(List<OreLot> source) {
        if (alreadyWholeKilograms(source)) return List.copyOf(source);
        if (source.size() == 1) {
            OreLot lot = source.getFirst();
            double rounded = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(lot.massKg());
            return rounded < 1 ? List.of()
                    : List.of(new OreLot(lot.materialId(), lot.originId(), rounded, lot.assay()));
        }
        var materialIds = new HashSet<String>();
        boolean oneLotPerMaterial = true;
        for (var lot : source) if (!materialIds.add(lot.materialId())) {
            oneLotPerMaterial = false;
            break;
        }
        if (oneLotPerMaterial) return quantizeDistinctMaterials(source);
        var byMaterial = new LinkedHashMap<String, List<OreLot>>();
        for (var lot : source) byMaterial.computeIfAbsent(lot.materialId(), ignored -> new ArrayList<>()).add(lot);
        var result = new ArrayList<OreLot>();
        for (var materialLots : byMaterial.values()) {
            double exactTotal = 0;
            for (var lot : materialLots) exactTotal += lot.massKg();
            double targetTotal = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(exactTotal);
            var masses = new double[materialLots.size()];
            for (int index = 0; index < masses.length; index++)
                masses[index] = Math.floor(materialLots.get(index).massKg());
            double wholeTotal = 0;
            for (double mass : masses) wholeTotal += mass;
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

    private static boolean alreadyWholeKilograms(List<OreLot> source) {
        for (var lot : source) if (lot.massKg() != Math.rint(lot.massKg())) return false;
        return true;
    }

    private static List<OreLot> quantizeDistinctMaterials(List<OreLot> source) {
        var result = new ArrayList<OreLot>(source.size());
        for (var lot : source) {
            double rounded = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(lot.massKg());
            if (rounded >= 1) result.add(new OreLot(lot.materialId(), lot.originId(), rounded, lot.assay()));
        }
        return List.copyOf(result);
    }
    public static OreInventory empty() { return EMPTY; }
    public double massKg(String material) {
        double mass = 0;
        for (OreLot lot : lots) if (lot.materialId().equals(material)) mass += lot.massKg();
        return mass;
    }
    public OreInventory plus(OreInventory incoming) {
        if (incoming.lots.isEmpty()) return this;
        if (lots.isEmpty()) return incoming;
        var merged = new LinkedHashMap<String, OreLot>();
        for (var lot : lots) mergeLot(merged, lot);
        for (var lot : incoming.lots) mergeLot(merged, lot);
        return new OreInventory(new ArrayList<>(merged.values()));
    }

    private static void mergeLot(Map<String, OreLot> merged, OreLot lot) {
        String key = lot.materialId() + "\n" + lot.originId();
        var previous = merged.get(key);
        if (previous == null) merged.put(key, lot);
        else {
            double mass = previous.massKg() + lot.massKg();
            merged.put(key, new OreLot(lot.materialId(), lot.originId(), mass,
                    previous.assay().blend(previous.massKg(), lot.assay(), lot.massKg())));
        }
    }
    /** Reconcile assay metadata to authoritative bulk cargo without changing its remaining grade. */
    public OreInventory aligned(Map<String, Double> bulkKg) {
        if (lots.isEmpty()) return this;
        if (lots.size() == 1) {
            OreLot lot = lots.getFirst();
            if (Math.max(0, bulkKg.getOrDefault(lot.materialId(), 0.0)) >= lot.massKg()) return this;
        }
        Map<String, Double> trackedByMaterial = new HashMap<>();
        for (OreLot lot : lots) trackedByMaterial.merge(lot.materialId(), lot.massKg(), Double::sum);
        boolean alreadyAligned = true;
        for (var entry : trackedByMaterial.entrySet())
            if (Math.max(0, bulkKg.getOrDefault(entry.getKey(), 0.0)) < entry.getValue()) {
                alreadyAligned = false;
                break;
            }
        if (alreadyAligned) return this;
        var result = new ArrayList<OreLot>();
        for (var lot : lots) {
            double available = bulkKg.getOrDefault(lot.materialId(), 0.0);
            double tracked = trackedByMaterial.getOrDefault(lot.materialId(), 0.0);
            double ratio = Math.min(1, Math.max(0, available) / tracked);
            addScaledLot(result, lot, ratio);
        }
        return new OreInventory(result);
    }
    public OreInventory adjusted(Map<String, Double> before, Map<String, Double> after) {
        if (lots.isEmpty()) return this;
        var result = this;
        for (var entry : before.entrySet()) {
            double removed = entry.getValue() - after.getOrDefault(entry.getKey(), 0.0);
            if (removed > 0) result = result.remove(entry.getKey(), removed, entry.getValue());
        }
        return result.aligned(after);
    }
    public OreInventory take(String material, double kg, double bulkKg) {
        double trackedKg = massKg(material);
        double excessKg = trackedKg - bulkKg;
        if (!Double.isFinite(kg) || !Double.isFinite(bulkKg) || kg < 0 || bulkKg < 0 || kg > bulkKg + massTolerance(bulkKg)
                || (excessKg > massTolerance(bulkKg)
                && com.spaceconquest.engine.PhysicalUnitRounding.kilograms(excessKg) > 1.0)) throw new IllegalArgumentException("Invalid assayed withdrawal for "
                + material + ": request=" + kg + ", bulk=" + bulkKg + ", tracked=" + trackedKg);
        if (kg == 0 || bulkKg == 0) return empty();
        var result = new ArrayList<OreLot>();
        double ratio = Math.min(1, kg / bulkKg);
        for (var lot : lots) if (lot.materialId().equals(material)) addScaledLot(result, lot, ratio);
        double untracked = Math.max(0, bulkKg - trackedKg) * ratio;
        if (untracked > 0) result.add(new OreLot(material, "reference:" + material, untracked, OreAssay.standard(material)));
        return new OreInventory(result);
    }

    public Transfer transfer(String material, double kg, double bulkKg) {
        double trackedKg = massKg(material);
        double excessKg = trackedKg - bulkKg;
        if (!Double.isFinite(kg) || !Double.isFinite(bulkKg) || kg < 0 || bulkKg < 0
                || kg > bulkKg + massTolerance(bulkKg)
                || (excessKg > massTolerance(bulkKg)
                && com.spaceconquest.engine.PhysicalUnitRounding.kilograms(excessKg) > 1.0))
            throw new IllegalArgumentException("Invalid assayed withdrawal for " + material
                    + ": request=" + kg + ", bulk=" + bulkKg + ", tracked=" + trackedKg);
        if (kg == 0 || bulkKg == 0) return new Transfer(empty(), this);
        double transferredRatio = Math.min(1, kg / bulkKg);
        double remainingRatio = Math.max(0, 1 - kg / bulkKg);
        var transferred = new ArrayList<OreLot>();
        var remaining = new ArrayList<OreLot>();
        boolean found = false;
        for (var lot : lots) {
            if (!lot.materialId().equals(material)) remaining.add(lot);
            else {
                found = true;
                addScaledLot(transferred, lot, transferredRatio);
                addScaledLot(remaining, lot, remainingRatio);
            }
        }
        double untracked = Math.max(0, bulkKg - trackedKg) * transferredRatio;
        if (untracked > 0)
            transferred.add(new OreLot(material, "reference:" + material, untracked, OreAssay.standard(material)));
        return new Transfer(new OreInventory(transferred), found ? new OreInventory(remaining) : this);
    }

    public record Transfer(OreInventory transferred, OreInventory remaining) {}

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
        if (lots.isEmpty() || kg == 0) return this;
        double ratio = bulkKg <= 0 ? 0 : Math.max(0, 1 - kg / bulkKg);
        var result = new ArrayList<OreLot>();
        boolean found = false;
        for (var lot : lots) {
            if (!lot.materialId().equals(material)) result.add(lot);
            else {
                found = true;
                if (ratio > 0) addScaledLot(result, lot, ratio);
            }
        }
        return found ? new OreInventory(result) : this;
    }
    public Map<String, Double> elementsKg(String material, double bulkKg) {
        var result = new TreeMap<String, Double>();
        for (var lot : take(material, bulkKg, bulkKg).lots)
            lot.assay().elementsKg(lot.massKg()).forEach((element, kg) -> result.merge(element, kg, Double::sum));
        return Map.copyOf(result);
    }
    public OreAssay assay(String material, double bulkKg) {
        if (bulkKg <= 0) return OreAssay.standard(material);
        boolean wholeKilogramMasses = bulkKg == Math.rint(bulkKg);
        for (var lot : lots) if (lot.materialId().equals(material)
                && lot.massKg() != Math.rint(lot.massKg())) wholeKilogramMasses = false;
        if (!wholeKilogramMasses) return assayThroughTransfer(material, bulkKg);
        OreAssay combined = null;
        double combinedMass = 0;
        boolean sameComposition = true;
        for (var lot : lots) if (lot.materialId().equals(material)) {
            if (combined == null) {
                combined = lot.assay();
                combinedMass = lot.massKg();
            } else {
                sameComposition &= combined.sameComposition(lot.assay());
                if (!sameComposition) combined = combined.blend(combinedMass, lot.assay(), lot.massKg());
                combinedMass += lot.massKg();
            }
        }
        double excessKg = combinedMass - bulkKg;
        if (excessKg > massTolerance(bulkKg)
                && com.spaceconquest.engine.PhysicalUnitRounding.kilograms(excessKg) > 1.0)
            throw new IllegalArgumentException("Assayed stock exceeds bulk stock for " + material);
        double untrackedMass = Math.max(0, bulkKg - combinedMass);
        if (combined == null) return OreAssay.standard(material);
        if (untrackedMass <= 0) return combined;
        OreAssay standard = OreAssay.standard(material);
        if (sameComposition && combined.sameComposition(standard)) return combined;
        return combined.blend(combinedMass, standard, untrackedMass);
    }

    private OreAssay assayThroughTransfer(String material, double bulkKg) {
        var transferred = take(material, bulkKg, bulkKg).lots();
        if (transferred.isEmpty()) return OreAssay.standard(material);
        if (transferred.size() == 1 || transferred.stream()
                .allMatch(lot -> transferred.getFirst().assay().sameComposition(lot.assay())))
            return transferred.getFirst().assay();
        OreAssay combined = transferred.getFirst().assay();
        double combinedMass = transferred.getFirst().massKg();
        for (int index = 1; index < transferred.size(); index++) {
            OreLot lot = transferred.get(index);
            combined = combined.blend(combinedMass, lot.assay(), lot.massKg());
            combinedMass += lot.massKg();
        }
        return combined;
    }
}
