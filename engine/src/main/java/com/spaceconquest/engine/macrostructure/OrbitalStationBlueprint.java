package com.spaceconquest.engine.macrostructure;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Application-defined starting layout and durability for an orbital station. */
public record OrbitalStationBlueprint(
        String name,
        List<StationModule> modules,
        Map<String, Double> constructionMaterialsKgPerSlot,
        double armorKgPerSlot,
        double constructionWorkDays,
        double shieldHealth,
        double hullHealth,
        Map<Integer, Integer> maximumFrameSlotsByTechnologyLevel,
        Map<Double, Integer> maximumFrameSlotsByStructuralIntegrity,
        String defaultStructuralMaterialId,
        double structuralMaterialKgPerSlot,
        Map<Integer, Double> maximumArmorThicknessCmByTechnologyLevel,
        double armorWorkDaysPerKg
) {
    public OrbitalStationBlueprint {
        modules = modules == null ? List.of() : List.copyOf(modules);
        constructionMaterialsKgPerSlot = constructionMaterialsKgPerSlot == null
                ? Map.of() : Map.copyOf(constructionMaterialsKgPerSlot);
        maximumFrameSlotsByTechnologyLevel = maximumFrameSlotsByTechnologyLevel == null
                ? Map.of() : Map.copyOf(maximumFrameSlotsByTechnologyLevel);
        maximumFrameSlotsByStructuralIntegrity = maximumFrameSlotsByStructuralIntegrity == null
                ? Map.of() : Map.copyOf(maximumFrameSlotsByStructuralIntegrity);
        maximumArmorThicknessCmByTechnologyLevel = maximumArmorThicknessCmByTechnologyLevel == null
                ? Map.of(1, 10.0) : Map.copyOf(maximumArmorThicknessCmByTechnologyLevel);
        if (name == null || name.isBlank() || modules.isEmpty()
                || modules.stream().anyMatch(module -> module == null || module.type() == null
                || module.type().isBlank() || module.slotSize() < 1 || !Double.isFinite(module.dryMassKg())
                || module.dryMassKg() <= 0)
                || constructionMaterialsKgPerSlot.isEmpty()
                || constructionMaterialsKgPerSlot.values().stream().anyMatch(kg -> kg == null
                || !Double.isFinite(kg) || kg <= 0)
                || !Double.isFinite(armorKgPerSlot) || armorKgPerSlot < 0
                || !Double.isFinite(constructionWorkDays) || constructionWorkDays <= 0
                || !Double.isFinite(shieldHealth) || shieldHealth < 0
                || !Double.isFinite(hullHealth) || hullHealth <= 0
                || maximumFrameSlotsByTechnologyLevel.isEmpty()
                || maximumFrameSlotsByStructuralIntegrity.isEmpty()
                || (defaultStructuralMaterialId == null || defaultStructuralMaterialId.isBlank())
                != (structuralMaterialKgPerSlot == 0)
                || !Double.isFinite(structuralMaterialKgPerSlot) || structuralMaterialKgPerSlot < 0)
            throw new IllegalArgumentException("Invalid orbital station blueprint");
        if (!Double.isFinite(armorWorkDaysPerKg) || armorWorkDaysPerKg < 0
                || maximumArmorThicknessCmByTechnologyLevel.isEmpty())
            throw new IllegalArgumentException("Invalid armor construction policy");
        int occupied = modules.stream().mapToInt(StationModule::slotSize).sum();
        var limits = new TreeMap<>(maximumFrameSlotsByTechnologyLevel);
        for (int level = 1; level <= limits.size(); level++) {
            Integer limit = limits.get(level);
            if (limit == null || limit < occupied || level > 1 && limit < limits.get(level - 1))
                throw new IllegalArgumentException("Invalid station frame maximum progression");
        }
        var armorLimits = new TreeMap<>(maximumArmorThicknessCmByTechnologyLevel);
        double previousArmorLimit = 0;
        for (int level = 1; level <= armorLimits.size(); level++) {
            Double limit = armorLimits.get(level);
            if (limit == null || !Double.isFinite(limit) || limit <= 0 || limit < previousArmorLimit)
                throw new IllegalArgumentException("Invalid armor thickness progression");
            previousArmorLimit = limit;
        }
        var integrityLimits = new TreeMap<>(maximumFrameSlotsByStructuralIntegrity);
        int previousIntegrityLimit = 0;
        for (var entry : integrityLimits.entrySet()) {
            if (!Double.isFinite(entry.getKey()) || entry.getKey() <= 0 || entry.getValue() < occupied
                    || entry.getValue() < previousIntegrityLimit)
                throw new IllegalArgumentException("Invalid station material integrity progression");
            previousIntegrityLimit = entry.getValue();
        }
    }

    public OrbitalStationBlueprint(String name, List<StationModule> modules,
                                   Map<String, Double> constructionMaterialsKgPerSlot,
                                   double armorKgPerSlot, double constructionWorkDays,
                                   double shieldHealth, double hullHealth) {
        this(name, modules, constructionMaterialsKgPerSlot, armorKgPerSlot,
                constructionWorkDays, shieldHealth, hullHealth, Map.of(1, Integer.MAX_VALUE),
                Map.of(1_000_000.0, Integer.MAX_VALUE), null, 0, Map.of(1, 10.0), 0);
    }

    public OrbitalStationBlueprint(String name, List<StationModule> modules,
                                   Map<String, Double> constructionMaterialsKgPerSlot,
                                   double armorKgPerSlot, double constructionWorkDays,
                                   double shieldHealth, double hullHealth,
                                   Map<Integer, Integer> maximumFrameSlotsByTechnologyLevel) {
        this(name, modules, constructionMaterialsKgPerSlot, armorKgPerSlot, constructionWorkDays,
                shieldHealth, hullHealth, maximumFrameSlotsByTechnologyLevel,
                Map.of(1_000_000.0, Integer.MAX_VALUE), null, 0, Map.of(1, 10.0), 0);
    }

    public OrbitalStationBlueprint(String name, List<StationModule> modules,
            Map<String, Double> constructionMaterialsKgPerSlot, double armorKgPerSlot,
            double constructionWorkDays, double shieldHealth, double hullHealth,
            Map<Integer, Integer> maximumFrameSlotsByTechnologyLevel,
            Map<Double, Integer> maximumFrameSlotsByStructuralIntegrity,
            String defaultStructuralMaterialId, double structuralMaterialKgPerSlot) {
        this(name, modules, constructionMaterialsKgPerSlot, armorKgPerSlot, constructionWorkDays,
                shieldHealth, hullHealth, maximumFrameSlotsByTechnologyLevel,
                maximumFrameSlotsByStructuralIntegrity, defaultStructuralMaterialId,
                structuralMaterialKgPerSlot, Map.of(1, 10.0), 0);
    }

    public int maximumFrameSlots(int technologyLevel) {
        return maximumFrameSlotsByTechnologyLevel.getOrDefault(technologyLevel, 0);
    }

    public double maximumArmorThicknessCm(int technologyLevel) {
        return maximumArmorThicknessCmByTechnologyLevel.getOrDefault(technologyLevel, 0.0);
    }

    public double armorMassKg(int slots, double thicknessCm) {
        return armorMassKg(slots, thicknessCm, "steel");
    }

    public double armorMassKg(int slots, double thicknessCm, String armorMaterialId) {
        return Math.max(0, slots) * Math.max(0, thicknessCm) * armorKgPerSlot / 5.0
                * com.spaceconquest.engine.ArmorRating.densityRatio(armorMaterialId);
    }

    public Map<String, Double> frameAndArmorMaterialsKg(int slots, String structuralMaterialId,
            String armorMaterialId, double armorThicknessCm) {
        var materials = new java.util.HashMap<String, Double>();
        constructionMaterialsKgPerSlot.forEach((material, kg) -> materials.put(material, kg * slots));
        if (structuralMaterialKgPerSlot > 0 && structuralMaterialId != null && !structuralMaterialId.isBlank())
            materials.merge(structuralMaterialId, structuralMaterialKgPerSlot * slots, Double::sum);
        double armorMass = armorMassKg(slots, armorThicknessCm, armorMaterialId);
        if (armorMass > 0) materials.merge(armorMaterialId, armorMass, Double::sum);
        return Map.copyOf(materials);
    }

    public double constructionWorkDays(int slots, double thicknessCm, String armorMaterialId) {
        return constructionWorkDays + armorMassKg(slots, thicknessCm, armorMaterialId) * armorWorkDaysPerKg;
    }

    public double constructionWorkDays(int slots, double thicknessCm) {
        return constructionWorkDays(slots, thicknessCm, "steel");
    }

    public int maximumFrameSlotsForStructuralIntegrity(double structuralIntegrity) {
        return maximumFrameSlotsByStructuralIntegrity.entrySet().stream()
                .filter(entry -> structuralIntegrity >= entry.getKey())
                .mapToInt(Map.Entry::getValue).max().orElse(0);
    }

    public int occupiedSlots() {
        return modules.stream().mapToInt(StationModule::slotSize).sum();
    }
}
