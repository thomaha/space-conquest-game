package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.MarketAccount;

/** Demand-backed supplier credit shared by local goods delivery paths. */
public final class MarketCreditPolicy {
    public static final double WHOLESALE_SHARE = 0.80;
    private MarketCreditPolicy() {}

    /** Credit covers only a resource's unmet daily demand and is capped at one daily market basket. */
    public static double availableSupplierCredit(CommercialHub hub, MarketAccount account,
                                                 String resourceId, double wholesalePrice) {
        if (hub == null || !Double.isFinite(wholesalePrice) || wholesalePrice <= 0.0) return 0.0;
        MarketOrder order = hub.activeOrders().get(resourceId);
        if (order == null) return 0.0;
        double unmetKg = Math.max(0.0, order.demandKg() - order.supplyKg());
        double materialLimit = unmetKg * wholesalePrice;
        if (materialLimit <= 0.0) return 0.0;
        return Math.min(materialLimit, availableDemandBasketCredit(hub, account));
    }

    /** Remaining credit across the hub's verified daily demand, before applying a resource-specific limit. */
    public static double availableDemandBasketCredit(CommercialHub hub, MarketAccount account) {
        if (hub == null) return 0.0;
        double outstandingDebt = account == null ? 0.0 : account.demandBackedCreditDebtCredits();
        return Math.max(0.0, dailyDemandValue(hub) - outstandingDebt);
    }

    private static double dailyDemandValue(CommercialHub hub) {
        double total = 0.0;
        for (MarketOrder order : hub.activeOrders().values()) {
            if (!Double.isFinite(order.pricePerKg()) || order.pricePerKg() <= 0.0 || order.demandKg() <= 0.0) continue;
            total += order.demandKg() * order.pricePerKg() * WHOLESALE_SHARE;
        }
        return total;
    }
}
