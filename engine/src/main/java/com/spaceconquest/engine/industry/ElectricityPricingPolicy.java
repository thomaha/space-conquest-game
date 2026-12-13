package com.spaceconquest.engine.industry;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;

/** Shared electricity market response; the tariff itself is calculated from daily supply costs. */
public record ElectricityPricingPolicy(double shortagePremiumAtFullDeficit,
                                      double dailyTariffAdjustmentFraction,
                                      double openingReserveEstimateCreditsPerKwh) {
    private static final ElectricityPricingPolicy CURRENT = load();

    public ElectricityPricingPolicy {
        if (!Double.isFinite(shortagePremiumAtFullDeficit) || shortagePremiumAtFullDeficit < 0
                || !Double.isFinite(dailyTariffAdjustmentFraction) || dailyTariffAdjustmentFraction <= 0
                || dailyTariffAdjustmentFraction > 1
                || !Double.isFinite(openingReserveEstimateCreditsPerKwh) || openingReserveEstimateCreditsPerKwh < 0)
            throw new IllegalArgumentException("Invalid electricity pricing policy");
    }

    public static ElectricityPricingPolicy current() { return CURRENT; }

    /** Returns a proportional scarcity premium, reaching the configured premium at zero supply. */
    public double scarcityMultiplier(double demandKwh, double suppliedKwh) {
        if (!Double.isFinite(demandKwh) || demandKwh <= 0 || !Double.isFinite(suppliedKwh)) return 1;
        double shortfallShare = Math.clamp((demandKwh - Math.max(0, suppliedKwh)) / demandKwh, 0, 1);
        return 1 + shortfallShare * shortagePremiumAtFullDeficit;
    }

    /** Moves the posted tariff partway toward the daily cost and scarcity target. */
    public double adjustTariff(double previousTariff, double targetTariff) {
        if (!Double.isFinite(targetTariff) || targetTariff < 0) return 0;
        if (!Double.isFinite(previousTariff) || previousTariff <= 0) return targetTariff;
        return previousTariff + (targetTariff - previousTariff) * dailyTariffAdjustmentFraction;
    }

    private static ElectricityPricingPolicy load() {
        try (var stream = ElectricityPricingPolicy.class.getResourceAsStream("/electricity_pricing.json")) {
            if (stream == null) throw new IllegalStateException("Missing electricity pricing policy");
            return new ObjectMapper().readValue(stream, ElectricityPricingPolicy.class);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot load electricity pricing policy", failure);
        }
    }
}
