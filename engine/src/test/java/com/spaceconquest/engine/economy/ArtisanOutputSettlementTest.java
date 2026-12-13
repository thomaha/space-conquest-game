package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ArtisanOutputSettlementTest {
    @Test
    void retainsHouseholdNeedsAndCreditsOnlyTheSoldOutput() {
        var settlement = ArtisanOutputSettlement.settle(new ArtisanWorkdayAllocation(Map.of(
                        "smallholder_farming", 0.6,
                        "artisanal_fishing", 0.2)),
                "artisanal_fishing", 100, 3.3, 40, 2.0, 0.5);

        assertEquals(20, settlement.workerDays(), 1e-9);
        assertEquals(66, settlement.grossOutputKg(), 1e-9);
        assertEquals(40, settlement.retainedOutputKg(), 1e-9);
        assertEquals(26, settlement.soldOutputKg(), 1e-9);
        assertEquals(52, settlement.salesCredits(), 1e-9);
        assertEquals(10, settlement.operatingCostCredits(), 1e-9);
        assertEquals(42, settlement.netEarningsCredits(), 1e-9);
        assertEquals(48.0606060606, settlement.taxableEarningsCredits(), 1e-8);
        assertEquals(42, settlement.householdIncome().cashEarningsCredits(), 1e-9);
    }

    @Test
    void handlesNoSalesAndRejectsInvalidCosts() {
        var result = ArtisanOutputSettlement.settle(new ArtisanWorkdayAllocation(Map.of("fishing", 1.0)),
                "fishing", 10, 2.0, 100, 4.0, 0.0);
        assertEquals(0, result.soldOutputKg(), 1e-9);
        assertEquals(0, result.salesCredits(), 1e-9);
        assertEquals(0, result.taxableEarningsCredits(), 1e-9);
        assertEquals(-20, ArtisanOutputSettlement.settle(new ArtisanWorkdayAllocation(Map.of("fishing", 1.0)),
                "fishing", 10, 2, 100, 4, 2).netEarningsCredits(), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> ArtisanOutputSettlement.settle(
                new ArtisanWorkdayAllocation(Map.of("fishing", 1.0)), "fishing", 10, 2.0, 0.0, 4.0, -1.0));
    }

    @Test
    void realizedSettlementCountsOnlySoldSurplusForTaxAndRetainsActualFood() {
        var settlement = ArtisanOutputSettlement.settleRealized(
                "artisanal_fishing", 5, 10, 10, 2, 6, 30, 10);

        assertEquals(5, settlement.grossOutputKg(), 1e-9);
        assertEquals(1, settlement.retainedOutputKg(), 1e-9);
        assertEquals(3, settlement.soldOutputKg(), 1e-9);
        assertEquals(15, settlement.salesCredits(), 1e-9);
        assertEquals(5, settlement.operatingCostCredits(), 1e-9);
        assertEquals(10, settlement.netEarningsCredits(), 1e-9);
        assertEquals(12, settlement.taxableEarningsCredits(), 1e-9);
    }
}
