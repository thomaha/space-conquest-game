package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FactoryServicePurchasePolicyTest {
    private final ServiceSectorPolicy policy = ServiceSectorPolicy.load();

    @Test
    void purchasesOnlyForecastMarginAndNeverAboveTheSurplusCap() {
        var decision = new BusinessOperatingPlan.Decision(10, true, "profitable", 50, 0);

        assertEquals(0.5, FactoryServicePurchasePolicy.optionalUnits(policy, decision, 10), 1e-9);
    }

    @Test
    void scalesThePurchaseToAvailableMarginAndPaidStaffing() {
        var decision = new BusinessOperatingPlan.Decision(10, true, "profitable", 25.641025641, 0);

        assertEquals(0.25, FactoryServicePurchasePolicy.optionalUnits(policy, decision, 5), 1e-8);
    }

    @Test
    void doesNotBuySurplusForInactiveOrUnprofitableFacilities() {
        var inactive = new BusinessOperatingPlan.Decision(0, false, "no demand", 100, 0);
        var unprofitable = new BusinessOperatingPlan.Decision(10, true, "loss", 30, 30);

        assertEquals(0, FactoryServicePurchasePolicy.optionalUnits(policy, inactive, 10), 1e-9);
        assertEquals(0, FactoryServicePurchasePolicy.optionalUnits(policy, unprofitable, 10), 1e-9);
        assertEquals(0, FactoryServicePurchasePolicy.optionalUnits(policy, unprofitable, 0), 1e-9);
    }
}
