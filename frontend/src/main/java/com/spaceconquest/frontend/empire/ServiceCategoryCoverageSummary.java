package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.economy.ServiceCategoryResult;
import com.spaceconquest.engine.economy.ServiceDeliveryRecord;

import java.util.Collection;
import java.util.HashMap;

/** Immutable system-view projection of saved service need and delivery by category. */
public record ServiceCategoryCoverageSummary(ServiceCategoryResult basic,
                                             ServiceCategoryResult skilled,
                                             ServiceCategoryResult professional,
                                             boolean available) {
    public ServiceCategoryCoverageSummary {
        if (basic == null || skilled == null || professional == null)
            throw new IllegalArgumentException("Service category coverage is required");
    }

    public static ServiceCategoryCoverageSummary from(Collection<ServiceDeliveryRecord> accounts) {
        var totals = new HashMap<String, double[]>();
        boolean available = false;
        for (var account : accounts) {
            available |= !account.categoryResults().isEmpty();
            account.categoryResults().forEach((category, result) -> {
                var values = totals.computeIfAbsent(category, ignored -> new double[3]);
                values[0] += result.requiredUnits();
                values[1] += result.requestedUnits();
                values[2] += result.deliveredUnits();
            });
        }
        return new ServiceCategoryCoverageSummary(result(totals, "basic"),
                result(totals, "skilled"), result(totals, "professional"), available);
    }

    private static ServiceCategoryResult result(java.util.Map<String, double[]> totals, String category) {
        double[] values = totals.getOrDefault(category, new double[3]);
        return new ServiceCategoryResult(values[0], values[1], values[2]);
    }
}
