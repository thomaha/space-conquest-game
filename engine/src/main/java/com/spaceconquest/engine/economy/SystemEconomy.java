package com.spaceconquest.engine.economy;

/**
 * Immutable snapshot of the public economic state and sector allocations for a solar system.
 * Governs Education, Law and order, Health and welfare, Infrastructure and Planetary militias.
 * The signed empire contribution rate is a fraction of the daily public budget.
 */
public record SystemEconomy(
        String systemId,
        String empireId,
        double educationAllocation,
        double lawAndOrderAllocation,
        double healthAndWelfareAllocation,
        double infrastructureAllocation,
        double planetaryMilitiasAllocation,
        double totalBudgetCredits,
        double accumulatedMilitiaInvestment,
        double educationLevel,
        double lawAndOrderLevel,
        double healthAndWelfareLevel,
        double infrastructureLevel,
        double planetaryMilitiaLevel,
        long employedTeachers,
        long employedScientists,
        long employedPolice,
        long employedMedics,
        long employedEngineers,
        long employedTechnicians,
        long employedSoldiers,
        long recruitableSoldiers,
        double taxRate,
        double empireContributionRate,
        double budgetCreditsPerResident
) {
    public SystemEconomy(String systemId, String empireId, double educationAllocation, double lawAndOrderAllocation,
            double healthAndWelfareAllocation, double infrastructureAllocation, double planetaryMilitiasAllocation,
            double totalBudgetCredits, double accumulatedMilitiaInvestment, double educationLevel,
            double lawAndOrderLevel, double healthAndWelfareLevel, double infrastructureLevel,
            double planetaryMilitiaLevel, long employedTeachers, long employedScientists, long employedPolice,
            long employedMedics, long employedEngineers, long employedTechnicians, long employedSoldiers,
            long recruitableSoldiers, double taxRate, double empireContributionRate) {
        this(systemId, empireId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                infrastructureAllocation, planetaryMilitiasAllocation, totalBudgetCredits, accumulatedMilitiaInvestment,
                educationLevel, lawAndOrderLevel, healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel,
                employedTeachers, employedScientists, employedPolice, employedMedics, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, taxRate, empireContributionRate, -1.0);
    }

    public SystemEconomy(
            String systemId, String empireId,
            double educationAllocation, double lawAndOrderAllocation, double healthAndWelfareAllocation,
            double infrastructureAllocation, double planetaryMilitiasAllocation, double totalBudgetCredits,
            double accumulatedMilitiaInvestment, double educationLevel, double lawAndOrderLevel,
            double healthAndWelfareLevel, double infrastructureLevel, double planetaryMilitiaLevel,
            long employedTeachers, long employedScientists, long employedPolice, long employedMedics,
            long employedEngineers, long employedTechnicians, long employedSoldiers, long recruitableSoldiers,
            double taxRate
    ) {
        this(systemId, empireId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                infrastructureAllocation, planetaryMilitiasAllocation, totalBudgetCredits,
                accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel, healthAndWelfareLevel,
                infrastructureLevel, planetaryMilitiaLevel, employedTeachers, employedScientists,
                employedPolice, employedMedics, employedEngineers, employedTechnicians, employedSoldiers,
                recruitableSoldiers, taxRate, 0.0, -1.0);
    }

    public double budgetAtPopulation(long population) {
        if (budgetCreditsPerResident < 0.0) return totalBudgetCredits;
        double residentRate = budgetCreditsPerResident == 0.0 && totalBudgetCredits > 0.0
                ? SystemEconomyBudgetPolicy.load().defaultDailyCreditsPerResident()
                : budgetCreditsPerResident;
        return residentRate * Math.max(0, population);
    }

    public SystemEconomy withBudgetAtPopulation(double budgetCredits, long population) {
        double rate = population <= 0 ? 0.0 : Math.max(0.0, budgetCredits) / population;
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                Math.max(0.0, budgetCredits), accumulatedMilitiaInvestment, educationLevel,
                lawAndOrderLevel, healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel,
                employedTeachers, employedScientists, employedPolice, employedMedics, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, taxRate, empireContributionRate, rate);
    }

    public SystemEconomy withEmpireContributionRate(double rate) {
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                totalBudgetCredits, accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel,
                healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel, employedTeachers,
                employedScientists, employedPolice, employedMedics, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, taxRate, rate, budgetCreditsPerResident);
    }

    public SystemEconomy withAccumulatedMilitiaInvestment(double investment) {
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                totalBudgetCredits, investment, educationLevel, lawAndOrderLevel,
                healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel, employedTeachers,
                employedScientists, employedPolice, employedMedics, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, taxRate, empireContributionRate,
                budgetCreditsPerResident);
    }

    public SystemEconomy withServiceLevels(double education, double law, double health, double infrastructure, double militia) {
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                infrastructureAllocation, planetaryMilitiasAllocation, totalBudgetCredits, accumulatedMilitiaInvestment,
                education, law, health, infrastructure, militia, employedTeachers, employedScientists, employedPolice,
                employedMedics, employedEngineers, employedTechnicians, employedSoldiers, recruitableSoldiers,
                taxRate, empireContributionRate, budgetCreditsPerResident);
    }

    public static SystemEconomy createDefault(String systemId, String empireId, long population) {
        double budgetRate = SystemEconomyBudgetPolicy.load().defaultDailyCreditsPerResident();
        double defaultBudget = Math.max(0, population) * budgetRate;
        return new SystemEconomy(
                systemId,
                empireId,
                0.20, 0.20, 0.20, 0.20, 0.20,
                defaultBudget,
                5000.0,
                1.0, 1.0, 1.0, 1.0, 1.0,
                staff(population, 0.0005), staff(population, 0.0003), staff(population, 0.0008),
                staff(population, 0.0004), staff(population, 0.0010), staff(population, 0.0015),
                staff(population, 0.0012), staff(population, 0.0050), 0.10, 0.0, budgetRate
        );
    }

    private static long staff(long population, double share) {
        return Math.max(0, Math.round(Math.max(0, population) * share));
    }
}
