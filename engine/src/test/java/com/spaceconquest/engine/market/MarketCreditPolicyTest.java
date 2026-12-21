package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.MarketAccount;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketCreditPolicyTest {
    @Test
    void creditCanRefillMultiDayInventoryUntilTarget() {
        var order = new MarketOrder("steel", 20, 100, 5, 0);
        var hub = new CommercialHub("hub", "earth", 0, 10_000, 20, 10, Map.of("steel", order));
        double expected = (MarketStockpilePolicy.targetStockKg(order) - order.supplyKg()) * 4;

        assertEquals(expected, MarketCreditPolicy.availableSupplierCredit(hub,
                new MarketAccount("hub", 0), "steel", 4), 1e-9);
        assertEquals(expected, MarketCreditPolicy.availableSupplierCredit(hub,
                new MarketAccount("hub", 0, 300), "steel", 4), 1e-9);
        assertEquals(expected, MarketCreditPolicy.availableSupplierCredit(hub,
                new MarketAccount("hub", 0, 400), "steel", 4), 1e-9);
    }

    @Test
    void creditStopsWhenInventoryMeetsStockpileTarget() {
        var order = new MarketOrder("steel", 3_000, 100, 5, 0);
        var hub = new CommercialHub("hub", "earth", 0, 10_000, 3_000, 10, Map.of("steel", order));

        assertEquals(0, MarketCreditPolicy.availableDemandBasketCredit(hub,
                new MarketAccount("hub", 0)), 1e-9);
        assertEquals(0, MarketCreditPolicy.availableSupplierCredit(hub,
                new MarketAccount("hub", 0), "steel", 4), 1e-9);
    }

    @Test
    void creditCapacityShrinksAsSupplierDeliveriesCoverDemand() {
        var partiallyStocked = new MarketOrder("steel", 20, 100, 5, 0);
        var mostlyStocked = new MarketOrder("steel", 3_000, 100, 5, 0);
        var partialHub = new CommercialHub("hub", "earth", 0, 10_000, 20, 10,
                Map.of("steel", partiallyStocked));
        var fullerHub = new CommercialHub("hub", "earth", 0, 10_000, 60, 10,
                Map.of("steel", mostlyStocked));

        assertTrue(MarketCreditPolicy.availableSupplierCredit(partialHub,
                new MarketAccount("hub", 0), "steel", 4) > 0);
        assertEquals(0, MarketCreditPolicy.availableSupplierCredit(fullerHub,
                new MarketAccount("hub", 0), "steel", 4), 1e-9);
    }

    @Test
    void creditIsUnavailableWithoutCertifiedDemand() {
        var order = new MarketOrder("steel", 100, 0, 5, 0);
        var hub = new CommercialHub("hub", "earth", 0, 10_000, 100, 10, Map.of("steel", order));

        assertEquals(0, MarketCreditPolicy.availableSupplierCredit(hub,
                new MarketAccount("hub", 0), "steel", 4), 1e-9);
    }

    @Test
    void receiptsRepayDemandBackedDebtBeforeBecomingSpendableCash() {
        var account = new MarketAccount("hub", 5, 40);

        var partial = account.receive(15);
        assertEquals(5, partial.unsettledSalesCredits(), 1e-9);
        assertEquals(25, partial.demandBackedCreditDebtCredits(), 1e-9);

        var repaid = partial.receive(30);
        assertEquals(10, repaid.unsettledSalesCredits(), 1e-9);
        assertEquals(0, repaid.demandBackedCreditDebtCredits(), 1e-9);
    }

    @Test
    void historicalDebtDoesNotBlockAdvancesAgainstCurrentCertifiedDemand() {
        var order = new MarketOrder("food_matrix", 0, 100, 5, 0);
        var hub = new CommercialHub("hub", "earth", 0, 10_000, 20, 10,
                Map.of("food_matrix", order));
        var indebted = new MarketAccount("hub", 0, 10_000);

        double gap = MarketStockpilePolicy.targetStockKg(order) - order.supplyKg();
        double expectedBasket = gap * order.pricePerKg() * MarketCreditPolicy.WHOLESALE_SHARE;
        double expectedSupplier = Math.min(expectedBasket, gap * 4);
        assertEquals(expectedBasket, MarketCreditPolicy.availableDemandBasketCredit(hub, indebted), 1e-9);
        assertEquals(expectedSupplier, MarketCreditPolicy.availableSupplierCredit(hub, indebted,
                "food_matrix", 4), 1e-9);
    }

    @Test
    void cachedDemandBasketMatchesCurrentOrderValues() {
        var steel = new MarketOrder("steel", 20, 100, 5, 0);
        var food = new MarketOrder("food_matrix", 10, 40, 2, 0);
        var hub = new CommercialHub("hub", "earth", 0, 10_000, 30, 10,
                Map.of("steel", steel, "food_matrix", food));
        double basket = MarketCreditPolicy.demandBasketContribution(steel)
                + MarketCreditPolicy.demandBasketContribution(food);

        assertEquals(MarketCreditPolicy.availableDemandBasketCredit(hub, new MarketAccount("hub", 0)), basket, 1e-9);
        double expectedSteel = (MarketStockpilePolicy.targetStockKg(steel) - steel.supplyKg()) * 4;
        assertEquals(expectedSteel, MarketCreditPolicy.availableSupplierCredit(hub, new MarketAccount("hub", 0),
                "steel", 4, basket), 1e-9);
    }
}
