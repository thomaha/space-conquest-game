package com.spaceconquest.engine.economy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Combines cohorts that become the same profession and income-tier household group. */
final class HouseholdAccountAggregation {
    private HouseholdAccountAggregation() { }

    static List<HouseholdAccount> coalesce(List<HouseholdAccount> accounts) {
        Map<String, HouseholdAccount> groups = new LinkedHashMap<>();
        for (HouseholdAccount account : accounts)
            groups.merge(account.key(), account, HouseholdAccountAggregation::merge);
        return List.copyOf(groups.values());
    }

    static HouseholdAccount merge(HouseholdAccount left, HouseholdAccount right) {
        if (!left.key().equals(right.key())) throw new IllegalArgumentException("Household keys must match");
        long residents = left.headcount() + right.headcount();
        double leftShare = share(left.headcount(), residents);
        double rightShare = 1.0 - leftShare;
        return new HouseholdAccount(left.bodyId(), left.systemId(), left.empireId(), left.raceId(),
                left.professionId(), residents, left.savingsCredits() + right.savingsCredits(),
                left.wageIncomeCredits() + right.wageIncomeCredits(),
                left.welfareIncomeCredits() + right.welfareIncomeCredits(),
                left.incomeTaxPaidCredits() + right.incomeTaxPaidCredits(),
                left.marketSpendingCredits() + right.marketSpendingCredits(),
                left.serviceSpendingCredits() + right.serviceSpendingCredits(),
                sum(left.unmetBasicKg(), right.unmetBasicKg()),
                weighted(left.secondaryNeedsMetFraction(), right.secondaryNeedsMetFraction(), leftShare, rightShare),
                weighted(left.luxuryNeedsMetFraction(), right.luxuryNeedsMetFraction(), leftShare, rightShare),
                left.electricitySpendingCredits() + right.electricitySpendingCredits(),
                left.unmetBasicElectricityKwh() + right.unmetBasicElectricityKwh(),
                merge(left.wellbeing(), right.wellbeing(), leftShare, rightShare),
                merge(left.employment(), right.employment()), left.durables().plus(right.durables()),
                merge(left.water(), right.water(), leftShare, rightShare),
                merge(left.skills(), right.skills(), leftShare, rightShare),
                left.welfareClaimCredits() + right.welfareClaimCredits(),
                left.transportSpendingCredits() + right.transportSpendingCredits(),
                left.selfEmploymentIncomeCredits() + right.selfEmploymentIncomeCredits(),
                new HouseholdFoodPantry(sum(left.foodPantry().stockKg(), right.foodPantry().stockKg())),
                new HouseholdArtisanInventory(sum(left.artisanInventory().stockKg(), right.artisanInventory().stockKg()),
                        left.artisanInventory().farmlandHectares() + right.artisanInventory().farmlandHectares()),
                merge(left.incomeStatus(), right.incomeStatus(), left.headcount(), right.headcount()));
    }

    private static HouseholdEmployment merge(HouseholdEmployment left, HouseholdEmployment right) {
        Map<String, Long> activities = new TreeMap<>(left.artisanActivityWorkers());
        right.artisanActivityWorkers().forEach((id, workers) -> activities.merge(id, workers, Long::sum));
        long workingAge = left.workingAge() + right.workingAge();
        double pressure = weighted(left.unemploymentPressure(), right.unemploymentPressure(),
                share(left.workingAge(), workingAge), share(right.workingAge(), workingAge));
        return new HouseholdEmployment(workingAge, left.publicWorkers() + right.publicWorkers(),
                left.industryWorkers() + right.industryWorkers(), left.serviceWorkers() + right.serviceWorkers(),
                left.artisanWorkers() + right.artisanWorkers(), pressure, activities,
                left.artisanEffectiveWorkerDays() + right.artisanEffectiveWorkerDays());
    }

    private static HouseholdWellbeing merge(HouseholdWellbeing left, HouseholdWellbeing right,
                                             double leftShare, double rightShare) {
        Map<String, Double> foods = new TreeMap<>();
        var materials = new java.util.TreeSet<String>();
        materials.addAll(left.foodFulfillment().keySet());
        materials.addAll(right.foodFulfillment().keySet());
        for (String material : materials) foods.put(material, weighted(
                left.foodFulfillment().getOrDefault(material, 1.0),
                right.foodFulfillment().getOrDefault(material, 1.0), leftShare, rightShare));
        return new HouseholdWellbeing(
                weighted(left.materialCoverage(), right.materialCoverage(), leftShare, rightShare),
                weighted(left.electricityCoverage(), right.electricityCoverage(), leftShare, rightShare),
                weighted(left.wellbeingIndex(), right.wellbeingIndex(), leftShare, rightShare),
                weighted(left.annualShortfallDays(), right.annualShortfallDays(), leftShare, rightShare),
                Math.max(left.observedDays(), right.observedDays()),
                merge(left.subsistence(), right.subsistence(), leftShare, rightShare), foods,
                weighted(left.educationServiceSatisfaction(), right.educationServiceSatisfaction(), leftShare, rightShare),
                weighted(left.healthServiceSatisfaction(), right.healthServiceSatisfaction(), leftShare, rightShare),
                weighted(left.generalServiceSatisfaction(), right.generalServiceSatisfaction(), leftShare, rightShare),
                weighted(left.annualHealthServiceSatisfactionTotal(), right.annualHealthServiceSatisfactionTotal(), leftShare, rightShare),
                weighted(left.sanitationBurden(), right.sanitationBurden(), leftShare, rightShare),
                weighted(left.consumerGoodsSatisfaction(), right.consumerGoodsSatisfaction(), leftShare, rightShare),
                weighted(left.foodPreferenceHappinessModifier(), right.foodPreferenceHappinessModifier(), leftShare, rightShare));
    }

    private static HouseholdSubsistence merge(HouseholdSubsistence left, HouseholdSubsistence right,
                                               double leftShare, double rightShare) {
        return new HouseholdSubsistence(sum(left.requiredKg(), right.requiredKg()),
                sum(left.unmetKg(), right.unmetKg()),
                weighted(left.foodCoverage(), right.foodCoverage(), leftShare, rightShare),
                weighted(left.waterCoverage(), right.waterCoverage(), leftShare, rightShare),
                weighted(left.otherEssentialCoverage(), right.otherEssentialCoverage(), leftShare, rightShare),
                (int) Math.round(weighted(left.foodShortageDays(), right.foodShortageDays(), leftShare, rightShare)),
                (int) Math.round(weighted(left.waterShortageDays(), right.waterShortageDays(), leftShare, rightShare)),
                Math.max(left.assessedTurn(), right.assessedTurn()), Math.max(left.mortalityTurn(), right.mortalityTurn()),
                weighted(left.fractionalDeaths(), right.fractionalDeaths(), leftShare, rightShare),
                left.deathsToday() + right.deathsToday());
    }

    private static HouseholdWater merge(HouseholdWater left, HouseholdWater right,
                                         double leftShare, double rightShare) {
        return new HouseholdWater(Math.max(left.lastProcessedTurn(), right.lastProcessedTurn()),
                left.wastewater().plus(right.wastewater()), sum(left.releasedElementsKg(), right.releasedElementsKg()),
                left.requiredKg() + right.requiredKg(), left.purchasedKg() + right.purchasedKg(),
                left.salesCredits() + right.salesCredits(),
                weighted(left.sanitationCoverage(), right.sanitationCoverage(), leftShare, rightShare),
                left.unmanagedWasteDisposedKg() + right.unmanagedWasteDisposedKg());
    }

    private static HouseholdSkills merge(HouseholdSkills left, HouseholdSkills right,
                                         double leftShare, double rightShare) {
        return new HouseholdSkills(weighted(left.education(), right.education(), leftShare, rightShare),
                weighted(left.proficiency(), right.proficiency(), leftShare, rightShare));
    }

    private static HouseholdIncomeStatus merge(HouseholdIncomeStatus left, HouseholdIncomeStatus right,
                                                long leftResidents, long rightResidents) {
        long lastTurn = Math.max(left.lastRecordedTurn(), right.lastRecordedTurn());
        return new HouseholdIncomeStatus(left.stratumId(),
                mergeHistory(left.recentDailyIncomePerResidentCredits(), right.recentDailyIncomePerResidentCredits(),
                        leftResidents, rightResidents),
                mergeHistory(left.recentDailyTaxableArtisanIncomePerResidentCredits(),
                        right.recentDailyTaxableArtisanIncomePerResidentCredits(), leftResidents, rightResidents),
                mergeHistory(left.recentDailyPreWelfareIncomePerResidentCredits(),
                        right.recentDailyPreWelfareIncomePerResidentCredits(), leftResidents, rightResidents),
                lastTurn, left.dividendIncomeCredits() + right.dividendIncomeCredits());
    }

    private static List<Double> mergeHistory(List<Double> left, List<Double> right,
                                              long leftResidents, long rightResidents) {
        int days = Math.max(left.size(), right.size());
        List<Double> merged = new ArrayList<>(days);
        for (int index = 0; index < days; index++) {
            int leftIndex = index - (days - left.size());
            int rightIndex = index - (days - right.size());
            boolean hasLeft = leftIndex >= 0;
            boolean hasRight = rightIndex >= 0;
            long denominator = (hasLeft ? leftResidents : 0) + (hasRight ? rightResidents : 0);
            double amount = (hasLeft ? left.get(leftIndex) * leftResidents : 0)
                    + (hasRight ? right.get(rightIndex) * rightResidents : 0);
            merged.add(denominator == 0 ? 0 : amount / denominator);
        }
        return List.copyOf(merged);
    }

    private static Map<String, Double> sum(Map<String, Double> left, Map<String, Double> right) {
        Map<String, Double> result = new TreeMap<>(left);
        right.forEach((id, amount) -> result.merge(id, amount, Double::sum));
        return Map.copyOf(result);
    }

    private static double share(long value, long total) { return total <= 0 ? 0.5 : (double) value / total; }
    private static double weighted(double left, double right, double leftShare, double rightShare) {
        return left * leftShare + right * rightShare;
    }
}
