package com.spaceconquest.engine.market;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.*;
import java.io.IOException;

/** Shared economic assumptions, independent of named facilities or commodities. */
public record SupplyPricingPolicy(double investmentTargetNetMargin, double capitalRecoveryDays,
                                  double transportOperatingCreditsPerDay, double transportMaintenanceDailyFraction,
                                  int maximumImportCandidates, double dailyPriceAdjustmentFraction,
                                  double minimumSpotPriceMultiplier, double maximumSpotPriceMultiplier) {
    private static final SupplyPricingPolicy CURRENT = load();
    public SupplyPricingPolicy {
        if (!Double.isFinite(investmentTargetNetMargin) || investmentTargetNetMargin < 0 || investmentTargetNetMargin >= 1
                || !Double.isFinite(capitalRecoveryDays) || capitalRecoveryDays <= 0
                || !Double.isFinite(transportOperatingCreditsPerDay) || transportOperatingCreditsPerDay < 0
                || !Double.isFinite(transportMaintenanceDailyFraction) || transportMaintenanceDailyFraction < 0
                || maximumImportCandidates < 1 || !Double.isFinite(dailyPriceAdjustmentFraction)
                || dailyPriceAdjustmentFraction <= 0 || dailyPriceAdjustmentFraction > 1
                || !Double.isFinite(minimumSpotPriceMultiplier) || minimumSpotPriceMultiplier <= 0
                || !Double.isFinite(maximumSpotPriceMultiplier) || maximumSpotPriceMultiplier < minimumSpotPriceMultiplier)
            throw new IllegalArgumentException("Invalid supply pricing policy");
    }
    public static SupplyPricingPolicy current() { return CURRENT; }

    /** Moves a posted price partway toward its current supply-and-demand target each daily update. */
    public double adjustMarketPrice(double previousPrice, double targetPrice) {
        if (!Double.isFinite(targetPrice) || targetPrice < 0) return 0;
        if (!Double.isFinite(previousPrice) || previousPrice <= 0) return targetPrice;
        return previousPrice + (targetPrice - previousPrice) * dailyPriceAdjustmentFraction;
    }

    private static SupplyPricingPolicy load() {
        try (var stream = SupplyPricingPolicy.class.getResourceAsStream("/supply_pricing.json")) {
            if (stream == null) throw new IllegalStateException("Missing supply pricing policy");
            return new ObjectMapper().readValue(stream, SupplyPricingPolicy.class);
        } catch (IOException failure) { throw new IllegalStateException("Cannot load supply pricing policy", failure); }
    }
    public static double taxRate(GameState state, String owner) {
        var corporation = state.corporations().stream().filter(c -> c.id().equals(owner)).findFirst().orElse(null);
        return corporation == null ? 0 : state.empires().stream().filter(e -> e.id().equals(corporation.empireId()))
                .mapToDouble(e -> Math.clamp(e.corporateTaxRate(), 0, 1)).findFirst().orElse(0);
    }

    public static java.util.Map<String, Double> taxRatesByOwner(GameState state) {
        var empires = new java.util.HashMap<String, Empire>();
        state.empires().forEach(empire -> empires.putIfAbsent(empire.id(), empire));
        var rates = new java.util.HashMap<String, Double>();
        for (var corporation : state.corporations()) {
            var empire = empires.get(corporation.empireId());
            if (empire != null) rates.putIfAbsent(corporation.id(), Math.clamp(empire.corporateTaxRate(), 0, 1));
        }
        return java.util.Map.copyOf(rates);
    }
    /** Cost-cover floor after tax; the capital reserve is funded from after-tax cash. */
    public double costCoveringReceipts(double operatingCosts, double capitalReserve, double taxRate) {
        if (!validCosts(operatingCosts, capitalReserve, taxRate)) return Double.POSITIVE_INFINITY;
        double afterTaxShare = 1 - taxRate;
        if (afterTaxShare <= 0) return capitalReserve <= 0 ? operatingCosts : Double.POSITIVE_INFINITY;
        return operatingCosts + capitalReserve / afterTaxShare;
    }

    /** Receipts needed for the investment appraisal margin; never used to set market prices. */
    public double targetMarginReceipts(double operatingCosts, double capitalReserve, double taxRate) {
        double denominator = 1 - taxRate - investmentTargetNetMargin;
        if (!validCosts(operatingCosts, capitalReserve, taxRate)) return Double.POSITIVE_INFINITY;
        return denominator <= 0 ? Double.POSITIVE_INFINITY : ((1 - taxRate) * operatingCosts + capitalReserve) / denominator;
    }

    private boolean validCosts(double operatingCosts, double capitalReserve, double taxRate) {
        return Double.isFinite(operatingCosts) && operatingCosts >= 0
                && Double.isFinite(capitalReserve) && capitalReserve >= 0
                && Double.isFinite(taxRate) && taxRate >= 0 && taxRate <= 1;
    }
}
