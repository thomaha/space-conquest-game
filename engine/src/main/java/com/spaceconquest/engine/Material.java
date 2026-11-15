package com.spaceconquest.engine;

import java.util.Map;

public record Material(
    String id,
    String name,
    String description,
    boolean foundInNature,
    Map<String, Double> composition,
    // Catalog mass per volume unit; current solid-metal values are expressed in kg/L.
    double weightPerUnit,
    double strength,
    int complexity,
    com.spaceconquest.engine.industry.EquipmentCapability equipment,
    java.util.List<com.spaceconquest.engine.industry.OreAssay> depositAssays,
    String gradeFamily,
    int grade,
    String vaporProductMaterialId,
    Double cargoDeteriorationGraceHours,
    Double cargoDeteriorationDailyLossFraction,
    Double cargoStorageLoadFactor,
    String physicalState,
    Map<String, Double> hydrocarbonFamilyVolumePercent,
    Map<Double, Double> distillationVolumePercentByBoilingPointC,
    Map<Double, Map<String, Double>> distillationElementMassPercentByBoilingPointC,
    Map<Double, Map<String, Double>> distillationFamilyVolumePercentByBoilingPointC,
    boolean armorEligible,
    boolean defaultArmorPlating,
    String armorBaseMaterialId,
    double structuralIntegrity
) {
    public Material {
        composition = Map.copyOf(composition);
        depositAssays = depositAssays == null ? java.util.List.of() : java.util.List.copyOf(depositAssays);
        hydrocarbonFamilyVolumePercent = com.spaceconquest.engine.industry.OreAssay
                .validateHydrocarbonFamilies(hydrocarbonFamilyVolumePercent);
        distillationVolumePercentByBoilingPointC = com.spaceconquest.engine.industry.OreAssay
                .validateDistillationCurve(distillationVolumePercentByBoilingPointC);
        distillationElementMassPercentByBoilingPointC = com.spaceconquest.engine.industry.OreAssay
                .validateDistillationElementCurve(distillationElementMassPercentByBoilingPointC, composition,
                        distillationVolumePercentByBoilingPointC);
        distillationFamilyVolumePercentByBoilingPointC = com.spaceconquest.engine.industry.OreAssay
                .validateDistillationFamilyCurve(distillationFamilyVolumePercentByBoilingPointC,
                        hydrocarbonFamilyVolumePercent, distillationVolumePercentByBoilingPointC);
        physicalState = physicalState == null || physicalState.isBlank() ? "UNSPECIFIED"
                : physicalState.trim().toUpperCase(java.util.Locale.ROOT);
        if (!java.util.Set.of("UNSPECIFIED", "SOLID", "LIQUID", "GAS", "PLASMA").contains(physicalState))
            throw new IllegalArgumentException("Invalid material physical state: " + physicalState);
        if (grade < 0 || grade > 0 && (gradeFamily == null || gradeFamily.isBlank()))
            throw new IllegalArgumentException("A positive material grade requires a grade family");
        if ((cargoDeteriorationGraceHours != null && (!Double.isFinite(cargoDeteriorationGraceHours)
                || cargoDeteriorationGraceHours < 0))
                || (cargoDeteriorationDailyLossFraction != null && (!Double.isFinite(cargoDeteriorationDailyLossFraction)
                || cargoDeteriorationDailyLossFraction < 0 || cargoDeteriorationDailyLossFraction >= 1))
                || (cargoStorageLoadFactor != null && (!Double.isFinite(cargoStorageLoadFactor)
                || cargoStorageLoadFactor <= 0)))
            throw new IllegalArgumentException("Invalid material cargo storage properties");
        if ((cargoDeteriorationGraceHours == null) != (cargoDeteriorationDailyLossFraction == null))
            throw new IllegalArgumentException("Cargo deterioration grace and loss rate must be specified together");
        if (!Double.isFinite(structuralIntegrity) || structuralIntegrity < 0)
            throw new IllegalArgumentException("Invalid structural integrity");
        if (armorEligible != (armorBaseMaterialId != null && !armorBaseMaterialId.isBlank()))
            throw new IllegalArgumentException("Armor-eligible products must define their base material");
        if (armorEligible && (grade < 1 || gradeFamily == null || gradeFamily.isBlank()))
            throw new IllegalArgumentException("Armor-eligible products must have a positive grade family");
        if (defaultArmorPlating && (!armorEligible || grade != 1))
            throw new IllegalArgumentException("Default armor plating must be an armor-eligible grade-one product");
    }

    public Material(String id, String name, String description, boolean foundInNature, Map<String, Double> composition,
                    double weightPerUnit, double strength, int complexity,
                    com.spaceconquest.engine.industry.EquipmentCapability equipment,
                    java.util.List<com.spaceconquest.engine.industry.OreAssay> depositAssays,
                    String gradeFamily, int grade, String vaporProductMaterialId,
                    Double cargoDeteriorationGraceHours, Double cargoDeteriorationDailyLossFraction,
                    Double cargoStorageLoadFactor, String physicalState,
                    Map<String, Double> hydrocarbonFamilyVolumePercent,
                    Map<Double, Double> distillationVolumePercentByBoilingPointC,
                    Map<Double, Map<String, Double>> distillationElementMassPercentByBoilingPointC,
                    Map<Double, Map<String, Double>> distillationFamilyVolumePercentByBoilingPointC) {
        this(id, name, description, foundInNature, composition, weightPerUnit, strength, complexity,
                equipment, depositAssays, gradeFamily, grade, vaporProductMaterialId,
                cargoDeteriorationGraceHours, cargoDeteriorationDailyLossFraction, cargoStorageLoadFactor,
                physicalState, hydrocarbonFamilyVolumePercent, distillationVolumePercentByBoilingPointC,
                distillationElementMassPercentByBoilingPointC, distillationFamilyVolumePercentByBoilingPointC,
                false, false, null, 0);
    }
    public Material(String id, String name, String description, boolean foundInNature, Map<String, Double> composition,
                    double weightPerUnit, double strength, int complexity,
                    com.spaceconquest.engine.industry.EquipmentCapability equipment) {
        this(id, name, description, foundInNature, composition, weightPerUnit, strength, complexity,
                equipment, null, null, 0, null, null, null, null, null, null, null, null, null);
    }
    public Material(String id, String name, String description, boolean foundInNature, Map<String, Double> composition,
                    double weightPerUnit, double strength, int complexity,
                    com.spaceconquest.engine.industry.EquipmentCapability equipment,
                    java.util.List<com.spaceconquest.engine.industry.OreAssay> depositAssays) {
        this(id, name, description, foundInNature, composition, weightPerUnit, strength, complexity,
                equipment, depositAssays, null, 0, null, null, null, null, null, null, null, null, null);
    }
    public Material(String id, String name, String description, boolean foundInNature, Map<String, Double> composition,
                    double weightPerUnit, double strength, int complexity) {
        this(id, name, description, foundInNature, composition, weightPerUnit, strength, complexity,
                null, null, null, 0, null, null, null, null, null, null, null, null, null);
    }
    public Material(String id, String name, String description, boolean foundInNature, Map<String, Double> composition,
                    double weightPerUnit, double strength, int complexity,
                    com.spaceconquest.engine.industry.EquipmentCapability equipment,
                    java.util.List<com.spaceconquest.engine.industry.OreAssay> depositAssays,
                    String gradeFamily, int grade) {
        this(id, name, description, foundInNature, composition, weightPerUnit, strength, complexity,
                equipment, depositAssays, gradeFamily, grade, null, null, null, null, null, null, null, null, null);
    }

    public Material(String id, String name, String description, boolean foundInNature, Map<String, Double> composition,
                    double weightPerUnit, double strength, int complexity,
                    com.spaceconquest.engine.industry.EquipmentCapability equipment,
                    java.util.List<com.spaceconquest.engine.industry.OreAssay> depositAssays,
                    String gradeFamily, int grade, String vaporProductMaterialId,
                    Double cargoDeteriorationGraceHours, Double cargoDeteriorationDailyLossFraction,
                    Double cargoStorageLoadFactor) {
        this(id, name, description, foundInNature, composition, weightPerUnit, strength, complexity, equipment,
                depositAssays, gradeFamily, grade, vaporProductMaterialId, cargoDeteriorationGraceHours,
                cargoDeteriorationDailyLossFraction, cargoStorageLoadFactor, null, null, null, null, null);
    }

    public Material(String id, String name, String description, boolean foundInNature, Map<String, Double> composition,
                    double weightPerUnit, double strength, int complexity,
                    com.spaceconquest.engine.industry.EquipmentCapability equipment,
                    java.util.List<com.spaceconquest.engine.industry.OreAssay> depositAssays,
                    String gradeFamily, int grade, String vaporProductMaterialId,
                    Double cargoDeteriorationGraceHours, Double cargoDeteriorationDailyLossFraction,
                    Double cargoStorageLoadFactor, String physicalState) {
        this(id, name, description, foundInNature, composition, weightPerUnit, strength, complexity, equipment,
                depositAssays, gradeFamily, grade, vaporProductMaterialId, cargoDeteriorationGraceHours,
                cargoDeteriorationDailyLossFraction, cargoStorageLoadFactor, physicalState, null, null, null, null);
    }

    public Material(String id, String name, String description, boolean foundInNature, Map<String, Double> composition,
                    double weightPerUnit, double strength, int complexity,
                    com.spaceconquest.engine.industry.EquipmentCapability equipment,
                    java.util.List<com.spaceconquest.engine.industry.OreAssay> depositAssays,
                    String gradeFamily, int grade, String vaporProductMaterialId,
                    Double cargoDeteriorationGraceHours, Double cargoDeteriorationDailyLossFraction,
                    Double cargoStorageLoadFactor, String physicalState,
                    Map<String, Double> hydrocarbonFamilyVolumePercent) {
        this(id, name, description, foundInNature, composition, weightPerUnit, strength, complexity,
                equipment, depositAssays, gradeFamily, grade, vaporProductMaterialId, cargoDeteriorationGraceHours,
                cargoDeteriorationDailyLossFraction, cargoStorageLoadFactor, physicalState,
                hydrocarbonFamilyVolumePercent, null, null, null);
    }

    public Material(String id, String name, String description, boolean foundInNature, Map<String, Double> composition,
                    double weightPerUnit, double strength, int complexity,
                    com.spaceconquest.engine.industry.EquipmentCapability equipment,
                    java.util.List<com.spaceconquest.engine.industry.OreAssay> depositAssays,
                    String gradeFamily, int grade, String vaporProductMaterialId,
                    Double cargoDeteriorationGraceHours, Double cargoDeteriorationDailyLossFraction,
                    Double cargoStorageLoadFactor, String physicalState,
                    Map<String, Double> hydrocarbonFamilyVolumePercent,
                    Map<Double, Double> distillationVolumePercentByBoilingPointC) {
        this(id, name, description, foundInNature, composition, weightPerUnit, strength, complexity,
                equipment, depositAssays, gradeFamily, grade, vaporProductMaterialId, cargoDeteriorationGraceHours,
                cargoDeteriorationDailyLossFraction, cargoStorageLoadFactor, physicalState,
                hydrocarbonFamilyVolumePercent, distillationVolumePercentByBoilingPointC, null, null);
    }

    public Material(String id, String name, String description, boolean foundInNature, Map<String, Double> composition,
                    double weightPerUnit, double strength, int complexity,
                    com.spaceconquest.engine.industry.EquipmentCapability equipment,
                    java.util.List<com.spaceconquest.engine.industry.OreAssay> depositAssays,
                    String gradeFamily, int grade, String vaporProductMaterialId,
                    Double cargoDeteriorationGraceHours, Double cargoDeteriorationDailyLossFraction,
                    Double cargoStorageLoadFactor, String physicalState,
                    Map<String, Double> hydrocarbonFamilyVolumePercent,
                    Map<Double, Double> distillationVolumePercentByBoilingPointC,
                    Map<Double, Map<String, Double>> distillationElementMassPercentByBoilingPointC) {
        this(id, name, description, foundInNature, composition, weightPerUnit, strength, complexity, equipment,
                depositAssays, gradeFamily, grade, vaporProductMaterialId, cargoDeteriorationGraceHours,
                cargoDeteriorationDailyLossFraction, cargoStorageLoadFactor, physicalState,
                hydrocarbonFamilyVolumePercent, distillationVolumePercentByBoilingPointC,
                distillationElementMassPercentByBoilingPointC, null);
    }

    public boolean isGas() { return "GAS".equals(physicalState); }
}
