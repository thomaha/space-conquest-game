package com.spaceconquest.engine.economy;

/** Funded daily service output after applying workforce and local input constraints. */
public record ServiceSectorProductionPlan(double requiredUnits, double deliveredUnits,
                                          double workerOutputUnits, double receiptsCredits,
                                          double consumerGoodsInputCredits, double payrollCredits,
                                          double unmetUnits) {
    public ServiceSectorProductionPlan {
        if (!nonnegative(requiredUnits) || !nonnegative(deliveredUnits)
                || !nonnegative(workerOutputUnits) || !nonnegative(receiptsCredits)
                || !nonnegative(consumerGoodsInputCredits) || !nonnegative(payrollCredits)
                || !nonnegative(unmetUnits)
                || deliveredUnits > requiredUnits + 1e-7
                || workerOutputUnits + 1e-7 < deliveredUnits
                || Math.abs(unmetUnits - (requiredUnits - deliveredUnits)) > 1e-7
                || Math.abs(receiptsCredits - consumerGoodsInputCredits - payrollCredits) > 1e-7) {
            throw new IllegalArgumentException("Invalid service-sector production plan");
        }
    }

    private static boolean nonnegative(double amount) {
        return Double.isFinite(amount) && amount >= 0.0;
    }
}
