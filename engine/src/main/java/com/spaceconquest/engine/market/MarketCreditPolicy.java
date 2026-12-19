package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.MarketAccount;

/** Demand-backed supplier credit shared by local goods delivery paths. */
public final class MarketCreditPolicy {
    public static final double WHOLESALE_SHARE = 0.80;
    private MarketCreditPolicy() {}

    /** Credit only bridges the inventory gap up to the shared market stockpile target. */
    public static double availableSupplierCredit(CommercialHub hub, MarketAccount account,
                                                 String resourceId, double wholesalePrice) {
        return availableSupplierCredit(hub, account, resourceId, wholesalePrice,
                availableDemandBasketCredit(hub, account));
    }

    /** Supplier credit using a caller-maintained current basket total. */
    public static double availableSupplierCredit(CommercialHub hub, MarketAccount account,
                                                 String resourceId, double wholesalePrice,
                                                 double demandBasketCredits) {
        if (hub == null || !Double.isFinite(wholesalePrice) || wholesalePrice <= 0.0) return 0.0;
        MarketOrder order = hub.activeOrders().get(resourceId);
        if (order == null) return 0.0;
        double inventoryGapKg = inventoryGapKg(order);
        double materialLimit = inventoryGapKg * wholesalePrice;
        if (materialLimit <= 0.0) return 0.0;
        return Math.min(materialLimit, Math.max(0.0, demandBasketCredits));
    }

    /** Supplier advance capacity across all market inventory gaps, before a resource-specific limit. */
    public static double availableDemandBasketCredit(CommercialHub hub, MarketAccount account) {
        if (hub == null) return 0.0;
        // Historical debt is repaid from sales receipts. Deducting it here can deadlock a hub:
        // demand is still certified but producers cannot deliver the goods that would repay it.
        // Supplier advances are bounded by the stockpile gap, so a multi-day reserve remains
        // eligible for replenishment while deliveries stop when the target is reached.
        return dailyDemandValue(hub);
    }

    private static double dailyDemandValue(CommercialHub hub) {
        double total = 0.0;
        for (MarketOrder order : hub.activeOrders().values()) total += demandBasketContribution(order);
        return total;
    }

    /** Value contributed by one inventory gap to supplier advance capacity. */
    public static double demandBasketContribution(MarketOrder order) {
        if (order == null || !Double.isFinite(order.pricePerKg()) || order.pricePerKg() <= 0.0) return 0.0;
        return inventoryGapKg(order)
                * order.pricePerKg() * WHOLESALE_SHARE;
    }

    private static double inventoryGapKg(MarketOrder order) {
        if (order == null || !Double.isFinite(order.supplyKg())) return 0.0;
        return Math.max(0.0, MarketStockpilePolicy.targetStockKg(order) - order.supplyKg());
    }
}
