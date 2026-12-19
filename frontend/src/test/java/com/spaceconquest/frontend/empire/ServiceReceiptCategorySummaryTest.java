package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.economy.ServiceCategoryReceipt;
import com.spaceconquest.engine.economy.ServiceDeliveryRecord;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceReceiptCategorySummaryTest {
    @Test
    void aggregatesSavedReceiptBreakdownByCategoryAndPayer() {
        var first = receiptAccount("earth", new ServiceCategoryReceipt(60, 20, 5),
                new ServiceCategoryReceipt(15, 10, 2), new ServiceCategoryReceipt(5, 4, 1));
        var second = receiptAccount("mars", new ServiceCategoryReceipt(40, 30, 10),
                new ServiceCategoryReceipt(5, 15, 8), new ServiceCategoryReceipt(10, 3, 2));

        var summary = ServiceReceiptCategorySummary.from(List.of(first, second));

        assertTrue(summary.available());
        assertEquals(new ServiceCategoryReceipt(100, 50, 15), summary.basic());
        assertEquals(new ServiceCategoryReceipt(20, 25, 10), summary.skilled());
        assertEquals(new ServiceCategoryReceipt(15, 7, 3), summary.professional());
    }

    @Test
    void reportsWhenNoCategoryBreakdownHasBeenRecorded() {
        var summary = ServiceReceiptCategorySummary.from(List.of(ServiceDeliveryRecord.empty("earth")));
        assertFalse(summary.available());
        assertEquals(new ServiceCategoryReceipt(0, 0, 0), summary.basic());
        assertEquals(new ServiceCategoryReceipt(0, 0, 0), summary.skilled());
    }

    private ServiceDeliveryRecord receiptAccount(String bodyId, ServiceCategoryReceipt basic,
            ServiceCategoryReceipt skilled, ServiceCategoryReceipt professional) {
        return ServiceDeliveryRecord.empty(bodyId).receivePayments(
                basic.householdCredits() + skilled.householdCredits() + professional.householdCredits(),
                basic.publicCredits() + skilled.publicCredits() + professional.publicCredits(),
                basic.factoryCredits() + skilled.factoryCredits() + professional.factoryCredits(), Map.of(
                        "basic", basic, "skilled", skilled, "professional", professional), 1);
    }
}
