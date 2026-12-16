package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Map;

/** Annual aggregate household ownership and retained-profit policy for corporate dividends. */
public record HouseholdDividendPolicy(double householdProfitShareFraction,
                                      double minimumOperatingReserveDays,
                                      Map<String, Double> stratumOwnershipWeights) {
    private static final long ANNUAL_DIVIDEND_INTERVAL_DAYS = 365;
    private static final HouseholdDividendPolicy CURRENT = loadPolicy();

    public HouseholdDividendPolicy {
        stratumOwnershipWeights = stratumOwnershipWeights == null
                ? Map.of() : Map.copyOf(stratumOwnershipWeights);
        if (!Double.isFinite(householdProfitShareFraction) || householdProfitShareFraction < 0
                || householdProfitShareFraction > 1
                || !Double.isFinite(minimumOperatingReserveDays) || minimumOperatingReserveDays < 0
                || stratumOwnershipWeights.isEmpty()
                || stratumOwnershipWeights.values().stream().anyMatch(value -> value == null
                || !Double.isFinite(value) || value < 0)
                || stratumOwnershipWeights.values().stream().mapToDouble(Double::doubleValue).sum() <= 0)
            throw new IllegalArgumentException("Invalid household dividend policy");
    }

    public static HouseholdDividendPolicy current() {
        return CURRENT;
    }

    public double ownershipWeight(String stratum) {
        return stratumOwnershipWeights.getOrDefault(stratum, 0.0);
    }

    /** Pays on the first turn after the annual corporate profit-tax close. */
    public boolean paymentDue(long turn) {
        return turn > 1 && Math.floorMod(turn - 1, ANNUAL_DIVIDEND_INTERVAL_DAYS) == 0;
    }

    private static HouseholdDividendPolicy loadPolicy() {
        try (var input = HouseholdDividendPolicy.class.getResourceAsStream("/household_dividend_policy.json")) {
            if (input == null) throw new IOException("Missing household dividend policy");
            return new ObjectMapper().readValue(input, HouseholdDividendPolicy.class);
        } catch (IOException failure) {
            throw new IllegalStateException("Cannot load household dividend policy", failure);
        }
    }
}
