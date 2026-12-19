package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.economy.ServiceCategoryReceipt;
import com.spaceconquest.engine.economy.ServiceDeliveryRecord;

import java.util.Collection;
import java.util.HashMap;

/** Immutable system-view projection of saved service receipts by category and payer. */
public record ServiceReceiptCategorySummary(ServiceCategoryReceipt basic,
                                            ServiceCategoryReceipt skilled,
                                            ServiceCategoryReceipt professional,
                                            boolean available) {
    public ServiceReceiptCategorySummary {
        if (basic == null || skilled == null || professional == null)
            throw new IllegalArgumentException("Service receipt totals are required");
    }

    public static ServiceReceiptCategorySummary from(Collection<ServiceDeliveryRecord> accounts) {
        var totals = new HashMap<String, ServiceCategoryReceipt>();
        boolean available = false;
        for (var account : accounts) {
            available |= !account.categoryReceipts().isEmpty();
            account.categoryReceipts().forEach((category, receipt) ->
                    totals.merge(category, receipt, ServiceCategoryReceipt::plus));
        }
        return new ServiceReceiptCategorySummary(totals.getOrDefault("basic", zero()),
                totals.getOrDefault("skilled", zero()),
                totals.getOrDefault("professional", zero()), available);
    }

    private static ServiceCategoryReceipt zero() { return new ServiceCategoryReceipt(0, 0, 0); }
}
