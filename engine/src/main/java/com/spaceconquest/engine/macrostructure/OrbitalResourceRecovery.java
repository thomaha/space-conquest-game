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
        double respirationGasCaptureCapacityKgPerDay,
        double respirationOxygenRecoveryFraction,
        String respirationMethaneMaterialId,
        Map<String, Double> cabinAtmosphereFillKgPerResident,
        double cabinAtmosphereMinimumFraction,
        Map<String, Double> cabinAtmosphereLeakageKgPerThousandResidentsPerDay
) {
    public OrbitalResourceRecovery {
        organicInputsKgPerFarmBatch = organicInputsKgPerFarmBatch == null
                ? Map.of() : Map.copyOf(organicInputsKgPerFarmBatch);
        recoveredNutrientsKgPerFarmBatch = recoveredNutrientsKgPerFarmBatch == null
                ? Map.of() : Map.copyOf(recoveredNutrientsKgPerFarmBatch);
        respirationMethaneMaterialId = respirationMethaneMaterialId == null ? "" : respirationMethaneMaterialId.trim();
        cabinAtmosphereFillKgPerResident = cabinAtmosphereFillKgPerResident == null
                ? Map.of() : Map.copyOf(cabinAtmosphereFillKgPerResident);
        cabinAtmosphereLeakageKgPerThousandResidentsPerDay = cabinAtmosphereLeakageKgPerThousandResidentsPerDay == null
                ? Map.of() : Map.copyOf(cabinAtmosphereLeakageKgPerThousandResidentsPerDay);
        boolean waterRecovery = !blank(wastewaterMaterialId) || !blank(recoveredWaterMaterialId)
                || !blank(wastewaterResidueMaterialId) || wastewaterCapacityKgPerDay > 0 || waterRecoveryFraction > 0;
        boolean organicRecovery = !blank(organicResidueMaterialId) || organicResidueCapacityKgPerDay > 0
                || !organicInputsKgPerFarmBatch.isEmpty() || !recoveredNutrientsKgPerFarmBatch.isEmpty();
        if (waterRecovery && (blank(wastewaterMaterialId) || blank(recoveredWaterMaterialId)
                || blank(wastewaterResidueMaterialId) || !positive(wastewaterCapacityKgPerDay)
                || !fraction(waterRecoveryFraction) || waterRecoveryFraction <= 0)
                || organicRecovery && (!positive(organicResidueCapacityKgPerDay)
                || blank(organicResidueMaterialId) || organicInputsKgPerFarmBatch.isEmpty()
                || recoveredNutrientsKgPerFarmBatch.isEmpty()
                || !validMasses(organicInputsKgPerFarmBatch) || !validMasses(recoveredNutrientsKgPerFarmBatch))
                || !Double.isFinite(respirationGasCaptureCapacityKgPerDay) || respirationGasCaptureCapacityKgPerDay < 0
                || !fraction(respirationOxygenRecoveryFraction)
                || respirationOxygenRecoveryFraction > 0 && blank(respirationMethaneMaterialId)
                || !validMasses(cabinAtmosphereFillKgPerResident)
                || !fraction(cabinAtmosphereMinimumFraction)
                || cabinAtmosphereFillKgPerResident.isEmpty() != (cabinAtmosphereMinimumFraction == 0)
                || !validMasses(cabinAtmosphereLeakageKgPerThousandResidentsPerDay)
                || !waterRecovery && !organicRecovery && respirationGasCaptureCapacityKgPerDay <= 0
                && respirationOxygenRecoveryFraction <= 0
                || recoveredNutrientsKgPerFarmBatch.values().stream().mapToDouble(Double::doubleValue).sum()
                >= organicInputsKgPerFarmBatch.values().stream().mapToDouble(Double::doubleValue).sum()
                && organicRecovery)
            throw new IllegalArgumentException("Invalid orbital resource-recovery capability");
    }

    public OrbitalResourceRecovery(String wastewaterMaterialId, String recoveredWaterMaterialId,
                                   String wastewaterResidueMaterialId, double wastewaterCapacityKgPerDay,
                                   double waterRecoveryFraction, Map<String, Double> organicInputsKgPerFarmBatch,
                                   Map<String, Double> recoveredNutrientsKgPerFarmBatch,
                                   String organicResidueMaterialId, double organicResidueCapacityKgPerDay,
                                   double respirationGasCaptureCapacityKgPerDay) {
        this(wastewaterMaterialId, recoveredWaterMaterialId, wastewaterResidueMaterialId,
                wastewaterCapacityKgPerDay, waterRecoveryFraction, organicInputsKgPerFarmBatch,
                recoveredNutrientsKgPerFarmBatch, organicResidueMaterialId, organicResidueCapacityKgPerDay,
                respirationGasCaptureCapacityKgPerDay, 0, "", Map.of(), 0, Map.of());
    }

    public OrbitalResourceRecovery(String wastewaterMaterialId, String recoveredWaterMaterialId,
                                   String wastewaterResidueMaterialId, double wastewaterCapacityKgPerDay,
                                   double waterRecoveryFraction, Map<String, Double> organicInputsKgPerFarmBatch,
                                   Map<String, Double> recoveredNutrientsKgPerFarmBatch,
                                   String organicResidueMaterialId, double organicResidueCapacityKgPerDay,
                                   double respirationGasCaptureCapacityKgPerDay,
                                   double respirationOxygenRecoveryFraction) {
        this(wastewaterMaterialId, recoveredWaterMaterialId, wastewaterResidueMaterialId,
                wastewaterCapacityKgPerDay, waterRecoveryFraction, organicInputsKgPerFarmBatch,
                recoveredNutrientsKgPerFarmBatch, organicResidueMaterialId, organicResidueCapacityKgPerDay,
                respirationGasCaptureCapacityKgPerDay, respirationOxygenRecoveryFraction, "", Map.of(), 0, Map.of());
    }

    public OrbitalResourceRecovery(String wastewaterMaterialId, String recoveredWaterMaterialId,
                                   String wastewaterResidueMaterialId, double wastewaterCapacityKgPerDay,
                                   double waterRecoveryFraction, Map<String, Double> organicInputsKgPerFarmBatch,
                                   Map<String, Double> recoveredNutrientsKgPerFarmBatch,
                                   String organicResidueMaterialId, double organicResidueCapacityKgPerDay) {
        this(wastewaterMaterialId, recoveredWaterMaterialId, wastewaterResidueMaterialId,
                wastewaterCapacityKgPerDay, waterRecoveryFraction, organicInputsKgPerFarmBatch,
                recoveredNutrientsKgPerFarmBatch, organicResidueMaterialId, organicResidueCapacityKgPerDay,
                0, 0, "", Map.of(), 0, Map.of());
    }

    private static boolean validMasses(Map<String, Double> values) {
        return values.entrySet().stream().allMatch(entry -> !blank(entry.getKey())
                && entry.getValue() != null && positive(entry.getValue()));
    }

    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static boolean positive(double value) { return Double.isFinite(value) && value > 0; }
    private static boolean fraction(double value) { return Double.isFinite(value) && value >= 0 && value <= 1; }
}
