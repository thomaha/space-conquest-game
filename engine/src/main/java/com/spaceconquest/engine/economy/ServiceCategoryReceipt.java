package com.spaceconquest.engine.economy;

/** Actual service-sector receipts attributed to a service category for one accounting turn. */
public record ServiceCategoryReceipt(double householdCredits, double publicCredits, double factoryCredits) {
    public ServiceCategoryReceipt {
        if (!valid(householdCredits) || !valid(publicCredits) || !valid(factoryCredits))
            throw new IllegalArgumentException("Invalid categorized service receipt");
    }

    public ServiceCategoryReceipt plus(ServiceCategoryReceipt other) {
        return new ServiceCategoryReceipt(householdCredits + other.householdCredits,
                publicCredits + other.publicCredits, factoryCredits + other.factoryCredits);
    }

    private static boolean valid(double value) { return Double.isFinite(value) && value >= 0; }
}
