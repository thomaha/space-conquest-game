package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.MarketAccount;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MarketCreditPolicyTest {
    @Test
    void creditCoversOnlyUnmetDailyDemandAndStaysWithinOneDemandDay() {
        var order = new MarketOrder("steel", 20, 100, 5, 0);
        var hub = new CommercialHub("hub", "earth", 0, 10_000, 20, 10, Map.of("steel", order));

        assertEquals(320, MarketCreditPolicy.availableSupplierCredit(hub,
                new MarketAccount("hub", 0), "steel", 4), 1e-9);
        assertEquals(100, MarketCreditPolicy.availableSupplierCredit(hub,
                new MarketAccount("hub", 0, 300), "steel", 4), 1e-9);
        assertEquals(0, MarketCreditPolicy.availableSupplierCredit(hub,
                new MarketAccount("hub", 0, 400), "steel", 4), 1e-9);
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
}
