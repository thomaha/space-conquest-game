package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HouseholdSatisfactionCurveTest {
    @Test
    void householdServiceAndConsumerGoodsUseTheFactoryCurve() {
        var baseline = new HouseholdWellbeing(1, 1, 0.5, 0, 0)
                .withGeneralServiceSatisfaction(1)
                .withConsumerGoodsSatisfaction(1)
                .settle(1, 0, 1, 0);
        var noServices = new HouseholdWellbeing(1, 1, 0.5, 0, 0)
                .withGeneralServiceSatisfaction(0)
                .withConsumerGoodsSatisfaction(1)
                .settle(1, 0, 1, 0);
        var surplusServices = new HouseholdWellbeing(1, 1, 0.5, 0, 0)
                .withGeneralServiceSatisfaction(2)
                .withConsumerGoodsSatisfaction(1)
                .settle(1, 0, 1, 0);
        var noConsumerGoods = new HouseholdWellbeing(1, 1, 0.5, 0, 0)
                .withGeneralServiceSatisfaction(1)
                .withConsumerGoodsSatisfaction(0)
                .settle(1, 0, 1, 0);
        var serviceShortfallOffsetByGoods = new HouseholdWellbeing(1, 1, 0.5, 0, 0)
                .withGeneralServiceSatisfaction(0)
                .withConsumerGoodsSatisfaction(2)
                .settle(1, 0, 1, 0);
        var goodsShortfallOffsetByService = new HouseholdWellbeing(1, 1, 0.5, 0, 0)
                .withGeneralServiceSatisfaction(2)
                .withConsumerGoodsSatisfaction(0)
                .settle(1, 0, 1, 0);
        var bothAtShortfall = new HouseholdWellbeing(1, 1, 0.5, 0, 0)
                .withGeneralServiceSatisfaction(0)
                .withConsumerGoodsSatisfaction(0);
        var bothAtSurplus = new HouseholdWellbeing(1, 1, 0.5, 0, 0)
                .withGeneralServiceSatisfaction(2)
                .withConsumerGoodsSatisfaction(2);

        assertEquals(0.525, baseline.wellbeingIndex(), 1e-9);
        assertEquals(0.510, noServices.wellbeingIndex(), 1e-9);
        assertEquals(0.540, surplusServices.wellbeingIndex(), 1e-9);
        assertEquals(0.510, noConsumerGoods.wellbeingIndex(), 1e-9);
        assertEquals(0.0, baseline.serviceAndConsumerGoodsHappinessModifier(), 1e-9);
        assertEquals(0.0, serviceShortfallOffsetByGoods.serviceAndConsumerGoodsHappinessModifier(), 1e-9);
        assertEquals(-0.60, bothAtShortfall.serviceAndConsumerGoodsHappinessModifier(), 1e-9);
        assertEquals(0.60, bothAtSurplus.serviceAndConsumerGoodsHappinessModifier(), 1e-9);
        assertEquals(baseline.wellbeingIndex(), serviceShortfallOffsetByGoods.wellbeingIndex(), 1e-9);
        assertEquals(baseline.wellbeingIndex(), goodsShortfallOffsetByService.wellbeingIndex(), 1e-9);
    }

    @Test
    void optionalConsumerPurchasesCanBuildTowardTheSurplusHappinessThreshold() {
        var policy = HouseholdDemandPolicy.load();
        double purchase = policy.optionalConsumerGoodsPurchase("laborer", 100, HouseholdDurables.empty());

        assertEquals(0.4166666667, purchase, 1e-9);
    }

    @Test
    void serviceAndGoodsDeficitsNeverReduceOtherUnmetNeedPenalties() {
        var base = new HouseholdWellbeing(0, 0, 0.5, 0, 0)
                .withServiceSatisfaction(0, 0);
        var neutralCoverage = base.withGeneralServiceSatisfaction(1)
                .withConsumerGoodsSatisfaction(1)
                .settle(0, 0, 0, 1, 0, 0, 0.5, 0);
        var noCoverage = base.withGeneralServiceSatisfaction(0)
                .withConsumerGoodsSatisfaction(0)
                .settle(0, 0, 0, 1, 0, 0, 0.5, 0);

        assertTrue(noCoverage.wellbeingIndex() < neutralCoverage.wellbeingIndex());
    }

    @Test
    void foodTiersFollowStratumPreferencesAndOnlyPunishPreferredFoodShortfalls() {
        var policy = HouseholdNeedsPolicy.load();
        var physiology = java.util.Map.of("food_matrix", 600.0);

        assertEquals(0.09, policy.foodKg(false, "laborer", 1, physiology), 1e-9);
        assertEquals(0.03, policy.foodKg(true, "laborer", 1, physiology), 1e-9);
        double basicSupplyKcal = policy.subsistenceFood().kilocaloriesPerKg()
                * policy.subsistenceFood().kgPerPersonDay()
                + policy.foodKg(false, "laborer", 1, physiology) * policy.basicFood().kilocaloriesPerKg()
                + policy.foodKg(true, "laborer", 1, physiology) * policy.luxuryFood().kilocaloriesPerKg();
        assertEquals(2340, basicSupplyKcal, 1e-9);
        assertEquals(policy.preference("laborer").dailyEnergyKcal(), basicSupplyKcal, 1e-9);
        assertEquals(2985 * 0.9 / 2000, policy.foodKg(false, "technician", 1, physiology), 1e-9);
        assertEquals(3600 * 0.1 / 2000, policy.foodKg(false, "scientist", 1, physiology), 1e-9);
        assertEquals(0.0, policy.preferenceHappinessModifier("laborer", java.util.Map.of()), 1e-9);
        assertEquals(0.0, policy.preferenceHappinessModifier("technician", java.util.Map.of(
                "fine_food", 1.0, "exclusive_food", 1.0)), 1e-9);
        assertEquals(-0.15, policy.preferenceHappinessModifier("technician", java.util.Map.of()), 1e-9);
        assertEquals(-0.015, policy.preferenceHappinessModifier("technician", java.util.Map.of(
                "fine_food", 1.0)), 1e-9,
                "Comfortable households are only slightly short of their preferred mix when exclusive food is absent");
        assertEquals(-0.135, policy.preferenceHappinessModifier("scientist", java.util.Map.of(
                "fine_food", 1.0)), 1e-9,
                "Affluent households lose more happiness when exclusive food is replaced by basic food");
        assertEquals(0.15, policy.preferenceHappinessModifier("scientist", java.util.Map.of(
                "fine_food", 1.0, "exclusive_food", 1.0,
                "exclusive_food.bonus", 1.0)), 1e-9);
        assertEquals(0.5714285714285714, policy.basicFood().calorieRetentionFromPreviousTier(), 1e-12);
        assertEquals(policy.subsistenceFood().kilocaloriesPerKg()
                        * policy.basicFood().calorieRetentionFromPreviousTier(),
                policy.basicFood().kilocaloriesPerKg(), 1e-9);
        assertEquals(policy.basicFood().kilocaloriesPerKg()
                        * policy.luxuryFood().calorieRetentionFromPreviousTier(),
                policy.luxuryFood().kilocaloriesPerKg(), 1e-9);
    }
}
