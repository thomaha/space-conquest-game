package com.spaceconquest.engine.economy;

/** Calculates optional factory service purchases from the facility's forecast operating margin. */
public final class FactoryServicePurchasePolicy {
    private FactoryServicePurchasePolicy() {}

    public static double baselineCostCredits(ServiceCategoryPolicy categories, String applicationId,
                                             double paidWorkers) {
        if (categories == null || !Double.isFinite(paidWorkers) || paidWorkers < 0)
            throw new IllegalArgumentException("Invalid factory service cost inputs");
        return categories.requirementCredits(categories.factoryDemand(paidWorkers, applicationId));
    }

    public static double optionalUnits(ServiceSectorPolicy policy,
                                       BusinessOperatingPlan.Decision decision,
                                       int paidWorkers) {
        if (policy == null || decision == null || !decision.operate() || paidWorkers <= 0
                || decision.requestedWorkers() <= 0) return 0.0;
        double staffingRatio = Math.min(1.0, (double) paidWorkers / decision.requestedWorkers());
        double baselineUnits = policy.dailyFactoryRequirementUnits(paidWorkers);
        double forecastMargin = (decision.expectedReceipts() - decision.requiredReceipts()) * staffingRatio
                - baselineUnits * policy.serviceUnitCostCredits();
        forecastMargin = Math.max(0.0, forecastMargin);
        double optionalCapacity = baselineUnits * (policy.fullSurplusCoverageRatio() - 1.0);
        double affordableUnits = forecastMargin / policy.serviceUnitCostCredits();
        return Math.min(optionalCapacity, affordableUnits);
    }

    public static double optionalUnits(ServiceSectorPolicy policy, ServiceCategoryPolicy categories,
                                       String applicationId, BusinessOperatingPlan.Decision decision,
                                       int paidWorkers) {
        if (policy == null || categories == null || decision == null || !decision.operate()
                || paidWorkers <= 0 || decision.requestedWorkers() <= 0) return 0.0;
        double staffingRatio = Math.min(1.0, (double) paidWorkers / decision.requestedWorkers());
        var demand = categories.factoryDemand(paidWorkers, applicationId);
        double baselineUnits = demand.values().stream().mapToDouble(Double::doubleValue).sum();
        double baselineCost = categories.requirementCredits(demand);
        if (baselineUnits <= 0 || baselineCost <= 0) return 0.0;
        double forecastMargin = (decision.expectedReceipts() - decision.requiredReceipts()) * staffingRatio
                - baselineCost;
        double costPerUnit = baselineCost / baselineUnits;
        double affordableUnits = Math.max(0.0, forecastMargin) / costPerUnit;
        double optionalCapacity = baselineUnits * (policy.fullSurplusCoverageRatio() - 1.0);
        return Math.min(optionalCapacity, affordableUnits);
    }
}
