package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.market.MarketStockpilePolicy;
import java.util.HashMap;
import java.util.Map;

/** Protects cash for scarce goods already offered locally during this settlement phase. */
final class HubPurchaseReservations {
    private final Map<String, Double> reserved = new HashMap<>();
    private double total;

    HubPurchaseReservations(CommercialHub hub, Map<String, Double> offeredKg) {
        offeredKg.forEach((material, kg) -> {
            var order = hub.activeOrders().get(material);
            if (order == null || order.demandKg() <= 0) return;
            double gap = MarketStockpilePolicy.targetStockKg(order) - order.supplyKg();
            double quantity = Math.min(gap, Math.min(order.demandKg(), kg));
            double credits = Math.floor(quantity) * order.pricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE;
            if (credits > 0 && Double.isFinite(credits)) {
                reserved.put(material, credits);
                total += credits;
            }
        });
    }

    double available(String material, double cash) {
        if (total <= 0) return cash;
        double own = reserved.getOrDefault(material, 0.0);
        if (cash < total) return Math.min(cash, cash * (own / total));
        return Math.max(0, cash - (total - own));
    }

    void record(String material, double credits) {
        double own = reserved.getOrDefault(material, 0.0);
        if (own <= 0 || credits <= 0) return;
        double used = Math.min(own, credits);
        reserved.put(material, own - used);
        total = Math.max(0, total - used);
    }
}
