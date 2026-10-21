package com.spaceconquest.engine.economy;

/** Daily need coverage and accumulated stress for one household group. */
public record HouseholdWellbeing(
        double materialCoverage,
        double electricityCoverage,
        double wellbeingIndex,
        double annualShortfallDays,
        int observedDays,
        HouseholdSubsistence subsistence,
        java.util.Map<String, Double> foodFulfillment
) {
    private static final double DAILY_ADJUSTMENT = 0.05;

    public HouseholdWellbeing(double materialCoverage, double electricityCoverage, double wellbeingIndex,
                             double annualShortfallDays, int observedDays) {
        this(materialCoverage, electricityCoverage, wellbeingIndex, annualShortfallDays, observedDays,
                HouseholdSubsistence.healthy(), java.util.Map.of());
    }

    public HouseholdWellbeing {
        subsistence = subsistence == null ? HouseholdSubsistence.healthy() : subsistence;
        foodFulfillment = foodFulfillment == null ? java.util.Map.of() : java.util.Map.copyOf(foodFulfillment);
        if (!fraction(materialCoverage) || !fraction(electricityCoverage)
                || !fraction(wellbeingIndex) || !Double.isFinite(annualShortfallDays)
                || annualShortfallDays < 0.0 || observedDays < 0 || foodFulfillment.values().stream().anyMatch(v -> !fraction(v))) {
            throw new IllegalArgumentException("Invalid household wellbeing");
        }
    }

    public static HouseholdWellbeing healthy() {
        return new HouseholdWellbeing(1.0, 1.0, 1.0, 0.0, 0);
    }

    public HouseholdWellbeing withMaterialCoverage(double coverage) {
        return new HouseholdWellbeing(clamp(coverage), electricityCoverage, wellbeingIndex,
                annualShortfallDays, observedDays, subsistence, foodFulfillment);
    }

    public HouseholdWellbeing withNeedGroups(HouseholdSubsistence value, java.util.Map<String, Double> foodMet) {
        return new HouseholdWellbeing(Math.min(value.coverage(), value.otherEssentialCoverage()), electricityCoverage,
                wellbeingIndex, annualShortfallDays, observedDays, value, foodMet);
    }

    public HouseholdWellbeing settle(double electricityMet, double secondaryMet, double luxuryMet,
                                    double unemploymentPressure) {
        return settle(electricityMet, secondaryMet, luxuryMet, unemploymentPressure, 1, 1);
    }

    public HouseholdWellbeing settle(double electricityMet, double secondaryMet, double luxuryMet,
                                    double unemploymentPressure, double waterMet, double sanitationMet) {
        var policy = HouseholdWaterPolicy.load();
        double power = clamp(electricityMet);
        double daily = 0.70 * materialCoverage + 0.15 * power
                + 0.10 * clamp(secondaryMet) + 0.05 * clamp(luxuryMet)
                - 0.10 * clamp(unemploymentPressure)
                - policy.sanitationWellbeingPenalty() * (1 - clamp(sanitationMet));
        double essentialStress = subsistence.assessedTurn() >= 0 ? 1 - subsistence.otherEssentialCoverage()
                : Math.max(1.0 - materialCoverage, 1 - clamp(waterMet));
        double stress = Math.clamp(essentialStress + 0.25 * (1.0 - power)
                + policy.sanitationHealthStress() * (1 - clamp(sanitationMet)), 0.0, 1.0);
        return new HouseholdWellbeing(materialCoverage, power,
                clamp(wellbeingIndex * (1.0 - DAILY_ADJUSTMENT) + daily * DAILY_ADJUSTMENT),
                annualShortfallDays + stress, observedDays + 1, subsistence, foodFulfillment);
    }

    public double annualAverageShortfall() {
        return observedDays == 0 ? 0.0
                : Math.clamp(annualShortfallDays / Math.max(365, observedDays), 0.0, 1.0);
    }

    public HouseholdWellbeing resetAnnualShortfall() {
        return new HouseholdWellbeing(materialCoverage, electricityCoverage, wellbeingIndex, 0.0, 0, subsistence, foodFulfillment);
    }

    private static boolean fraction(double value) {
        return Double.isFinite(value) && value >= 0.0 && value <= 1.0;
    }

    private static double clamp(double value) {
        return Math.clamp(value, 0.0, 1.0);
    }
}
