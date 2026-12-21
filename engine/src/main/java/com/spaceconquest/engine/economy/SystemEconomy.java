package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;

/**
 * Immutable snapshot of the public economic state and sector allocations for a solar system.
 * Governs education, law and order, health services, welfare, general public services,
 * infrastructure and planetary militias.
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
        long employedMedicalWorkers,
        long employedEngineers,
        long employedTechnicians,
        long employedSoldiers,
        long recruitableSoldiers,
        double taxRate,
        double middleTaxRate,
        double highTaxRate,
        double empireContributionRate,
        double budgetCreditsPerResident,
        Double householdServiceRequirementShare,
        double welfareAllocation,
        double publicServicesAllocation,
        Double publicTransportShare,
        Double transportBiofuelShare
) {
    public SystemEconomy {
        validateTaxRate(taxRate);
        validateTaxRate(middleTaxRate);
        validateTaxRate(highTaxRate);
        if (middleTaxRate < taxRate || highTaxRate < middleTaxRate)
            throw new IllegalArgumentException("Personal tax rates must not decrease at higher income bands");
        householdServiceRequirementShare = householdServiceRequirementShare == null
                ? ServiceSectorPolicy.load().householdServiceRequirementShare()
                : householdServiceRequirementShare;
        if (!Double.isFinite(householdServiceRequirementShare)
                || householdServiceRequirementShare < 0.0 || householdServiceRequirementShare > 1.0) {
            throw new IllegalArgumentException("Invalid household service requirement share");
        }
        publicTransportShare = publicTransportShare == null
                ? PlanetaryTransportPolicy.publicTransportShare() : publicTransportShare;
        if (!Double.isFinite(publicTransportShare) || publicTransportShare < 0.0 || publicTransportShare > 1.0)
            throw new IllegalArgumentException("Invalid public transport share");
        transportBiofuelShare = transportBiofuelShare == null
                ? PlanetaryTransportPolicy.referenceBiofuelShare() : transportBiofuelShare;
        if (!Double.isFinite(transportBiofuelShare) || transportBiofuelShare < 0.0 || transportBiofuelShare > 1.0)
            throw new IllegalArgumentException("Invalid transport biofuel share");
    }

    public SystemEconomy(String systemId, String empireId, double educationAllocation,
            double lawAndOrderAllocation, double healthAndWelfareAllocation, double infrastructureAllocation,
            double planetaryMilitiasAllocation, double totalBudgetCredits, double accumulatedMilitiaInvestment,
            double educationLevel, double lawAndOrderLevel, double healthAndWelfareLevel,
            double infrastructureLevel, double planetaryMilitiaLevel, long employedTeachers,
            long employedScientists, long employedPolice, long employedMedicalWorkers, long employedEngineers,
            long employedTechnicians, long employedSoldiers, long recruitableSoldiers, double taxRate,
            double empireContributionRate, double budgetCreditsPerResident, Double householdServiceRequirementShare,
            double welfareAllocation, double publicServicesAllocation, Double publicTransportShare,
            Double transportBiofuelShare) {
        this(systemId, empireId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                infrastructureAllocation, planetaryMilitiasAllocation, totalBudgetCredits, accumulatedMilitiaInvestment,
                educationLevel, lawAndOrderLevel, healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel,
                employedTeachers, employedScientists, employedPolice, employedMedicalWorkers, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, taxRate, taxRate, taxRate,
                empireContributionRate, budgetCreditsPerResident, householdServiceRequirementShare,
                welfareAllocation, publicServicesAllocation, publicTransportShare, transportBiofuelShare);
    }

    public SystemEconomy(String systemId, String empireId, double educationAllocation,
            double lawAndOrderAllocation, double healthAndWelfareAllocation, double infrastructureAllocation,
            double planetaryMilitiasAllocation, double totalBudgetCredits, double accumulatedMilitiaInvestment,
            double educationLevel, double lawAndOrderLevel, double healthAndWelfareLevel,
            double infrastructureLevel, double planetaryMilitiaLevel, long employedTeachers,
            long employedScientists, long employedPolice, long employedMedicalWorkers, long employedEngineers,
            long employedTechnicians, long employedSoldiers, long recruitableSoldiers, double taxRate,
            double empireContributionRate, double budgetCreditsPerResident, Double householdServiceRequirementShare,
            double welfareAllocation, double publicServicesAllocation, Double publicTransportShare) {
        this(systemId, empireId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                infrastructureAllocation, planetaryMilitiasAllocation, totalBudgetCredits, accumulatedMilitiaInvestment,
                educationLevel, lawAndOrderLevel, healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel,
                employedTeachers, employedScientists, employedPolice, employedMedicalWorkers, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, taxRate, empireContributionRate,
                budgetCreditsPerResident, householdServiceRequirementShare, welfareAllocation, publicServicesAllocation,
                publicTransportShare, PlanetaryTransportPolicy.referenceBiofuelShare());
    }

    public SystemEconomy(String systemId, String empireId, double educationAllocation,
            double lawAndOrderAllocation, double healthAndWelfareAllocation, double infrastructureAllocation,
            double planetaryMilitiasAllocation, double totalBudgetCredits, double accumulatedMilitiaInvestment,
            double educationLevel, double lawAndOrderLevel, double healthAndWelfareLevel,
            double infrastructureLevel, double planetaryMilitiaLevel, long employedTeachers,
            long employedScientists, long employedPolice, long employedMedicalWorkers, long employedEngineers,
            long employedTechnicians, long employedSoldiers, long recruitableSoldiers, double taxRate,
            double empireContributionRate, double budgetCreditsPerResident, Double householdServiceRequirementShare,
            double welfareAllocation, double publicServicesAllocation) {
        this(systemId, empireId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                infrastructureAllocation, planetaryMilitiasAllocation, totalBudgetCredits, accumulatedMilitiaInvestment,
                educationLevel, lawAndOrderLevel, healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel,
                employedTeachers, employedScientists, employedPolice, employedMedicalWorkers, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, taxRate, empireContributionRate,
                budgetCreditsPerResident, householdServiceRequirementShare, welfareAllocation,
                publicServicesAllocation, PlanetaryTransportPolicy.publicTransportShare());
    }

    public SystemEconomy(String systemId, String empireId, double educationAllocation,
            double lawAndOrderAllocation, double healthAndWelfareAllocation, double infrastructureAllocation,
            double planetaryMilitiasAllocation, double totalBudgetCredits, double accumulatedMilitiaInvestment,
            double educationLevel, double lawAndOrderLevel, double healthAndWelfareLevel,
            double infrastructureLevel, double planetaryMilitiaLevel, long employedTeachers,
            long employedScientists, long employedPolice, long employedMedicalWorkers, long employedEngineers,
            long employedTechnicians, long employedSoldiers, long recruitableSoldiers, double taxRate,
            double empireContributionRate, double budgetCreditsPerResident, Double householdServiceRequirementShare) {
        this(systemId, empireId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                infrastructureAllocation, planetaryMilitiasAllocation, totalBudgetCredits,
                accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel, healthAndWelfareLevel,
                infrastructureLevel, planetaryMilitiaLevel, employedTeachers, employedScientists, employedPolice,
                employedMedicalWorkers, employedEngineers, employedTechnicians, employedSoldiers,
                recruitableSoldiers, taxRate, empireContributionRate, budgetCreditsPerResident,
                householdServiceRequirementShare, healthAndWelfareAllocation, healthAndWelfareAllocation);
    }

    public SystemEconomy(String systemId, String empireId, double educationAllocation,
            double lawAndOrderAllocation, double healthAndWelfareAllocation, double infrastructureAllocation,
            double planetaryMilitiasAllocation, double totalBudgetCredits, double accumulatedMilitiaInvestment,
            double educationLevel, double lawAndOrderLevel, double healthAndWelfareLevel,
            double infrastructureLevel, double planetaryMilitiaLevel, long employedTeachers,
            long employedScientists, long employedPolice, long employedMedicalWorkers, long employedEngineers,
            long employedTechnicians, long employedSoldiers, long recruitableSoldiers, double taxRate,
            double empireContributionRate, double budgetCreditsPerResident, Double householdServiceRequirementShare,
            double welfareAllocation) {
        this(systemId, empireId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                infrastructureAllocation, planetaryMilitiasAllocation, totalBudgetCredits,
                accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel, healthAndWelfareLevel,
                infrastructureLevel, planetaryMilitiaLevel, employedTeachers, employedScientists, employedPolice,
                employedMedicalWorkers, employedEngineers, employedTechnicians, employedSoldiers,
                recruitableSoldiers, taxRate, empireContributionRate, budgetCreditsPerResident,
                householdServiceRequirementShare, welfareAllocation, healthAndWelfareAllocation);
    }

    public SystemEconomy(String systemId, String empireId, double educationAllocation, double lawAndOrderAllocation,
            double healthAndWelfareAllocation, double infrastructureAllocation, double planetaryMilitiasAllocation,
            double totalBudgetCredits, double accumulatedMilitiaInvestment, double educationLevel,
            double lawAndOrderLevel, double healthAndWelfareLevel, double infrastructureLevel,
            double planetaryMilitiaLevel, long employedTeachers, long employedScientists, long employedPolice,
            long employedMedicalWorkers, long employedEngineers, long employedTechnicians, long employedSoldiers,
            long recruitableSoldiers, double taxRate, double empireContributionRate) {
        this(systemId, empireId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                infrastructureAllocation, planetaryMilitiasAllocation, totalBudgetCredits, accumulatedMilitiaInvestment,
                educationLevel, lawAndOrderLevel, healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel,
                employedTeachers, employedScientists, employedPolice, employedMedicalWorkers, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, taxRate, empireContributionRate, -1.0,
                ServiceSectorPolicy.load().householdServiceRequirementShare());
    }

    public SystemEconomy(
            String systemId, String empireId,
            double educationAllocation, double lawAndOrderAllocation, double healthAndWelfareAllocation,
            double infrastructureAllocation, double planetaryMilitiasAllocation, double totalBudgetCredits,
            double accumulatedMilitiaInvestment, double educationLevel, double lawAndOrderLevel,
            double healthAndWelfareLevel, double infrastructureLevel, double planetaryMilitiaLevel,
            long employedTeachers, long employedScientists, long employedPolice, long employedMedicalWorkers,
            long employedEngineers, long employedTechnicians, long employedSoldiers, long recruitableSoldiers,
            double taxRate
    ) {
        this(systemId, empireId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                infrastructureAllocation, planetaryMilitiasAllocation, totalBudgetCredits,
                accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel, healthAndWelfareLevel,
                infrastructureLevel, planetaryMilitiaLevel, employedTeachers, employedScientists,
                employedPolice, employedMedicalWorkers, employedEngineers, employedTechnicians, employedSoldiers,
                recruitableSoldiers, taxRate, 0.0, -1.0,
                ServiceSectorPolicy.load().householdServiceRequirementShare());
    }

    public double budgetAtPopulation(long population) {
        return PublicSectorBudgetRequirements.forPopulation(population, householdServiceRequirementShare,
                publicTransportShare, transportBiofuelShare).fundedTotal(this);
    }

    public double budget(GameState state) {
        long population = SystemEconomyPopulation.count(state, systemId);
        return PublicSectorBudgetRequirements.forSystem(state, systemId, empireId, population,
                householdServiceRequirementShare, publicTransportShare, transportBiofuelShare).fundedTotal(this);
    }

    public double sectorBudgetAtPopulation(long population, String sector) {
        var need = PublicSectorBudgetRequirements.forPopulation(population, householdServiceRequirementShare,
                publicTransportShare, transportBiofuelShare);
        return switch (sector) {
            case "education" -> need.education() * educationAllocation;
            case "law" -> need.lawAndOrder() * lawAndOrderAllocation;
            case "health" -> need.healthServices() * healthAndWelfareAllocation;
            case "welfare" -> need.welfare() * welfareAllocation;
            case "services" -> need.publicServices() * publicServicesAllocation;
            case "infrastructure" -> need.infrastructure() * infrastructureAllocation;
            case "militia" -> need.planetaryMilitias() * planetaryMilitiasAllocation;
            default -> throw new IllegalArgumentException("Unknown public sector: " + sector);
        };
    }

    public double sectorBudget(GameState state, String sector) {
        long population = SystemEconomyPopulation.count(state, systemId);
        var need = PublicSectorBudgetRequirements.forSystem(state, systemId, empireId, population,
                householdServiceRequirementShare, publicTransportShare, transportBiofuelShare);
        return switch (sector) {
            case "education" -> need.education() * educationAllocation;
            case "law" -> need.lawAndOrder() * lawAndOrderAllocation;
            case "health" -> need.healthServices() * healthAndWelfareAllocation;
            case "welfare" -> need.welfare() * welfareAllocation;
            case "services" -> need.publicServices() * publicServicesAllocation;
            case "infrastructure" -> need.infrastructure() * infrastructureAllocation;
            case "militia" -> need.planetaryMilitias() * planetaryMilitiasAllocation;
            default -> throw new IllegalArgumentException("Unknown public sector: " + sector);
        };
    }

    public double allocationForSector(String sector) {
        return switch (sector) {
            case "education" -> educationAllocation;
            case "law" -> lawAndOrderAllocation;
            case "health" -> healthAndWelfareAllocation;
            case "welfare" -> welfareAllocation;
            case "services" -> publicServicesAllocation;
            case "infrastructure" -> infrastructureAllocation;
            case "militia" -> planetaryMilitiasAllocation;
            default -> throw new IllegalArgumentException("Unknown public sector: " + sector);
        };
    }

    public SystemEconomy withBudgetAtPopulation(double budgetCredits, long population) {
        double fullRequirement = PublicSectorBudgetRequirements.forPopulation(population,
                householdServiceRequirementShare, publicTransportShare, transportBiofuelShare).total();
        double coverage = fullRequirement <= 0.0 ? 0.0
                : Math.clamp(Math.max(0.0, budgetCredits) / fullRequirement, 0.0, 1.0);
        double actualBudget = fullRequirement * coverage;
        double rate = population <= 0 ? 0.0 : actualBudget / population;
        return new SystemEconomy(systemId, empireId, coverage, coverage,
                coverage, coverage, coverage, actualBudget, accumulatedMilitiaInvestment, educationLevel,
                lawAndOrderLevel, healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel,
                employedTeachers, employedScientists, employedPolice, employedMedicalWorkers, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, taxRate, middleTaxRate, highTaxRate,
                empireContributionRate, rate,
                householdServiceRequirementShare, coverage, coverage, publicTransportShare, transportBiofuelShare);
    }

    public SystemEconomy withCurrentBudget(GameState state) {
        long population = SystemEconomyPopulation.count(state, systemId);
        double budget = budget(state);
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation, budget,
                accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel, healthAndWelfareLevel,
                infrastructureLevel, planetaryMilitiaLevel, employedTeachers, employedScientists,
                employedPolice, employedMedicalWorkers, employedEngineers, employedTechnicians,
                employedSoldiers, recruitableSoldiers, taxRate, middleTaxRate, highTaxRate, empireContributionRate,
                population <= 0 ? 0 : budget / population, householdServiceRequirementShare,
                welfareAllocation, publicServicesAllocation, publicTransportShare, transportBiofuelShare);
    }

    public SystemEconomy withEmpireContributionRate(double rate) {
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                totalBudgetCredits, accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel,
                healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel, employedTeachers,
                employedScientists, employedPolice, employedMedicalWorkers, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, taxRate, middleTaxRate, highTaxRate,
                rate, budgetCreditsPerResident,
                householdServiceRequirementShare, welfareAllocation, publicServicesAllocation, publicTransportShare, transportBiofuelShare);
    }

    public SystemEconomy withTaxRate(double rate) {
        double normalizedRate = Math.clamp(rate, 0.0, 0.50);
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                totalBudgetCredits, accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel,
                healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel, employedTeachers,
                employedScientists, employedPolice, employedMedicalWorkers, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, normalizedRate, middleTaxRate, highTaxRate,
                empireContributionRate, budgetCreditsPerResident, householdServiceRequirementShare,
                welfareAllocation, publicServicesAllocation, publicTransportShare, transportBiofuelShare);
    }

    public SystemEconomy withPersonalTaxRates(double basicRate, double middleRate, double highRate) {
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                totalBudgetCredits, accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel,
                healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel, employedTeachers,
                employedScientists, employedPolice, employedMedicalWorkers, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, basicRate, middleRate, highRate,
                empireContributionRate, budgetCreditsPerResident, householdServiceRequirementShare,
                welfareAllocation, publicServicesAllocation, publicTransportShare, transportBiofuelShare);
    }

    private static void validateTaxRate(double rate) {
        if (!Double.isFinite(rate) || rate < 0.0 || rate > 0.50)
            throw new IllegalArgumentException("Personal income tax rate must be between 0 and 0.5");
    }

    public SystemEconomy withAccumulatedMilitiaInvestment(double investment) {
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                totalBudgetCredits, investment, educationLevel, lawAndOrderLevel,
                healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel, employedTeachers,
                employedScientists, employedPolice, employedMedicalWorkers, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, taxRate, middleTaxRate, highTaxRate,
                empireContributionRate,
                budgetCreditsPerResident, householdServiceRequirementShare, welfareAllocation,
                publicServicesAllocation, publicTransportShare, transportBiofuelShare);
    }

    public SystemEconomy withHouseholdServiceRequirementShare(double share) {
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                totalBudgetCredits, accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel,
                healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel, employedTeachers,
                employedScientists, employedPolice, employedMedicalWorkers, employedEngineers, employedTechnicians,
                employedSoldiers, recruitableSoldiers, taxRate, middleTaxRate, highTaxRate, empireContributionRate,
                budgetCreditsPerResident, share, welfareAllocation, publicServicesAllocation, publicTransportShare, transportBiofuelShare);
    }

    public SystemEconomy withServiceLevels(double education, double law, double health, double infrastructure, double militia) {
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                infrastructureAllocation, planetaryMilitiasAllocation, totalBudgetCredits, accumulatedMilitiaInvestment,
                education, law, health, infrastructure, militia, employedTeachers, employedScientists, employedPolice,
                employedMedicalWorkers, employedEngineers, employedTechnicians, employedSoldiers, recruitableSoldiers,
                taxRate, middleTaxRate, highTaxRate, empireContributionRate, budgetCreditsPerResident,
                householdServiceRequirementShare,
                welfareAllocation, publicServicesAllocation, publicTransportShare, transportBiofuelShare);
    }

    public SystemEconomy withPublicTransportShare(double share) {
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                totalBudgetCredits, accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel,
                healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel, employedTeachers,
                employedScientists, employedPolice, employedMedicalWorkers, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, taxRate, middleTaxRate, highTaxRate,
                empireContributionRate,
                budgetCreditsPerResident, householdServiceRequirementShare, welfareAllocation,
                publicServicesAllocation, share, transportBiofuelShare);
    }

    public SystemEconomy withTransportBiofuelShare(double share) {
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                totalBudgetCredits, accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel,
                healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel, employedTeachers,
                employedScientists, employedPolice, employedMedicalWorkers, employedEngineers, employedTechnicians,
                employedSoldiers, recruitableSoldiers, taxRate, middleTaxRate, highTaxRate,
                empireContributionRate, budgetCreditsPerResident,
                householdServiceRequirementShare, welfareAllocation, publicServicesAllocation, publicTransportShare,
                share);
    }

    public static SystemEconomy createDefault(String systemId, String empireId, long population) {
        return createDefault(systemId, empireId, population,
                ServiceSectorPolicy.load().householdServiceRequirementShare());
    }

    public static SystemEconomy createDefault(String systemId, String empireId, long population,
                                              double householdServiceRequirementShare) {
        var staffing = PublicSectorStaffingPolicy.load();
        var requirements = PublicSectorBudgetRequirements.forPopulation(population,
                householdServiceRequirementShare);
        double budgetRate = population <= 0 ? 0 : requirements.total() / population;
        double defaultBudget = requirements.total();
        return new SystemEconomy(
                systemId,
                empireId,
                1.0, 1.0, 1.0, 1.0, 1.0,
                defaultBudget,
                5000.0,
                1.0, 1.0, 1.0, 1.0, 1.0,
                staff(population, WorkforceSkillPolicy.teacherTargetPerResident()),
                staff(population, WorkforceSkillPolicy.scientistTargetPerResident()),
                staff(population, staffing.policePerResident()),
                staff(population, HealthWorkforcePolicy.load().requiredWorkersPerResident()),
                staff(population, staffing.engineersPerResident()), staff(population, staffing.techniciansPerResident()),
                staff(population, staffing.soldiersPerResident()), staff(population, staffing.recruitableSoldiersPerResident()),
                0.10, 0.0, budgetRate,
                householdServiceRequirementShare
        ).withPersonalTaxRates(0.10, 0.20, 0.30);
    }

    public SystemEconomy withSocietalFundingShares(double educationShare, double healthShare,
                                                    double welfareShare, long population) {
        if (!allocationShare(educationShare) || !allocationShare(healthShare)
                || !allocationShare(welfareShare))
            throw new IllegalArgumentException("Invalid societal public funding shares");
        var configured = new SystemEconomy(systemId, empireId, educationShare, lawAndOrderAllocation,
                healthShare, infrastructureAllocation, planetaryMilitiasAllocation, totalBudgetCredits,
                accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel, healthAndWelfareLevel,
                infrastructureLevel, planetaryMilitiaLevel, employedTeachers, employedScientists,
                employedPolice, employedMedicalWorkers, employedEngineers, employedTechnicians,
                employedSoldiers, recruitableSoldiers, taxRate, middleTaxRate, highTaxRate,
                empireContributionRate, budgetCreditsPerResident, householdServiceRequirementShare,
                welfareShare, publicServicesAllocation, publicTransportShare, transportBiofuelShare);
        var requirements = PublicSectorBudgetRequirements.forPopulation(Math.max(0, population),
                householdServiceRequirementShare, publicTransportShare, transportBiofuelShare);
        return configured.withBudgetTotals(requirements.fundedTotal(configured), population);
    }

    private SystemEconomy withBudgetTotals(double budget, long population) {
        double people = Math.max(0, population);
        return new SystemEconomy(systemId, empireId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                budget, accumulatedMilitiaInvestment, educationLevel, lawAndOrderLevel,
                healthAndWelfareLevel, infrastructureLevel, planetaryMilitiaLevel, employedTeachers,
                employedScientists, employedPolice, employedMedicalWorkers, employedEngineers,
                employedTechnicians, employedSoldiers, recruitableSoldiers, taxRate, middleTaxRate,
                highTaxRate, empireContributionRate, people <= 0 ? 0 : budget / people,
                householdServiceRequirementShare, welfareAllocation, publicServicesAllocation,
                publicTransportShare, transportBiofuelShare);
    }

    private static boolean allocationShare(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }

    private static long staff(long population, double share) {
        return Math.max(0, Math.round(Math.max(0, population) * share));
    }
}
