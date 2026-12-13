package com.spaceconquest.control.ai;

/** Applies corporate profit tax to forecast operating profit rather than gross receipts. */
public final class BusinessProfitForecast {
    private BusinessProfitForecast() {}

    public static double afterTax(double revenue, double deductibleOperatingCosts,
                                  double investmentCost, double taxRate) {
        double operatingProfit = revenue - deductibleOperatingCosts;
        double tax = Math.max(0.0, operatingProfit) * Math.clamp(taxRate, 0.0, 1.0);
        return operatingProfit - tax - investmentCost;
    }
}
