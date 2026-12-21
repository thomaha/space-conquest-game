package com.spaceconquest.engine.economy;

/** Calculates daily withholding from monthly per-resident marginal income brackets. */
public final class PersonalIncomeTax {
    private PersonalIncomeTax() {}

    public static double dailyTax(double monthlyTaxableIncomePerResident, long residents, SystemEconomy policy) {
        if (policy == null) return 0;
        return dailyTax(monthlyTaxableIncomePerResident, residents, policy.taxRate(),
                policy.middleTaxRate(), policy.highTaxRate());
    }

    public static double dailyTax(double monthlyTaxableIncomePerResident, long residents,
                                  double basicRate, double middleRate, double highRate) {
        if (!Double.isFinite(monthlyTaxableIncomePerResident) || monthlyTaxableIncomePerResident <= 0
                || residents <= 0 || !validRates(basicRate, middleRate, highRate)) return 0;
        var bands = HouseholdIncomeStratumPolicy.load();
        double firstLimit = bands.basicMaximumIncomeCreditsPerResidentMonth();
        double secondLimit = bands.comfortableMaximumIncomeCreditsPerResidentMonth();
        double monthlyTaxPerResident = Math.min(monthlyTaxableIncomePerResident, firstLimit) * basicRate;
        monthlyTaxPerResident += Math.min(Math.max(0, monthlyTaxableIncomePerResident - firstLimit),
                secondLimit - firstLimit) * middleRate;
        monthlyTaxPerResident += Math.max(0, monthlyTaxableIncomePerResident - secondLimit) * highRate;
        return monthlyTaxPerResident * residents / bands.incomeWindowDays();
    }

    static double limitToAvailableFunds(double assessedTax, double availableCredits) {
        if (!Double.isFinite(assessedTax) || !Double.isFinite(availableCredits))
            throw new IllegalArgumentException("Invalid household tax collection amount");
        return Math.min(Math.max(0, assessedTax), Math.max(0, availableCredits));
    }

    private static boolean validRates(double basic, double middle, double high) {
        return Double.isFinite(basic) && Double.isFinite(middle) && Double.isFinite(high)
                && basic >= 0 && basic <= middle && middle <= high && high <= 0.5;
    }
}
