package com.spaceconquest.engine.economy;

import java.util.HashMap;
import java.util.Map;

/** Splits a paid service invoice across categories in proportion to their eligible demand. */
public final class ServiceReceiptAllocation {
    public enum Payer { HOUSEHOLD, PUBLIC, FACTORY }

    private ServiceReceiptAllocation() {}

    public static Map<String, ServiceCategoryReceipt> split(double credits, Map<String, Double> categoryDemand,
                                                             Payer payer) {
        if (!Double.isFinite(credits) || credits < 0 || payer == null || categoryDemand == null
                || categoryDemand.values().stream().anyMatch(value -> value == null
                || !Double.isFinite(value) || value < 0))
            throw new IllegalArgumentException("Invalid service receipt allocation");
        double totalDemand = categoryDemand.values().stream().mapToDouble(Double::doubleValue).sum();
        if (credits == 0 || totalDemand <= 0) return Map.of();
        var result = new HashMap<String, ServiceCategoryReceipt>();
        categoryDemand.forEach((category, demand) -> {
            double amount = credits * demand / totalDemand;
            result.put(category, switch (payer) {
                case HOUSEHOLD -> new ServiceCategoryReceipt(amount, 0, 0);
                case PUBLIC -> new ServiceCategoryReceipt(0, amount, 0);
                case FACTORY -> new ServiceCategoryReceipt(0, 0, amount);
            });
        });
        return Map.copyOf(result);
    }

    public static Map<String, ServiceCategoryReceipt> plus(Map<String, ServiceCategoryReceipt> left,
                                                            Map<String, ServiceCategoryReceipt> right) {
        var result = new HashMap<>(left);
        right.forEach((category, amount) -> result.merge(category, amount, ServiceCategoryReceipt::plus));
        return Map.copyOf(result);
    }
}
