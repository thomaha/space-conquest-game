package com.spaceconquest.engine.economy;

import java.util.Map;
import java.util.Objects;

/** Daily needs and persistent private credits for one body, race and profession group. */
public record HouseholdAccount(
        String bodyId,
        String systemId,
        String empireId,
        String raceId,
        String professionId,
        long headcount,
        double savingsCredits,
        double wageIncomeCredits,
        double welfareIncomeCredits,
        double incomeTaxPaidCredits,
        double marketSpendingCredits,
        Map<String, Double> unmetBasicKg,
        double secondaryNeedsMetFraction,
        double luxuryNeedsMetFraction,
        double electricitySpendingCredits,
        double unmetBasicElectricityKwh,
        HouseholdWellbeing wellbeing,
        HouseholdEmployment employment,
        HouseholdDurables durables,
        HouseholdWater water,
        HouseholdSkills skills
) {
    public HouseholdAccount(String bodyId, String systemId, String empireId, String raceId, String professionId,
            long headcount, double savingsCredits, double wageIncomeCredits, double welfareIncomeCredits,
            double incomeTaxPaidCredits, double marketSpendingCredits, Map<String, Double> unmetBasicKg,
            double secondaryNeedsMetFraction, double luxuryNeedsMetFraction, double electricitySpendingCredits,
            double unmetBasicElectricityKwh, HouseholdWellbeing wellbeing, HouseholdEmployment employment,
            HouseholdDurables durables, HouseholdWater water) {
        this(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits, wageIncomeCredits,
                welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits,
                unmetBasicElectricityKwh, wellbeing, employment, durables, water, null);
    }
    public HouseholdAccount(String bodyId, String systemId, String empireId, String raceId, String professionId,
            long headcount, double savingsCredits, double wageIncomeCredits, double welfareIncomeCredits,
            double incomeTaxPaidCredits, double marketSpendingCredits, Map<String, Double> unmetBasicKg,
            double secondaryNeedsMetFraction, double luxuryNeedsMetFraction, double electricitySpendingCredits,
            double unmetBasicElectricityKwh, HouseholdWellbeing wellbeing, HouseholdEmployment employment) {
        this(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits, wageIncomeCredits, welfareIncomeCredits,
                incomeTaxPaidCredits, marketSpendingCredits, unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction,
                electricitySpendingCredits, unmetBasicElectricityKwh, wellbeing, employment, HouseholdDurables.empty(), HouseholdWater.empty());
    }
    public HouseholdAccount(String bodyId, String systemId, String empireId, String raceId, String professionId,
            long headcount, double savingsCredits, double wageIncomeCredits, double welfareIncomeCredits,
            double incomeTaxPaidCredits, double marketSpendingCredits, Map<String, Double> unmetBasicKg,
            double secondaryNeedsMetFraction, double luxuryNeedsMetFraction, double electricitySpendingCredits,
            double unmetBasicElectricityKwh, HouseholdWellbeing wellbeing, HouseholdEmployment employment,
            HouseholdDurables durables) {
        this(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits, wageIncomeCredits, welfareIncomeCredits,
                incomeTaxPaidCredits, marketSpendingCredits, unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction,
                electricitySpendingCredits, unmetBasicElectricityKwh, wellbeing, employment, durables, HouseholdWater.empty());
    }
    public HouseholdAccount {
        Objects.requireNonNull(bodyId);
        Objects.requireNonNull(systemId);
        Objects.requireNonNull(empireId);
        Objects.requireNonNull(raceId);
        Objects.requireNonNull(professionId);
        if (headcount < 0 || !validCredits(savingsCredits) || !validCredits(wageIncomeCredits)
                || !validCredits(welfareIncomeCredits) || !validCredits(incomeTaxPaidCredits)
                || !validCredits(marketSpendingCredits)
                || !validCredits(electricitySpendingCredits)
                || !validCredits(unmetBasicElectricityKwh)
                || !validFraction(secondaryNeedsMetFraction) || !validFraction(luxuryNeedsMetFraction)) {
            throw new IllegalArgumentException("Invalid household counts, credits or need fulfillment");
        }
        unmetBasicKg = unmetBasicKg == null ? Map.of() : Map.copyOf(unmetBasicKg);
        wellbeing = wellbeing == null ? HouseholdWellbeing.healthy() : wellbeing;
        employment = employment == null ? HouseholdEmployment.none() : employment;
        durables = durables == null ? HouseholdDurables.empty() : durables;
        water = water == null ? HouseholdWater.empty() : water;
    }

    private static boolean validCredits(double credits) {
        return Double.isFinite(credits) && credits >= 0.0;
    }

    private static boolean validFraction(double fraction) {
        return Double.isFinite(fraction) && fraction >= 0.0 && fraction <= 1.0;
    }

    public String key() {
        return bodyId + "/" + raceId + "/" + professionId;
    }

    public HouseholdAccount withElectricitySettlement(double deliveredKwh, double spentCredits) {
        double requestedKwh = unmetBasicElectricityKwh;
        double electricityCoverage = requestedKwh <= 0.0 ? 1.0
                : Math.clamp(deliveredKwh / requestedKwh, 0.0, 1.0);
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount,
                Math.max(0.0, savingsCredits - spentCredits), wageIncomeCredits, welfareIncomeCredits,
                incomeTaxPaidCredits, marketSpendingCredits, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction,
                electricitySpendingCredits + spentCredits,
                Math.max(0.0, requestedKwh - deliveredKwh),
                wellbeing.settle(electricityCoverage, secondaryNeedsMetFraction,
                        luxuryNeedsMetFraction, employment.unemploymentPressure(), water.fulfillment(), water.sanitationCoverage()), employment, durables, water, skills);
    }

    public HouseholdAccount withResetAnnualShortfall() {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount,
                savingsCredits, wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits,
                marketSpendingCredits, unmetBasicKg, secondaryNeedsMetFraction,
                luxuryNeedsMetFraction, electricitySpendingCredits, unmetBasicElectricityKwh,
                wellbeing.resetAnnualShortfall(), employment, durables, water, skills);
    }

    public HouseholdAccount withDurables(HouseholdDurables value) {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits, unmetBasicElectricityKwh,
                wellbeing, employment, value, water, skills);
    }
    public HouseholdAccount withWater(HouseholdWater value) {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits, unmetBasicElectricityKwh,
                wellbeing, employment, durables, value, skills);
    }

    public HouseholdAccount withSkills(HouseholdSkills value) {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits, unmetBasicElectricityKwh,
                wellbeing, employment, durables, water, value);
    }

    public HouseholdAccount withSubsistenceOutcome(HouseholdSubsistence value) {
        long deaths = Math.min(headcount, value.deathsToday());
        double ratio = headcount <= 0 ? 0 : (double) (headcount - deaths) / headcount;
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount - deaths, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits, unmetBasicElectricityKwh,
                wellbeing.withNeedGroups(value, wellbeing.foodFulfillment()),
                new HouseholdEmployment((long) (employment.workingAge() * ratio), (long) (employment.publicWorkers() * ratio),
                        (long) (employment.industryWorkers() * ratio), employment.unemploymentPressure()), durables, water, skills);
    }
}
