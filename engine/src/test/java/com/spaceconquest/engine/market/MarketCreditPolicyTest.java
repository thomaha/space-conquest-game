package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.MarketAccount;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MarketCreditPolicyTest {
    @Test
    void creditOnlyCoversCertifiedDemandNotAlreadyMetByStock() {
        var order = new MarketOrder("steel", 20, 100, 5, 0);
        var hub = new CommercialHub("hub", "earth", 0, 10_000, 20, 10, Map.of("steel", order));

        assertEquals(320, MarketCreditPolicy.availableSupplierCredit(hub,
                new MarketAccount("hub", 0), "steel", 4), 1e-9);
        assertEquals(320, MarketCreditPolicy.availableSupplierCredit(hub,
                new MarketAccount("hub", 0, 300), "steel", 4), 1e-9);
        assertEquals(320, MarketCreditPolicy.availableSupplierCredit(hub,
                new MarketAccount("hub", 0, 400), "steel", 4), 1e-9);
    }

    @Test
    void creditFallsToZeroWhenCurrentStockMeetsCertifiedDemand() {
        var order = new MarketOrder("steel", 100, 100, 5, 0);
        var hub = new CommercialHub("hub", "earth", 0, 10_000, 100, 10, Map.of("steel", order));

        assertEquals(0, MarketCreditPolicy.availableDemandBasketCredit(hub,
                new MarketAccount("hub", 0)), 1e-9);
        assertEquals(0, MarketCreditPolicy.availableSupplierCredit(hub,
                new MarketAccount("hub", 0), "steel", 4), 1e-9);
    }

    @Test
    void creditCapacityShrinksAsSupplierDeliveriesCoverDemand() {
        var partiallyStocked = new MarketOrder("steel", 20, 100, 5, 0);
        var mostlyStocked = new MarketOrder("steel", 60, 100, 5, 0);
        var partialHub = new CommercialHub("hub", "earth", 0, 10_000, 20, 10,
                Map.of("steel", partiallyStocked));
        var fullerHub = new CommercialHub("hub", "earth", 0, 10_000, 60, 10,
                Map.of("steel", mostlyStocked));

        assertEquals(320, MarketCreditPolicy.availableSupplierCredit(partialHub,
                new MarketAccount("hub", 0), "steel", 4), 1e-9);
        assertEquals(160, MarketCreditPolicy.availableSupplierCredit(fullerHub,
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

        assertEquals(400, MarketCreditPolicy.availableDemandBasketCredit(hub, indebted), 1e-9);
        assertEquals(400, MarketCreditPolicy.availableSupplierCredit(hub, indebted,
                "food_matrix", 4), 1e-9);
    }
}
