package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.economy.ServiceCategoryReceipt;
import com.spaceconquest.engine.economy.ServiceSectorAccount;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServiceReceiptCategorySummaryTest {
    @Test
    void aggregatesSavedReceiptBreakdownByCategoryAndPayer() {
        var first = receiptAccount("earth", 60, 20, 5, 15, 10, 2);
        var second = receiptAccount("mars", 40, 30, 10, 5, 15, 8);

        var summary = ServiceReceiptCategorySummary.from(List.of(first, second));

        assertTrue(summary.available());
        assertEquals(new ServiceCategoryReceipt(100, 50, 15), summary.operational());
        assertEquals(new ServiceCategoryReceipt(20, 25, 10), summary.professional());
    }

    @Test
    void reportsWhenNoCategoryBreakdownHasBeenRecorded() {
        var summary = ServiceReceiptCategorySummary.from(List.of(ServiceSectorAccount.empty("earth")));
        assertFalse(summary.available());
        assertEquals(new ServiceCategoryReceipt(0, 0, 0), summary.operational());
    }

    private ServiceSectorAccount receiptAccount(String bodyId, double opHousehold, double opPublic,
                                                double opFactory, double profHousehold,
                                                double profPublic, double profFactory) {
        return ServiceSectorAccount.empty(bodyId).receivePayments(opHousehold + profHousehold,
                opPublic + profPublic, opFactory + profFactory, Map.of(
                        "operational", new ServiceCategoryReceipt(opHousehold, opPublic, opFactory),
                        "professional", new ServiceCategoryReceipt(profHousehold, profPublic, profFactory)), 1);
    }
}
