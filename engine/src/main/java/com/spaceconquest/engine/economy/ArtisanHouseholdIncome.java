package com.spaceconquest.engine.economy;

/** Cash earnings and income-taxable earnings from artisan production. */
public record ArtisanHouseholdIncome(double cashEarningsCredits, double taxableEarningsCredits) {
    public ArtisanHouseholdIncome {
        if (!Double.isFinite(cashEarningsCredits) || !Double.isFinite(taxableEarningsCredits)
                || taxableEarningsCredits < 0)
            throw new IllegalArgumentException("Invalid artisan household earnings");
    }

    public static ArtisanHouseholdIncome none() {
        return new ArtisanHouseholdIncome(0, 0);
    }
}
