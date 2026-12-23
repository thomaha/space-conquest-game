package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;

/** Shared material replacement and stock consumption for any constructed asset. */
public final class ConstructionMaterialMaintenance {
    private static final ConstructionMaterialMaintenanceConfiguration CONFIG = loadConfiguration();
    private static final double STRUCTURAL_ANNUAL_REPLACEMENT_FRACTION = CONFIG.structuralAnnualReplacementFraction();
    private static final double EQUIPMENT_ANNUAL_REPLACEMENT_FRACTION = CONFIG.annualReplacementFraction();

    private ConstructionMaterialMaintenance() {}

    private static ConstructionMaterialMaintenanceConfiguration loadConfiguration() {
        try {
            return DataModelLoader.loadConstructionMaterialMaintenanceConfiguration();
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public static double annualReplacementFraction() {
        return CONFIG.annualReplacementFraction();
    }

    public static double structuralAnnualReplacementFraction() {
        return STRUCTURAL_ANNUAL_REPLACEMENT_FRACTION;
    }

    public static double equipmentAnnualReplacementFraction() {
        return EQUIPMENT_ANNUAL_REPLACEMENT_FRACTION;
    }

    public static double residentialHousingAnnualReplacementFraction() {
        return CONFIG.residentialHousingAnnualReplacementFraction();
    }

    public static double daysPerYear() {
        return CONFIG.daysPerYear();
    }

    /** Applies the unfunded share of today's annual replacement installment as gradual asset wear. */
    public static double conditionAfterDailyCoverage(double condition, double coverage) {
        double safeCondition = Double.isFinite(condition) ? Math.clamp(condition, 0.0, 1.0) : 1.0;
        double safeCoverage = Double.isFinite(coverage) ? Math.clamp(coverage, 0.0, 1.0) : 1.0;
        double dailyWear = (1.0 - safeCoverage) * EQUIPMENT_ANNUAL_REPLACEMENT_FRACTION
                / CONFIG.daysPerYear();
        return Math.max(0.0, safeCondition - dailyWear);
    }

    public static Map<String, Double> dailyReplacementRequirements(Map<String, Double> constructionMaterialsKg) {
        return dailyReplacementRequirements(constructionMaterialsKg, CONFIG.annualReplacementFraction());
    }

    public static Map<String, Double> dailyStructuralReplacementRequirements(Map<String, Double> constructionMaterialsKg) {
        return dailyReplacementRequirements(constructionMaterialsKg, STRUCTURAL_ANNUAL_REPLACEMENT_FRACTION);
    }

    public static Map<String, Double> dailyEquipmentReplacementRequirements(Map<String, Double> equipmentKg) {
        return dailyReplacementRequirements(equipmentKg, EQUIPMENT_ANNUAL_REPLACEMENT_FRACTION);
    }

    public static Map<String, Double> dailyHousingReplacementRequirements(Map<String, Double> constructionMaterialsKg) {
        return dailyReplacementRequirements(constructionMaterialsKg,
                CONFIG.residentialHousingAnnualReplacementFraction());
    }

    private static Map<String, Double> dailyReplacementRequirements(Map<String, Double> constructionMaterialsKg,
                                                                     double annualFraction) {
        if (constructionMaterialsKg == null || constructionMaterialsKg.isEmpty()) return Map.of();
        var daily = new HashMap<String, Double>();
        constructionMaterialsKg.forEach((material, kg) -> {
            if (kg != null && Double.isFinite(kg) && kg > 0)
                daily.put(material, kg * annualFraction / CONFIG.daysPerYear());
        });
        daily.values().removeIf(value -> value <= 0);
        return Map.copyOf(daily);
    }

    public static Map<String, Double> consumeAvailable(Map<String, Double> storedMaterialsKg,
                                                       Map<String, Double> requirementsKg) {
        var remaining = new HashMap<String, Double>();
        if (storedMaterialsKg != null) remaining.putAll(storedMaterialsKg);
        if (requirementsKg != null) requirementsKg.forEach((material, requiredKg) -> {
            if (material == null || material.isBlank() || requiredKg == null
                    || !Double.isFinite(requiredKg) || requiredKg <= 0) return;
            double availableKg = remaining.getOrDefault(material, 0.0);
            double consumedKg = Math.min(availableKg, requiredKg);
            double balanceKg = availableKg - consumedKg;
            if (balanceKg <= 1e-9) remaining.remove(material);
            else remaining.put(material, balanceKg);
        });
        return Map.copyOf(remaining);
    }
}
