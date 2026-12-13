package com.spaceconquest.engine.economy;

/** Daily need coverage and accumulated stress for one household group. */
public record HouseholdWellbeing(
        double materialCoverage,
        double electricityCoverage,
        double wellbeingIndex,
        double annualShortfallDays,
        int observedDays,
        HouseholdSubsistence subsistence,
        java.util.Map<String, Double> foodFulfillment,
        double educationServiceSatisfaction,
        double healthServiceSatisfaction,
        double generalServiceSatisfaction,
        double annualHealthServiceSatisfactionTotal,
        double sanitationBurden,
        double consumerGoodsSatisfaction,
        double foodPreferenceHappinessModifier
) {
    private static final PopulationServiceSatisfactionPolicy SERVICE_POLICY = PopulationServiceSatisfactionPolicy.load();
    private static final ServiceSectorPolicy SERVICE_CURVE = ServiceSectorPolicy.load();
    private static final HouseholdWellbeingPolicy WELLBEING_POLICY = HouseholdWellbeingPolicy.load();

    public HouseholdWellbeing(double materialCoverage, double electricityCoverage, double wellbeingIndex,
                              double annualShortfallDays, int observedDays, HouseholdSubsistence subsistence,
                              java.util.Map<String, Double> foodFulfillment, double educationSatisfaction,
                              double healthSatisfaction, double generalServiceSatisfaction,
                              double annualHealthServiceSatisfactionTotal, double sanitationBurden) {
        this(materialCoverage, electricityCoverage, wellbeingIndex, annualShortfallDays, observedDays,
                subsistence, foodFulfillment, educationSatisfaction, healthSatisfaction,
                generalServiceSatisfaction, annualHealthServiceSatisfactionTotal, sanitationBurden, 1.0, 0.0);
    }

    public HouseholdWellbeing(double materialCoverage, double electricityCoverage, double wellbeingIndex,
                              double annualShortfallDays, int observedDays) {
        this(materialCoverage, electricityCoverage, wellbeingIndex, annualShortfallDays, observedDays,
                HouseholdSubsistence.healthy(), java.util.Map.of(), 1.0, 1.0, 1.0, 0.0, 0.0, 1.0, 0.0);
    }

    public HouseholdWellbeing(double materialCoverage, double electricityCoverage, double wellbeingIndex,
                              double annualShortfallDays, int observedDays, HouseholdSubsistence subsistence,
                              java.util.Map<String, Double> foodFulfillment) {
        this(materialCoverage, electricityCoverage, wellbeingIndex, annualShortfallDays, observedDays,
                subsistence, foodFulfillment, 1.0, 1.0, 1.0, 0.0, 0.0, 1.0, 0.0);
    }

    public HouseholdWellbeing(double materialCoverage, double electricityCoverage, double wellbeingIndex,
                              double annualShortfallDays, int observedDays, HouseholdSubsistence subsistence,
                              java.util.Map<String, Double> foodFulfillment, double educationSatisfaction,
                              double healthSatisfaction) {
        this(materialCoverage, electricityCoverage, wellbeingIndex, annualShortfallDays, observedDays,
                subsistence, foodFulfillment, educationSatisfaction, healthSatisfaction, 1.0, 0.0, 0.0, 1.0, 0.0);
    }

    /** Compatibility constructor for snapshots built before general-service satisfaction was added. */
    public HouseholdWellbeing(double materialCoverage, double electricityCoverage, double wellbeingIndex,
                              double annualShortfallDays, int observedDays, HouseholdSubsistence subsistence,
                              java.util.Map<String, Double> foodFulfillment, double educationSatisfaction,
                              double healthSatisfaction, double annualHealthServiceSatisfactionTotal) {
        this(materialCoverage, electricityCoverage, wellbeingIndex, annualShortfallDays, observedDays,
                subsistence, foodFulfillment, educationSatisfaction, healthSatisfaction, 1.0,
                annualHealthServiceSatisfactionTotal, 0.0, 1.0, 0.0);
    }

    public HouseholdWellbeing(double materialCoverage, double electricityCoverage, double wellbeingIndex,
                              double annualShortfallDays, int observedDays, HouseholdSubsistence subsistence,
                              java.util.Map<String, Double> foodFulfillment, double educationSatisfaction,
                              double healthSatisfaction, double generalServiceSatisfaction,
                              double annualHealthServiceSatisfactionTotal) {
        this(materialCoverage, electricityCoverage, wellbeingIndex, annualShortfallDays, observedDays,
                subsistence, foodFulfillment, educationSatisfaction, healthSatisfaction,
                generalServiceSatisfaction, annualHealthServiceSatisfactionTotal, 0.0, 1.0, 0.0);
    }

    public HouseholdWellbeing {
        subsistence = subsistence == null ? HouseholdSubsistence.healthy() : subsistence;
        foodFulfillment = foodFulfillment == null ? java.util.Map.of() : java.util.Map.copyOf(foodFulfillment);
        if (!fraction(materialCoverage) || !fraction(electricityCoverage)
                || !fraction(wellbeingIndex) || !Double.isFinite(annualShortfallDays)
                || annualShortfallDays < 0.0 || observedDays < 0 || !fraction(educationServiceSatisfaction)
                || !fraction(healthServiceSatisfaction) || !nonnegative(generalServiceSatisfaction)
                || !nonnegative(consumerGoodsSatisfaction)
                || !Double.isFinite(foodPreferenceHappinessModifier)
                || foodPreferenceHappinessModifier < -1.0 || foodPreferenceHappinessModifier > 1.0
                || !Double.isFinite(annualHealthServiceSatisfactionTotal)
                || annualHealthServiceSatisfactionTotal < 0 || annualHealthServiceSatisfactionTotal > observedDays
                || !fraction(sanitationBurden)
                || foodFulfillment.values().stream().anyMatch(v -> !fraction(v))) {
            throw new IllegalArgumentException("Invalid household wellbeing");
        }
    }

    public static HouseholdWellbeing healthy() {
        return new HouseholdWellbeing(1.0, 1.0, 1.0, 0.0, 0);
    }

    public HouseholdWellbeing withMaterialCoverage(double coverage) {
        return new HouseholdWellbeing(clamp(coverage), electricityCoverage, wellbeingIndex,
                annualShortfallDays, observedDays, subsistence, foodFulfillment,
                educationServiceSatisfaction, healthServiceSatisfaction, generalServiceSatisfaction,
                annualHealthServiceSatisfactionTotal, sanitationBurden, consumerGoodsSatisfaction,
                foodPreferenceHappinessModifier);
    }

    public HouseholdWellbeing withNeedGroups(HouseholdSubsistence value, java.util.Map<String, Double> foodMet) {
        return withNeedGroups(value, foodMet, foodPreferenceHappinessModifier);
    }

    public HouseholdWellbeing withNeedGroups(HouseholdSubsistence value, java.util.Map<String, Double> foodMet,
                                             double foodHappinessModifier) {
        return new HouseholdWellbeing(Math.min(value.coverage(), value.otherEssentialCoverage()), electricityCoverage,
                wellbeingIndex, annualShortfallDays, observedDays, value, foodMet,
                educationServiceSatisfaction, healthServiceSatisfaction, generalServiceSatisfaction,
                annualHealthServiceSatisfactionTotal, sanitationBurden, consumerGoodsSatisfaction,
                foodHappinessModifier);
    }

    public HouseholdWellbeing withServiceSatisfaction(double education, double health) {
        return new HouseholdWellbeing(materialCoverage, electricityCoverage, wellbeingIndex,
                annualShortfallDays, observedDays, subsistence, foodFulfillment,
                clamp(education), clamp(health), generalServiceSatisfaction,
                annualHealthServiceSatisfactionTotal, sanitationBurden, consumerGoodsSatisfaction,
                foodPreferenceHappinessModifier);
    }

    public HouseholdWellbeing withGeneralServiceSatisfaction(double satisfaction) {
        return new HouseholdWellbeing(materialCoverage, electricityCoverage, wellbeingIndex,
                annualShortfallDays, observedDays, subsistence, foodFulfillment,
                educationServiceSatisfaction, healthServiceSatisfaction, ratio(satisfaction),
                annualHealthServiceSatisfactionTotal, sanitationBurden, consumerGoodsSatisfaction,
                foodPreferenceHappinessModifier);
    }

    public HouseholdWellbeing withConsumerGoodsSatisfaction(double coverageRatio) {
        return new HouseholdWellbeing(materialCoverage, electricityCoverage, wellbeingIndex,
                annualShortfallDays, observedDays, subsistence, foodFulfillment,
                educationServiceSatisfaction, healthServiceSatisfaction, generalServiceSatisfaction,
                annualHealthServiceSatisfactionTotal, sanitationBurden, ratio(coverageRatio),
                foodPreferenceHappinessModifier);
    }

    public double serviceAndConsumerGoodsHappinessModifier() {
        return SERVICE_CURVE.efficiencyModifier(generalServiceSatisfaction)
                + SERVICE_CURVE.efficiencyModifier(consumerGoodsSatisfaction);
    }

    public double foodHappinessBonus() {
        return foodPreferenceHappinessModifier;
    }

    public HouseholdWellbeing settle(double electricityMet, double secondaryMet, double luxuryMet,
                                    double unemploymentPressure) {
        return settle(electricityMet, secondaryMet, luxuryMet, unemploymentPressure, 1, 1);
    }

    public HouseholdWellbeing settle(double electricityMet, double secondaryMet, double luxuryMet,
                                    double unemploymentPressure, double waterMet, double sanitationMet) {
        var policy = HouseholdWaterPolicy.load();
        return settle(electricityMet, secondaryMet, luxuryMet, unemploymentPressure, waterMet, sanitationMet,
                policy.sanitationWellbeingPenalty(), policy.sanitationHealthStress());
    }

    public HouseholdWellbeing settle(double electricityMet, double secondaryMet, double luxuryMet,
                                    double unemploymentPressure, double waterMet, double sanitationMet,
                                    double sanitationWellbeingPenalty, double sanitationHealthStress) {
        double power = clamp(electricityMet);
        double satisfaction = WELLBEING_POLICY.materialCoverageWeight() * materialCoverage
                + WELLBEING_POLICY.electricityCoverageWeight() * power
                + WELLBEING_POLICY.consumerGoodsBaselineWeight()
                + WELLBEING_POLICY.luxuryCoverageWeight() * clamp(luxuryMet);
        double penalties = WELLBEING_POLICY.unemploymentPressurePenalty() * clamp(unemploymentPressure)
                + SERVICE_POLICY.educationWellbeingWeight() * (1 - educationServiceSatisfaction)
                + SERVICE_POLICY.healthWellbeingWeight() * (1 - healthServiceSatisfaction)
                + sanitationWellbeingPenalty * (1 - clamp(sanitationMet));
        double daily = satisfaction * (1.0 + serviceAndConsumerGoodsHappinessModifier())
                + foodHappinessBonus() - penalties;
        double essentialStress = subsistence.assessedTurn() >= 0 ? 1 - subsistence.otherEssentialCoverage()
                : Math.max(1.0 - materialCoverage, 1 - clamp(waterMet));
        double stress = Math.clamp(essentialStress + 0.25 * (1.0 - power), 0.0, 1.0);
        double sanitationStress = sanitationHealthStress * (1 - clamp(sanitationMet));
        double dailySanitationBurden = sanitationStress / 365.0;
        double nextSanitationBurden = 1.0 - (1.0 - sanitationBurden) * (1.0 - dailySanitationBurden);
        return new HouseholdWellbeing(materialCoverage, power,
                clamp(wellbeingIndex * (1.0 - WELLBEING_POLICY.dailyAdjustmentRate())
                        + daily * WELLBEING_POLICY.dailyAdjustmentRate()),
                annualShortfallDays + stress, observedDays + 1, subsistence, foodFulfillment,
                educationServiceSatisfaction, healthServiceSatisfaction, generalServiceSatisfaction,
                annualHealthServiceSatisfactionTotal + healthServiceSatisfaction,
                clamp(nextSanitationBurden), consumerGoodsSatisfaction, foodPreferenceHappinessModifier);
    }

    public double annualAverageShortfall() {
        return observedDays == 0 ? 0.0
                : Math.clamp(annualShortfallDays / Math.max(365, observedDays), 0.0, 1.0);
    }

    public HouseholdWellbeing recoverSanitationBurdenMonthly() {
        double recovery = HouseholdWaterPolicy.load().monthlySanitationBurdenRecoveryFraction();
        return withSanitationBurden(sanitationBurden * (1.0 - recovery));
    }

    public HouseholdWellbeing withSanitationBurden(double value) {
        return new HouseholdWellbeing(materialCoverage, electricityCoverage, wellbeingIndex,
                annualShortfallDays, observedDays, subsistence, foodFulfillment,
                educationServiceSatisfaction, healthServiceSatisfaction, generalServiceSatisfaction,
                annualHealthServiceSatisfactionTotal, clamp(value), consumerGoodsSatisfaction,
                foodPreferenceHappinessModifier);
    }

    public double annualAverageHealthServiceSatisfaction() {
        return observedDays == 0 ? healthServiceSatisfaction
                : Math.clamp(annualHealthServiceSatisfactionTotal / observedDays, 0.0, 1.0);
    }

    public HouseholdWellbeing resetAnnualShortfall() {
        return new HouseholdWellbeing(materialCoverage, electricityCoverage, wellbeingIndex, 0.0, 0,
                subsistence, foodFulfillment, educationServiceSatisfaction, healthServiceSatisfaction,
                generalServiceSatisfaction, 0.0, sanitationBurden, consumerGoodsSatisfaction,
                foodPreferenceHappinessModifier);
    }

    private static boolean fraction(double value) {
        return Double.isFinite(value) && value >= 0.0 && value <= 1.0;
    }

    private static boolean nonnegative(double value) {
        return Double.isFinite(value) && value >= 0.0;
    }

    private static double ratio(double value) {
        if (!nonnegative(value)) throw new IllegalArgumentException("Invalid household satisfaction ratio");
        return value;
    }

    private static double clamp(double value) {
        return Math.clamp(value, 0.0, 1.0);
    }
}
