package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;

/** Buyer-side prices with the hub owner's retained profit or subsidy applied. */
public final class MarketHubPricing {
    private MarketHubPricing() {}

    public static double buyerPrice(CommercialHub hub, double listedPricePerKg) {
        if (hub == null || !Double.isFinite(listedPricePerKg) || listedPricePerKg < 0) return 0;
        return listedPricePerKg * (1 + hub.transactionProfitMarginRate());
    }
}
