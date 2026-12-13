package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.ecology.WildResourceStock;
import org.junit.jupiter.api.Test;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ArtisanFishingPolicyTest {
    @Test
    void householdCatchUsesApplicationYieldsAndSeasonalWildStockLimit() {
        var policy = ArtisanFishingPolicy.load();
        var stock = fishStock(10, 20, 32);

        var result = policy.catchForHousehold("coast", 10, 2, Map.of(stock.id(), stock));

        assertEquals(32, result.catchKg(), 1e-9);
        assertEquals(16, result.outputsKg().get("animal_source_food"), 1e-9);
        assertEquals(1, result.outputsKg().size());
        assertEquals(2, result.workers());
        assertEquals(68, result.stocks().get(stock.id()).biomassKg(), 1e-9);
    }

    @Test
    void seasonalCatchDoesNotOpenOutsideItsRecurringWindow() {
        var policy = ArtisanFishingPolicy.load();
        var stock = fishStock(10, 20, 100);

        var result = policy.catchForHousehold("coast", 30, 4, Map.of(stock.id(), stock));

        assertEquals(0, result.catchKg(), 1e-9);
        assertEquals(Map.of(), result.stocks());
    }

    @Test
    void closedFishStocksDoNotSupportWorkdayCapacityOrCatch() {
        var policy = ArtisanFishingPolicy.load();
        var open = fishStock(0, 20, 16);
        var closed = new WildResourceStock("closed-fish", "coast", "wild_fish_biomass", 100,
                100, 0.01, 0.1, 100, 0, 30, 20);
        var stocks = Map.of(open.id(), open, closed.id(), closed);

        assertEquals(1, policy.viableArtisanCapacity("coast", 20,
                java.util.List.copyOf(stocks.values()), 10));
        var result = policy.catchForHousehold("coast", 10, 20, stocks);

        assertEquals(1, result.workers());
        assertEquals(16, result.catchKg(), 1e-9);
        assertEquals(100, result.stocks().get(closed.id()).biomassKg(), 1e-9);
    }

    @Test
    void subdayFishingQuotaMovesTheWorkdayToAnotherArtisanActivity() {
        var policy = ArtisanFishingPolicy.load();
        var stock = fishStock(0, 365, 15.99);
        long fishingCapacity = policy.viableArtisanCapacity("coast", 100,
                java.util.List.of(stock), 10);
        var allocation = new ArtisanWorkdayAllocation(Map.of("farming", 0.5, "fishing", 0.5));

        var workers = allocation.workersByActivity(100,
                Map.of("farming", 100L, "fishing", fishingCapacity));

        assertEquals(1, workers.get("fishing"));
        assertEquals(99, workers.get("farming"));
    }

    @Test
    void viableArtisanHeadcountUsesWholeWorkersAndRespectsTheDailyQuota() {
        var policy = ArtisanFishingPolicy.load();
        var stock = fishStock(0, 365, 31.49);

        assertEquals(1, policy.viableArtisanCapacity("coast", 100,
                java.util.List.of(stock), 10));
        var enoughForTwo = fishStock(0, 365, 32);
        assertEquals(2, policy.viableArtisanCapacity("coast", 100,
                java.util.List.of(enoughForTwo), 10));
        var tooLittleForOne = fishStock(0, 365, 15.99);
        assertEquals(1, policy.viableArtisanCapacity("coast", 100,
                java.util.List.of(tooLittleForOne), 10));
    }

    @Test
    void fisheryPolicyReportsCatchPerActiveFishingDay() {
        var policy = ArtisanFishingPolicy.load();

        assertEquals(16, policy.maximumCatchKgPerWorkerDay(), 1e-9);
    }

    @Test
    void seasonalFishingWindowCanCrossTheYearBoundary() {
        var stock = new WildResourceStock("fish", "coast", "wild_fish_biomass", 100,
                100, 0.01, 0.1, 10, 0, 350, 30);

        org.junit.jupiter.api.Assertions.assertTrue(stock.artisanFishingOpen(5));
        org.junit.jupiter.api.Assertions.assertFalse(stock.artisanFishingOpen(20));
    }

    private WildResourceStock fishStock(int seasonStart, int seasonDays, double dailyQuota) {
        return new WildResourceStock("fish", "coast", "wild_fish_biomass", 100,
                100, 0.01, 0.1, dailyQuota, 0, seasonStart, seasonDays);
    }
}
