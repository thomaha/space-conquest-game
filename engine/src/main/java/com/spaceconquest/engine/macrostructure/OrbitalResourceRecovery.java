package com.spaceconquest.engine.macrostructure;

import java.util.Map;

/** Application-defined water, nutrient and respiration-gas recovery for an orbital life-support module. */
public record OrbitalResourceRecovery(
        String wastewaterMaterialId,
        String recoveredWaterMaterialId,
        String wastewaterResidueMaterialId,
        double wastewaterCapacityKgPerDay,
        double waterRecoveryFraction,
        Map<String, Double> organicInputsKgPerFarmBatch,
        Map<String, Double> recoveredNutrientsKgPerFarmBatch,
        String organicResidueMaterialId,
        double organicResidueCapacityKgPerDay,
        double respirationGasCaptureCapacityKgPerDay
) {
    public OrbitalResourceRecovery {
        organicInputsKgPerFarmBatch = organicInputsKgPerFarmBatch == null
                ? Map.of() : Map.copyOf(organicInputsKgPerFarmBatch);
        recoveredNutrientsKgPerFarmBatch = recoveredNutrientsKgPerFarmBatch == null
                ? Map.of() : Map.copyOf(recoveredNutrientsKgPerFarmBatch);
        if (blank(wastewaterMaterialId) || blank(recoveredWaterMaterialId) || blank(wastewaterResidueMaterialId)
                || !positive(wastewaterCapacityKgPerDay) || !fraction(waterRecoveryFraction)
                || waterRecoveryFraction <= 0 || !positive(organicResidueCapacityKgPerDay)
                || blank(organicResidueMaterialId) || organicInputsKgPerFarmBatch.isEmpty()
                || recoveredNutrientsKgPerFarmBatch.isEmpty()
                || !validMasses(organicInputsKgPerFarmBatch) || !validMasses(recoveredNutrientsKgPerFarmBatch)
                || !Double.isFinite(respirationGasCaptureCapacityKgPerDay) || respirationGasCaptureCapacityKgPerDay < 0
                || recoveredNutrientsKgPerFarmBatch.values().stream().mapToDouble(Double::doubleValue).sum()
                >= organicInputsKgPerFarmBatch.values().stream().mapToDouble(Double::doubleValue).sum())
            throw new IllegalArgumentException("Invalid orbital resource-recovery capability");
    }

    public OrbitalResourceRecovery(String wastewaterMaterialId, String recoveredWaterMaterialId,
                                   String wastewaterResidueMaterialId, double wastewaterCapacityKgPerDay,
                                   double waterRecoveryFraction, Map<String, Double> organicInputsKgPerFarmBatch,
                                   Map<String, Double> recoveredNutrientsKgPerFarmBatch,
                                   String organicResidueMaterialId, double organicResidueCapacityKgPerDay) {
        this(wastewaterMaterialId, recoveredWaterMaterialId, wastewaterResidueMaterialId,
                wastewaterCapacityKgPerDay, waterRecoveryFraction, organicInputsKgPerFarmBatch,
                recoveredNutrientsKgPerFarmBatch, organicResidueMaterialId, organicResidueCapacityKgPerDay, 0);
    }

    private static boolean validMasses(Map<String, Double> values) {
        return values.entrySet().stream().allMatch(entry -> !blank(entry.getKey())
                && entry.getValue() != null && positive(entry.getValue()));
    }

    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static boolean positive(double value) { return Double.isFinite(value) && value > 0; }
    private static boolean fraction(double value) { return Double.isFinite(value) && value >= 0 && value <= 1; }
}
