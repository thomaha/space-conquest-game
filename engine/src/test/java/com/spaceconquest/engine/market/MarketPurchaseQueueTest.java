package com.spaceconquest.engine.market;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MarketPurchaseQueueTest {
    @Test
    void firstSubmittedRequestGetsScarceStockAtItsCapturedPrice() {
        var stock = new MarketPurchaseQueue.StockKey("earth-hub", "steel");
        var queue = new MarketPurchaseQueue(Map.of(stock, 10.0), Map.of("buyer-a", 100.0, "buyer-b", 100.0));
        assertEquals(0, queue.submit("request-a", "buyer-a", "earth-hub", "steel", 7.0, 5.0, 5.0));
        assertEquals(1, queue.submit("request-b", "buyer-b", "earth-hub", "steel", 7.0, 5.0, 5.0));

        var receipts = queue.finish().receipts();

        assertEquals(7.0, receipts.get(0).purchasedKg(), 1e-9);
        assertEquals(3.0, receipts.get(1).purchasedKg(), 1e-9);
        assertEquals(5.0, receipts.get(1).unitPricePerKg(), 1e-9);
        assertEquals(15.0, receipts.get(1).paymentCredits(), 1e-9);
    }

    @Test
    void sameResourceAtDifferentHubsKeepsSeparateStockAndReceipts() {
        var earthSteel = new MarketPurchaseQueue.StockKey("earth-hub", "steel");
        var orbitalSteel = new MarketPurchaseQueue.StockKey("orbital-hub", "steel");
        var queue = new MarketPurchaseQueue(Map.of(earthSteel, 5.0, orbitalSteel, 20.0),
                Map.of("buyer", 500.0));
        queue.submit("earth-order", "buyer", "earth-hub", "steel", 8.0, 5.0, 5.0);
        queue.submit("orbital-order", "buyer", "orbital-hub", "steel", 8.0, 5.0, 5.0);

        var settlement = queue.finish();

        assertEquals("earth-hub", settlement.receipts().get(0).hubId());
        assertEquals(5.0, settlement.receipts().get(0).purchasedKg(), 1e-9);
        assertEquals("orbital-hub", settlement.receipts().get(1).hubId());
        assertEquals(8.0, settlement.receipts().get(1).purchasedKg(), 1e-9);
        assertEquals(0.0, settlement.remainingStockKg().get(earthSteel), 1e-9);
        assertEquals(12.0, settlement.remainingStockKg().get(orbitalSteel), 1e-9);
    }

    @Test
    void fundingAndMaximumPriceLimitEachRequestWithoutBidding() {
        var stock = new MarketPurchaseQueue.StockKey("earth-hub", "steel");
        var queue = new MarketPurchaseQueue(Map.of(stock, 10.0), Map.of("cash-limited", 10.0,
                "price-limited", 100.0, "funded", 100.0));
        queue.submit("cash", "cash-limited", "earth-hub", "steel", 10.0, 5.0, 5.0);
        queue.submit("limit", "price-limited", "earth-hub", "steel", 10.0, 5.0, 4.0);
        queue.submit("funded", "funded", "earth-hub", "steel", 10.0, 5.0, 5.0);

        var receipts = queue.finish().receipts();

        assertEquals(2.0, receipts.get(0).purchasedKg(), 1e-9);
        assertEquals(0.0, receipts.get(1).purchasedKg(), 1e-9);
        assertEquals(8.0, receipts.get(2).purchasedKg(), 1e-9);
    }

    @Test
    void affordabilityNeverSettlesFractionalKilogramsOrOverspendsCash() {
        var stock = new MarketPurchaseQueue.StockKey("earth-hub", "steel");
        var queue = new MarketPurchaseQueue(Map.of(stock, 10.0), Map.of("cash-limited", 12.5));
        queue.submit("whole-kilograms", "cash-limited", "earth-hub", "steel", 10.0, 5.0, 5.0);

        var settlement = queue.finish();

        assertEquals(2.0, settlement.receipts().getFirst().purchasedKg(), 1e-9);
        assertEquals(10.0, settlement.receipts().getFirst().paymentCredits(), 1e-9);
        assertEquals(2.5, settlement.remainingBuyerCredits().get("cash-limited"), 1e-9);
        assertEquals(8.0, settlement.remainingStockKg().get(stock), 1e-9);
    }

    @Test
    void sequenceAndBalancesCarryAcrossPhasesAndQueueClosesAtEndOfDay() {
        var stock = new MarketPurchaseQueue.StockKey("earth-hub", "steel");
        var queue = new MarketPurchaseQueue(Map.of(stock, 10.0), Map.of("buyer", 100.0));
        assertEquals(0, queue.submit("first-phase", "buyer", "earth-hub", "steel", 2.0, 5.0, 5.0));
        assertEquals(2.0, queue.settlePending().getFirst().purchasedKg(), 1e-9);
        assertEquals(1, queue.submit("second-phase", "buyer", "earth-hub", "steel", 10.0, 5.0, 5.0));
        var result = queue.finish();

        assertEquals(8.0, result.receipts().get(1).purchasedKg(), 1e-9);
        assertEquals(0.0, result.remainingStockKg().get(stock), 1e-9);
        assertEquals(50.0, result.remainingBuyerCredits().get("buyer"), 1e-9);
        assertThrows(IllegalStateException.class, queue::finish);
        assertThrows(IllegalStateException.class,
                () -> queue.submit("late", "buyer", "earth-hub", "steel", 1, 5, 5));
    }

    @Test
    void emptyQueueCanBeClosed() {
        var queue = new MarketPurchaseQueue(Map.of(), Map.of());
        assertEquals(0, queue.finish().receipts().size());
    }

    @Test
    void openingCreditsUseTheFacilityAndItsIndexedOwnerBalance() {
        var empire = new com.spaceconquest.engine.Empire("empire", "Empire", "human", "Individualist",
                789, 0, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var corporation = new com.spaceconquest.engine.Corporation("corporation", "Company", "empire",
                "earth", "METALLURGY", 456, List.of(), List.of(), List.of());
        var publicFacility = facility("public", "empire", com.spaceconquest.engine.industry.IndustrialFacility.PUBLIC_STATE);
        var corporateFacility = facility("corporate", "corporation",
                com.spaceconquest.engine.industry.IndustrialFacility.PRIVATE_CORPORATE);
        var privateFacility = facility("private", "empire", "PRIVATE_INDIVIDUAL");
        var state = com.spaceconquest.engine.GameState.builder().empires(List.of(empire))
                .corporations(List.of(corporation)).industrialFacilities(List.of(publicFacility,
                        corporateFacility, privateFacility)).industryAccounts(List.of(
                        com.spaceconquest.engine.industry.IndustryAccount.empty("public").withOperatingCash(321)))
                .build();

        var queue = MarketPurchaseQueue.openFor(state);

        assertEquals(321, queue.availableBuyerCredits("facility:public"), 1e-9);
        assertEquals(456, queue.availableBuyerCredits("corporation:corporation"), 1e-9);
        assertEquals(789, queue.availableBuyerCredits("empire:empire"), 1e-9);
    }

    private com.spaceconquest.engine.industry.IndustrialFacility facility(String id, String ownerId, String type) {
        return new com.spaceconquest.engine.industry.IndustrialFacility(id, "earth",
                "hydrogen_fluoride_production", ownerId, type, 1, 0, "industrial_worker", false, 0);
    }

    @Test
    void failedCandidateBatchCanBeDiscardedWithoutReservingScarceStock() {
        var stock = new MarketPurchaseQueue.StockKey("earth-hub", "steel");
        var queue = new MarketPurchaseQueue(Map.of(stock, 5.0), Map.of("buyer", 100.0));
        queue.submit("candidate-a", "buyer", "earth-hub", "steel", 3.0, 5.0, 5.0);
        queue.submit("candidate-b", "buyer", "earth-hub", "steel", 3.0, 5.0, 5.0);

        assertFalse(queue.canFullySettlePending());
        queue.discardPending();
        var settlement = queue.finish();

        assertEquals(0, settlement.receipts().size());
        assertEquals(5.0, settlement.remainingStockKg().get(stock), 1e-9);
        assertEquals(100.0, settlement.remainingBuyerCredits().get("buyer"), 1e-9);
    }
}
