package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.PhysicalUnitRounding;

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
        double serviceSpendingCredits,
        Map<String, Double> unmetBasicKg,
        double secondaryNeedsMetFraction,
        double luxuryNeedsMetFraction,
        double electricitySpendingCredits,
        double unmetBasicElectricityKwh,
        HouseholdWellbeing wellbeing,
        HouseholdEmployment employment,
        HouseholdDurables durables,
        HouseholdWater water,
        HouseholdSkills skills,
        double welfareClaimCredits,
        double transportSpendingCredits,
        double selfEmploymentIncomeCredits,
        HouseholdFoodPantry foodPantry,
        HouseholdArtisanInventory artisanInventory,
        HouseholdIncomeStatus incomeStatus
) {
    public HouseholdAccount(String bodyId, String systemId, String empireId, String raceId, String professionId,
            long headcount, double savingsCredits, double wageIncomeCredits, double welfareIncomeCredits,
            double incomeTaxPaidCredits, double marketSpendingCredits, double serviceSpendingCredits,
            Map<String, Double> unmetBasicKg, double secondaryNeedsMetFraction, double luxuryNeedsMetFraction,
            double electricitySpendingCredits, double unmetBasicElectricityKwh, HouseholdWellbeing wellbeing,
            HouseholdEmployment employment, HouseholdDurables durables, HouseholdWater water,
            HouseholdSkills skills, double welfareClaimCredits, double transportSpendingCredits,
            double selfEmploymentIncomeCredits, HouseholdFoodPantry foodPantry,
            HouseholdArtisanInventory artisanInventory) {
        this(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits, wageIncomeCredits,
                welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, serviceSpendingCredits,
                unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits,
                unmetBasicElectricityKwh, wellbeing, employment, durables, water, skills, welfareClaimCredits,
                transportSpendingCredits, selfEmploymentIncomeCredits, foodPantry, artisanInventory,
                HouseholdIncomeStatus.starting(professionId));
    }
    public HouseholdAccount(String bodyId, String systemId, String empireId, String raceId, String professionId,
            long headcount, double savingsCredits, double wageIncomeCredits, double welfareIncomeCredits,
            double incomeTaxPaidCredits, double marketSpendingCredits, double serviceSpendingCredits,
            Map<String, Double> unmetBasicKg, double secondaryNeedsMetFraction, double luxuryNeedsMetFraction,
            double electricitySpendingCredits, double unmetBasicElectricityKwh, HouseholdWellbeing wellbeing,
            HouseholdEmployment employment, HouseholdDurables durables, HouseholdWater water,
            HouseholdSkills skills, double welfareClaimCredits, double transportSpendingCredits,
            double selfEmploymentIncomeCredits, HouseholdFoodPantry foodPantry) {
        this(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits, wageIncomeCredits,
                welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, serviceSpendingCredits,
                unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits,
                unmetBasicElectricityKwh, wellbeing, employment, durables, water, skills, welfareClaimCredits,
                transportSpendingCredits, selfEmploymentIncomeCredits, foodPantry,
                HouseholdArtisanInventory.empty());
    }
    public HouseholdAccount(String bodyId, String systemId, String empireId, String raceId, String professionId,
            long headcount, double savingsCredits, double wageIncomeCredits, double welfareIncomeCredits,
            double incomeTaxPaidCredits, double marketSpendingCredits, double serviceSpendingCredits,
            Map<String, Double> unmetBasicKg, double secondaryNeedsMetFraction, double luxuryNeedsMetFraction,
            double electricitySpendingCredits, double unmetBasicElectricityKwh, HouseholdWellbeing wellbeing,
            HouseholdEmployment employment, HouseholdDurables durables, HouseholdWater water,
            HouseholdSkills skills, double welfareClaimCredits, double transportSpendingCredits,
            double selfEmploymentIncomeCredits) {
        this(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits, wageIncomeCredits,
                welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, serviceSpendingCredits,
                unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits,
                unmetBasicElectricityKwh, wellbeing, employment, durables, water, skills, welfareClaimCredits,
                transportSpendingCredits, selfEmploymentIncomeCredits, HouseholdFoodPantry.empty(),
                HouseholdArtisanInventory.empty());
    }
    public HouseholdAccount(String bodyId, String systemId, String empireId, String raceId, String professionId,
            long headcount, double savingsCredits, double wageIncomeCredits, double welfareIncomeCredits,
            double incomeTaxPaidCredits, double marketSpendingCredits, double serviceSpendingCredits,
            Map<String, Double> unmetBasicKg, double secondaryNeedsMetFraction, double luxuryNeedsMetFraction,
            double electricitySpendingCredits, double unmetBasicElectricityKwh, HouseholdWellbeing wellbeing,
            HouseholdEmployment employment, HouseholdDurables durables, HouseholdWater water,
            HouseholdSkills skills, double welfareClaimCredits, double transportSpendingCredits) {
        this(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits, wageIncomeCredits,
                welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, serviceSpendingCredits,
                unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits,
                unmetBasicElectricityKwh, wellbeing, employment, durables, water, skills, welfareClaimCredits,
                transportSpendingCredits, 0.0);
    }
    public HouseholdAccount(String bodyId, String systemId, String empireId, String raceId, String professionId,
            long headcount, double savingsCredits, double wageIncomeCredits, double welfareIncomeCredits,
            double incomeTaxPaidCredits, double marketSpendingCredits, double serviceSpendingCredits,
            Map<String, Double> unmetBasicKg, double secondaryNeedsMetFraction, double luxuryNeedsMetFraction,
            double electricitySpendingCredits, double unmetBasicElectricityKwh, HouseholdWellbeing wellbeing,
            HouseholdEmployment employment, HouseholdDurables durables, HouseholdWater water,
            HouseholdSkills skills, double welfareClaimCredits) {
        this(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits, wageIncomeCredits,
                welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, serviceSpendingCredits,
                unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits,
                unmetBasicElectricityKwh, wellbeing, employment, durables, water, skills, welfareClaimCredits, 0.0, 0.0);
    }
    public HouseholdAccount(String bodyId, String systemId, String empireId, String raceId, String professionId,
            long headcount, double savingsCredits, double wageIncomeCredits, double welfareIncomeCredits,
            double incomeTaxPaidCredits, double marketSpendingCredits, double serviceSpendingCredits,
            Map<String, Double> unmetBasicKg, double secondaryNeedsMetFraction, double luxuryNeedsMetFraction,
            double electricitySpendingCredits, double unmetBasicElectricityKwh, HouseholdWellbeing wellbeing,
            HouseholdEmployment employment, HouseholdDurables durables, HouseholdWater water, HouseholdSkills skills) {
        this(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits, wageIncomeCredits,
                welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, serviceSpendingCredits,
                unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits,
                unmetBasicElectricityKwh, wellbeing, employment, durables, water, skills, welfareIncomeCredits);
    }

    public HouseholdAccount(String bodyId, String systemId, String empireId, String raceId, String professionId,
            long headcount, double savingsCredits, double wageIncomeCredits, double welfareIncomeCredits,
            double incomeTaxPaidCredits, double marketSpendingCredits, Map<String, Double> unmetBasicKg,
            double secondaryNeedsMetFraction, double luxuryNeedsMetFraction, double electricitySpendingCredits,
            double unmetBasicElectricityKwh, HouseholdWellbeing wellbeing, HouseholdEmployment employment,
            HouseholdDurables durables, HouseholdWater water, HouseholdSkills skills) {
        this(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits, wageIncomeCredits,
                welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, 0.0, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits,
                unmetBasicElectricityKwh, wellbeing, employment, durables, water, skills);
    }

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
                || !validCredits(marketSpendingCredits) || !validCredits(serviceSpendingCredits)
                || !validCredits(welfareClaimCredits) || !validCredits(transportSpendingCredits)
                || !Double.isFinite(selfEmploymentIncomeCredits)
                || transportSpendingCredits > serviceSpendingCredits + 1e-7
                || !validCredits(electricitySpendingCredits)
                || !validCredits(unmetBasicElectricityKwh)
                || !validFraction(secondaryNeedsMetFraction) || !validFraction(luxuryNeedsMetFraction)) {
            throw new IllegalArgumentException("Invalid household counts, credits or need fulfillment: "
                    + "headcount=" + headcount + ", savings=" + savingsCredits
                    + ", wages=" + wageIncomeCredits + ", welfare=" + welfareIncomeCredits
                    + ", tax=" + incomeTaxPaidCredits + ", marketSpend=" + marketSpendingCredits
                    + ", serviceSpend=" + serviceSpendingCredits + ", welfareClaim=" + welfareClaimCredits
                    + ", transportSpend=" + transportSpendingCredits
                    + ", selfEmploymentIncome=" + selfEmploymentIncomeCredits
                    + ", electricitySpend=" + electricitySpendingCredits
                    + ", unmetElectricity=" + unmetBasicElectricityKwh
                    + ", secondaryNeeds=" + secondaryNeedsMetFraction
                    + ", luxuryNeeds=" + luxuryNeedsMetFraction);
        }
        unmetBasicKg = PhysicalUnitRounding.kilograms(unmetBasicKg).entrySet().stream()
                .filter(entry -> entry.getValue() > 0.0)
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        wellbeing = wellbeing == null ? HouseholdWellbeing.healthy() : wellbeing;
        employment = employment == null ? HouseholdEmployment.none() : employment;
        durables = durables == null ? HouseholdDurables.empty() : durables;
        water = water == null ? HouseholdWater.empty() : water;
        foodPantry = foodPantry == null ? HouseholdFoodPantry.empty() : foodPantry;
        artisanInventory = artisanInventory == null ? HouseholdArtisanInventory.empty() : artisanInventory;
        incomeStatus = incomeStatus == null ? HouseholdIncomeStatus.starting(professionId) : incomeStatus;
    }

    private static boolean validCredits(double credits) {
        return Double.isFinite(credits) && credits >= 0.0;
    }

    private static boolean validFraction(double fraction) {
        return Double.isFinite(fraction) && fraction >= 0.0 && fraction <= 1.0;
    }

    public String key() {
        return key(bodyId, raceId, professionId, incomeStratum());
    }

    public static String key(String bodyId, String raceId, String professionId, String incomeStratum) {
        return bodyId + "/" + raceId + "/" + professionId + "/" + incomeStratum;
    }

    public String incomeStratum() { return incomeStatus.stratumId(); }

    /** Total dividend cash credited to this cohort on its most recently recorded day. */
    public double dividendIncomeCredits() { return incomeStatus.dividendIncomeCredits(); }

    public HouseholdAccount recordIncome(long turn, double disposableIncomePerResidentCredits) {
        return withIncomeStatus(incomeStatus.record(turn, disposableIncomePerResidentCredits));
    }

    public HouseholdAccount recordIncome(long turn, double disposableIncomePerResidentCredits,
                                         double taxableIncomePerResidentCredits) {
        return withIncomeStatus(incomeStatus.record(turn, disposableIncomePerResidentCredits,
                taxableIncomePerResidentCredits));
    }

    public HouseholdAccount recordIncome(long turn, double disposableIncomePerResidentCredits,
            double taxableIncomePerResidentCredits, double dividendIncomeCredits) {
        return withIncomeStatus(incomeStatus.record(turn, disposableIncomePerResidentCredits,
                taxableIncomePerResidentCredits, dividendIncomeCredits));
    }

    public HouseholdAccount recordIncome(long turn, double disposableIncomePerResidentCredits,
            double taxableIncomePerResidentCredits, double dividendIncomeCredits,
            double preWelfareIncomePerResidentCredits) {
        return withIncomeStatus(incomeStatus.record(turn, disposableIncomePerResidentCredits,
                taxableIncomePerResidentCredits, dividendIncomeCredits, preWelfareIncomePerResidentCredits));
    }

    public HouseholdAccount recordIncome(long turn, double disposableIncomePerResidentCredits,
            double taxableIncomePerResidentCredits, double dividendIncomeCredits,
            double preWelfareIncomePerResidentCredits, double savingsPerResidentCredits) {
        return withIncomeStatus(incomeStatus.record(turn, disposableIncomePerResidentCredits,
                taxableIncomePerResidentCredits, dividendIncomeCredits, preWelfareIncomePerResidentCredits,
                savingsPerResidentCredits));
    }

    public HouseholdAccount withIncomeStatus(HouseholdIncomeStatus value) {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits,
                serviceSpendingCredits, unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction,
                electricitySpendingCredits, unmetBasicElectricityKwh, wellbeing, employment, durables, water,
                skills, welfareClaimCredits, transportSpendingCredits, selfEmploymentIncomeCredits,
                foodPantry, artisanInventory, value);
    }

    public HouseholdAccount withElectricitySettlement(double deliveredKwh, double spentCredits) {
        var policy = HouseholdWaterPolicy.load();
        return withElectricitySettlement(deliveredKwh, spentCredits,
                policy.sanitationWellbeingPenalty(), policy.sanitationHealthStress());
    }

    public HouseholdAccount withElectricitySettlement(double deliveredKwh, double spentCredits,
                                                       double sanitationWellbeingPenalty,
                                                       double sanitationHealthStress) {
        return withElectricitySettlement(unmetBasicElectricityKwh, deliveredKwh, spentCredits,
                sanitationWellbeingPenalty, sanitationHealthStress);
    }

    public HouseholdAccount withElectricitySettlement(double requestedKwh, double deliveredKwh,
                                                       double spentCredits,
                                                       double sanitationWellbeingPenalty,
                                                       double sanitationHealthStress) {
        requestedKwh = Math.max(0.0, requestedKwh);
        double electricityCoverage = requestedKwh <= 0.0 ? 1.0
                : Math.clamp(deliveredKwh / requestedKwh, 0.0, 1.0);
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount,
                Math.max(0.0, savingsCredits - spentCredits), wageIncomeCredits, welfareIncomeCredits,
                incomeTaxPaidCredits, marketSpendingCredits, serviceSpendingCredits, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction,
                electricitySpendingCredits + spentCredits,
                Math.max(0.0, requestedKwh - deliveredKwh),
                wellbeing.settle(electricityCoverage, secondaryNeedsMetFraction,
                        luxuryNeedsMetFraction, employment.unemploymentPressure(), water.fulfillment(),
                        water.sanitationCoverage(), sanitationWellbeingPenalty, sanitationHealthStress),
                employment, durables, water, skills, welfareClaimCredits, transportSpendingCredits,
                selfEmploymentIncomeCredits, foodPantry, artisanInventory, incomeStatus);
    }

    public HouseholdAccount withUnmetBasicElectricityKwh(double unmetKwh) {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits,
                serviceSpendingCredits, unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction,
                electricitySpendingCredits, unmetKwh, wellbeing, employment, durables, water, skills,
                welfareClaimCredits, transportSpendingCredits, selfEmploymentIncomeCredits, foodPantry,
                artisanInventory, incomeStatus);
    }

    public HouseholdAccount withResetAnnualShortfall() {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount,
                savingsCredits, wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits,
                marketSpendingCredits, serviceSpendingCredits, unmetBasicKg, secondaryNeedsMetFraction,
                luxuryNeedsMetFraction, electricitySpendingCredits, unmetBasicElectricityKwh,
                wellbeing.resetAnnualShortfall(), employment, durables, water, skills, welfareClaimCredits,
                transportSpendingCredits, selfEmploymentIncomeCredits, foodPantry, artisanInventory, incomeStatus);
    }

    public HouseholdAccount withMonthlySanitationCoping(boolean enclosedEnvironment) {
        var policy = HouseholdWaterPolicy.load();
        double disposalFraction = enclosedEnvironment ? 0.0
                : policy.monthlyUnmanagedWastewaterDisposalFraction();
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits,
                serviceSpendingCredits, unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction,
                electricitySpendingCredits, unmetBasicElectricityKwh,
                wellbeing.recoverSanitationBurdenMonthly(), employment, durables,
                water.disposeUnmanagedWastewater(disposalFraction), skills, welfareClaimCredits,
                transportSpendingCredits, selfEmploymentIncomeCredits, foodPantry, artisanInventory, incomeStatus);
    }

    public HouseholdAccount withDurables(HouseholdDurables value) {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, serviceSpendingCredits, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits, unmetBasicElectricityKwh,
                wellbeing, employment, value, water, skills, welfareClaimCredits, transportSpendingCredits,
                selfEmploymentIncomeCredits, foodPantry, artisanInventory, incomeStatus);
    }

    public HouseholdAccount withSavingsCredits(double credits) {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, credits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits,
                serviceSpendingCredits, unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction,
                electricitySpendingCredits, unmetBasicElectricityKwh, wellbeing, employment, durables, water,
                skills, welfareClaimCredits, transportSpendingCredits, selfEmploymentIncomeCredits, foodPantry, artisanInventory, incomeStatus);
    }
    public HouseholdAccount withWater(HouseholdWater value) {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, serviceSpendingCredits, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits, unmetBasicElectricityKwh,
                wellbeing, employment, durables, value, skills, welfareClaimCredits, transportSpendingCredits,
                selfEmploymentIncomeCredits, foodPantry, artisanInventory, incomeStatus);
    }

    public HouseholdAccount withSkills(HouseholdSkills value) {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, serviceSpendingCredits, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits, unmetBasicElectricityKwh,
                wellbeing, employment, durables, water, value, welfareClaimCredits, transportSpendingCredits,
                selfEmploymentIncomeCredits, foodPantry, artisanInventory, incomeStatus);
    }

    public HouseholdAccount withSubsistenceOutcome(HouseholdSubsistence value) {
        long deaths = Math.min(headcount, value.deathsToday());
        double ratio = headcount <= 0 ? 0 : (double) (headcount - deaths) / headcount;
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount - deaths, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits, serviceSpendingCredits, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits, unmetBasicElectricityKwh,
                wellbeing.withNeedGroups(value, wellbeing.foodFulfillment()),
                employment.scaledToPopulation(ratio),
                durables, water, skills, welfareClaimCredits, transportSpendingCredits,
                selfEmploymentIncomeCredits, foodPantry, artisanInventory, incomeStatus);
    }

    public HouseholdAccount withServiceSpendingCredits(double credits) {
        if (!validCredits(credits) || credits > savingsCredits + 1e-7)
            throw new IllegalArgumentException("Invalid household service spending");
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount,
                Math.max(0, savingsCredits - credits), wageIncomeCredits, welfareIncomeCredits,
                incomeTaxPaidCredits, marketSpendingCredits, credits, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits,
                unmetBasicElectricityKwh, wellbeing, employment, durables, water, skills, welfareClaimCredits,
                transportSpendingCredits, selfEmploymentIncomeCredits, foodPantry, artisanInventory, incomeStatus);
    }

    public HouseholdAccount withAdditionalServiceSpendingCredits(double credits) {
        if (!validCredits(credits) || credits > savingsCredits + 1e-7)
            throw new IllegalArgumentException("Invalid additional household service spending");
        if (credits <= 0) return this;
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount,
                Math.max(0, savingsCredits - credits), wageIncomeCredits, welfareIncomeCredits,
                incomeTaxPaidCredits, marketSpendingCredits, serviceSpendingCredits + credits, unmetBasicKg,
                secondaryNeedsMetFraction, luxuryNeedsMetFraction, electricitySpendingCredits,
                unmetBasicElectricityKwh, wellbeing, employment, durables, water, skills, welfareClaimCredits,
                transportSpendingCredits, selfEmploymentIncomeCredits, foodPantry, artisanInventory, incomeStatus);
    }

    public HouseholdAccount withTransportSpendingCredits(double credits) {
        if (!validCredits(credits) || credits > serviceSpendingCredits + 1e-7)
            throw new IllegalArgumentException("Invalid household transport spending");
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits,
                serviceSpendingCredits, unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction,
                electricitySpendingCredits, unmetBasicElectricityKwh, wellbeing, employment, durables, water,
                skills, welfareClaimCredits, credits, selfEmploymentIncomeCredits, foodPantry, artisanInventory, incomeStatus);
    }

    public HouseholdAccount withSelfEmploymentIncomeCredits(double credits) {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits,
                serviceSpendingCredits, unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction,
                electricitySpendingCredits, unmetBasicElectricityKwh, wellbeing, employment, durables, water,
                skills, welfareClaimCredits, transportSpendingCredits, credits, foodPantry, artisanInventory, incomeStatus);
    }

    public HouseholdAccount withFoodPantry(HouseholdFoodPantry value) {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits,
                serviceSpendingCredits, unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction,
                electricitySpendingCredits, unmetBasicElectricityKwh, wellbeing, employment, durables, water,
                skills, welfareClaimCredits, transportSpendingCredits, selfEmploymentIncomeCredits, value,
                artisanInventory, incomeStatus);
    }

    public HouseholdAccount withArtisanInventory(HouseholdArtisanInventory value) {
        return new HouseholdAccount(bodyId, systemId, empireId, raceId, professionId, headcount, savingsCredits,
                wageIncomeCredits, welfareIncomeCredits, incomeTaxPaidCredits, marketSpendingCredits,
                serviceSpendingCredits, unmetBasicKg, secondaryNeedsMetFraction, luxuryNeedsMetFraction,
                electricitySpendingCredits, unmetBasicElectricityKwh, wellbeing, employment, durables, water,
                skills, welfareClaimCredits, transportSpendingCredits, selfEmploymentIncomeCredits, foodPantry,
                value, incomeStatus);
    }
}
