package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.MarketAccount;

/** Demand-backed supplier credit shared by local goods delivery paths. */
public final class MarketCreditPolicy {
    public static final double WHOLESALE_SHARE = 0.80;
    private MarketCreditPolicy() {}

    /** Credit only bridges the part of one day's certified demand not covered by current stock. */
    public static double availableSupplierCredit(CommercialHub hub, MarketAccount account,
                                                 String resourceId, double wholesalePrice) {
        if (hub == null || !Double.isFinite(wholesalePrice) || wholesalePrice <= 0.0) return 0.0;
        MarketOrder order = hub.activeOrders().get(resourceId);
        if (order == null) return 0.0;
        double unmetDemandKg = Math.max(0.0, order.demandKg() - order.supplyKg());
        double materialLimit = unmetDemandKg * wholesalePrice;
        if (materialLimit <= 0.0) return 0.0;
        return Math.min(materialLimit, availableDemandBasketCredit(hub, account));
    }

    /** Current-day supplier advance capacity across verified demand, before a resource-specific limit. */
    public static double availableDemandBasketCredit(CommercialHub hub, MarketAccount account) {
        if (hub == null) return 0.0;
        // Historical debt is repaid from sales receipts. Deducting it here can deadlock a hub:
        // demand is still certified but producers cannot deliver the goods that would repay it.
        // Existing stock has already served those buyers and cannot justify another advance.
        // As deliveries arrive this basket shrinks, preventing multiple suppliers from borrowing
        // against the same daily demand.
        return dailyDemandValue(hub);
    }

    private static double dailyDemandValue(CommercialHub hub) {
        double total = 0.0;
        for (MarketOrder order : hub.activeOrders().values()) {
            double unmetDemandKg = Math.max(0.0, order.demandKg() - order.supplyKg());
            if (!Double.isFinite(order.pricePerKg()) || order.pricePerKg() <= 0.0 || unmetDemandKg <= 0.0) continue;
            total += unmetDemandKg * order.pricePerKg() * WHOLESALE_SHARE;
        }
        return total;
    }
}
