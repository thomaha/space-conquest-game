package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PersonalIncomeTaxTest {
    @Test
    void appliesRatesMarginallyAboveEachMonthlyIncomeLimit() {
        double dailyTax = PersonalIncomeTax.dailyTax(2_000.0, 1, 0.10, 0.20, 0.30);

        assertEquals(467.0 / 30.0, dailyTax, 1e-9);
    }

    @Test
    void collectionCannotExceedHouseholdFundsAvailableThatDay() {
        assertEquals(12.0, PersonalIncomeTax.limitToAvailableFunds(20.0, 12.0));
        assertEquals(0.0, PersonalIncomeTax.limitToAvailableFunds(20.0, -5.0));
        assertEquals(0.0, PersonalIncomeTax.limitToAvailableFunds(-2.0, 12.0));
    }

    @Test
    void rejectsNonFiniteCollectionAmounts() {
        assertThrows(IllegalArgumentException.class,
                () -> PersonalIncomeTax.limitToAvailableFunds(Double.NaN, 10.0));
        assertThrows(IllegalArgumentException.class,
                () -> PersonalIncomeTax.limitToAvailableFunds(10.0, Double.POSITIVE_INFINITY));
    }
}
