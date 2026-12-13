package com.spaceconquest.engine;

import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import java.util.ArrayList;
import java.util.Map;

/** Saved belt-local stockpile retaining ore assays and the base's construction material bill. */
public record AsteroidMiningBase(String id, String name, String beltId, String systemId,
                                 String ownerEntityId, double storageCapacityKg,
                                 OreInventory oreInventory, Map<String, Double> fuelInventoryKg,
                                 Map<String, Double> storedMaterialsKg,
                                 Map<String, Double> constructionMaterialSourcesKg) {
    public AsteroidMiningBase(String id, String name, String beltId, String systemId,
                              String ownerEntityId, double storageCapacityKg, OreInventory oreInventory) {
        this(id, name, beltId, systemId, ownerEntityId, storageCapacityKg, oreInventory, Map.of(), Map.of(), Map.of());
    }

    public AsteroidMiningBase(String id, String name, String beltId, String systemId,
                              String ownerEntityId, double storageCapacityKg, OreInventory oreInventory,
                              Map<String, Double> fuelInventoryKg) {
        this(id, name, beltId, systemId, ownerEntityId, storageCapacityKg, oreInventory,
                fuelInventoryKg, Map.of(), Map.of());
    }

    public AsteroidMiningBase(String id, String name, String beltId, String systemId,
                              String ownerEntityId, double storageCapacityKg, OreInventory oreInventory,
                              Map<String, Double> fuelInventoryKg, Map<String, Double> storedMaterialsKg) {
        this(id, name, beltId, systemId, ownerEntityId, storageCapacityKg, oreInventory,
                fuelInventoryKg, storedMaterialsKg, Map.of());
    }

    public AsteroidMiningBase {
        storageCapacityKg = PhysicalUnitRounding.kilograms(storageCapacityKg);
        if (id == null || id.isBlank() || name == null || name.isBlank() || beltId == null || beltId.isBlank()
                || systemId == null || systemId.isBlank() || ownerEntityId == null || ownerEntityId.isBlank()
                || !Double.isFinite(storageCapacityKg) || storageCapacityKg <= 0)
            throw new IllegalArgumentException("Invalid asteroid mining base");
        oreInventory = oreInventory == null ? OreInventory.empty() : oreInventory;
        fuelInventoryKg = clean(PhysicalUnitRounding.kilograms(fuelInventoryKg));
        storedMaterialsKg = clean(PhysicalUnitRounding.kilograms(storedMaterialsKg));
        constructionMaterialSourcesKg = clean(PhysicalUnitRounding.kilograms(constructionMaterialSourcesKg));
        if (storedKg(oreInventory) + storedFuelKg(fuelInventoryKg) + mass(storedMaterialsKg)
                > storageCapacityKg + 1e-6)
            throw new IllegalArgumentException("Asteroid mining base storage exceeds its capacity");
    }

    private static Map<String, Double> clean(Map<String, Double> values) {
        Map<String, Double> result = values == null ? Map.of() : Map.copyOf(values);
        if (result.entrySet().stream().anyMatch(entry -> entry.getKey() == null || entry.getKey().isBlank()
                || entry.getValue() == null || !Double.isFinite(entry.getValue()) || entry.getValue() < 0))
            throw new IllegalArgumentException("Invalid asteroid base material manifest");
        return result;
    }

    public double storedKg() { return storedKg(oreInventory) + storedFuelKg(fuelInventoryKg) + mass(storedMaterialsKg); }
    public double storedFuelKg() { return storedFuelKg(fuelInventoryKg); }
    public double fuelKg(String materialId) { return fuelInventoryKg.getOrDefault(materialId, 0.0); }
    public double remainingCapacityKg() { return Math.max(0, storageCapacityKg - storedKg()); }
    public double materialKg(String materialId) {
        return oreInventory.massKg(materialId) + storedMaterialKg(materialId);
    }
    public double storedMaterialKg(String materialId) { return storedMaterialsKg.getOrDefault(materialId, 0.0); }

    public AsteroidMiningBase add(OreInventory incoming) {
        return copy(oreInventory.plus(incoming), fuelInventoryKg, storedMaterialsKg);
    }

    public AsteroidMiningBase addFuel(Map<String, Double> incoming) {
        var updated = new java.util.HashMap<>(fuelInventoryKg);
        incoming.forEach((material, amount) -> updated.merge(material, amount, Double::sum));
        return copy(oreInventory, updated, storedMaterialsKg);
    }

    public AsteroidMiningBase removeFuel(Map<String, Double> outgoing) {
        var updated = new java.util.HashMap<>(fuelInventoryKg);
        outgoing.forEach((material, amount) -> {
            double remaining = updated.getOrDefault(material, 0.0) - amount;
            if (remaining <= 1e-9) updated.remove(material); else updated.put(material, remaining);
        });
        return copy(oreInventory, updated, storedMaterialsKg);
    }

    public AsteroidMiningBase addStoredMaterials(Map<String, Double> incoming) {
        var updated = new java.util.HashMap<>(storedMaterialsKg);
        incoming.forEach((material, amount) -> updated.merge(material, amount, Double::sum));
        return copy(oreInventory, fuelInventoryKg, updated);
    }

    public AsteroidMiningBase withStoredMaterials(Map<String, Double> materialsKg) {
        return copy(oreInventory, fuelInventoryKg, materialsKg == null ? Map.of() : materialsKg);
    }

    public AsteroidMiningBase removeStoredMaterial(String materialId, double quantityKg) {
        double available = storedMaterialKg(materialId);
        if (materialId == null || materialId.isBlank() || !Double.isFinite(quantityKg)
                || quantityKg <= 0 || quantityKg > available + 1e-6)
            throw new IllegalArgumentException("Invalid stored material withdrawal");
        var updated = new java.util.HashMap<>(storedMaterialsKg);
        double remaining = Math.max(0, available - quantityKg);
        if (remaining <= 1e-6) updated.remove(materialId); else updated.put(materialId, remaining);
        return copy(oreInventory, fuelInventoryKg, updated);
    }

    public AsteroidMiningBase remove(String materialId, double quantityKg) {
        double available = materialKg(materialId);
        if (!Double.isFinite(quantityKg) || quantityKg <= 0 || quantityKg > available + 1e-6)
            throw new IllegalArgumentException("Invalid base withdrawal");
        var remaining = new ArrayList<OreLot>();
        double ratio = Math.max(0, 1 - quantityKg / available);
        for (var lot : oreInventory.lots()) {
            if (!materialId.equals(lot.materialId())) remaining.add(lot);
            else if (ratio > 0) remaining.add(lot.scale(ratio));
        }
        var remainingMaterials = new java.util.HashMap<>(storedMaterialsKg);
        double materialMass = storedMaterialKg(materialId) * ratio;
        if (materialMass <= 1e-6) remainingMaterials.remove(materialId);
        else remainingMaterials.put(materialId, materialMass);
        return copy(new OreInventory(remaining), fuelInventoryKg, remainingMaterials);
    }

    public AsteroidMiningBase withConstructionMaterialSources(Map<String, Double> materialsKg) {
        return new AsteroidMiningBase(id, name, beltId, systemId, ownerEntityId, storageCapacityKg,
                oreInventory, fuelInventoryKg, storedMaterialsKg, materialsKg);
    }

    private AsteroidMiningBase copy(OreInventory ore, Map<String, Double> fuel, Map<String, Double> stored) {
        return new AsteroidMiningBase(id, name, beltId, systemId, ownerEntityId, storageCapacityKg,
                ore, fuel, stored, constructionMaterialSourcesKg);
    }

    private static double storedKg(OreInventory inventory) {
        return inventory.lots().stream().mapToDouble(OreLot::massKg).sum();
    }

    private static double storedFuelKg(Map<String, Double> inventory) {
        return inventory.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private static double mass(Map<String, Double> inventory) {
        return inventory.values().stream().mapToDouble(Double::doubleValue).sum();
    }
}
