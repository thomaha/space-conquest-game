package com.spaceconquest.engine.economy;

import java.util.Map;

/** Household-paid education and health demand left outside public allocations. */
public record PrivateSocialServiceDemand(double educationCreditsPerResident,
                                         double healthCreditsPerResident) {
    public PrivateSocialServiceDemand {
        if (!valid(educationCreditsPerResident) || !valid(healthCreditsPerResident))
            throw new IllegalArgumentException("Invalid private social service demand");
    }

    public static PrivateSocialServiceDemand forPopulation(SystemEconomy economy, long residents) {
        long people = Math.max(0, residents);
        if (economy == null || people == 0) return new PrivateSocialServiceDemand(0, 0);
        var need = PublicSectorBudgetRequirements.forPopulation(people,
                economy.householdServiceRequirementShare(), economy.publicTransportShare(),
                economy.transportBiofuelShare());
        double education = need.education() * (1 - Math.clamp(economy.educationAllocation(), 0, 1));
        double health = need.healthServices() * (1 - Math.clamp(economy.healthAndWelfareAllocation(), 0, 1));
        return new PrivateSocialServiceDemand(education / people, health / people);
    }

    public double totalCreditsPerResident() {
        return educationCreditsPerResident + healthCreditsPerResident;
    }

    /** Returns private-sector teaching, research and healthcare positions funded by household fees. */
    public static Map<String, Long> privateWorkerTargets(SystemEconomy economy, long residents,
                                                          double educationCoverage,
                                                          double healthCoverage) {
        if (economy == null || residents <= 0) return Map.of();
        double privateEducation = 1 - Math.clamp(economy.educationAllocation(), 0, 1);
        double privateHealth = 1 - Math.clamp(economy.healthAndWelfareAllocation(), 0, 1);
        long teachers = target(residents * WorkforceSkillPolicy.teacherTargetPerResident()
                * privateEducation * clamp(educationCoverage));
        long scientists = target(residents * WorkforceSkillPolicy.scientistTargetPerResident()
                * privateEducation * clamp(educationCoverage));
        long medicalWorkers = target(residents * HealthWorkforcePolicy.load().requiredWorkersPerResident()
                * privateHealth * clamp(healthCoverage));
        return Map.of("teacher", teachers, "scientist", scientists, "medical_worker", medicalWorkers);
    }

    /** Estimates the household-funded share from payments made in the previous turn. */
    public double fundedCoverage(Iterable<HouseholdAccount> accounts, SystemEconomy economy,
                                 ServiceCategoryPolicy categories,
                                 double unobservedCoverage) {
        return fundedCoverage(accounts, economy, categories, unobservedCoverage, true);
    }

    /** Uses the opening service baseline until the first household fee settlement exists. */
    public double fundedCoverage(Iterable<HouseholdAccount> accounts, SystemEconomy economy,
                                 ServiceCategoryPolicy categories, double unobservedCoverage,
                                 boolean receiptsObserved) {
        if (!receiptsObserved) return clamp(unobservedCoverage);
        if (economy == null) return 0;
        double required = 0;
        double paid = 0;
        double generalShare = economy.householdServiceRequirementShare();
        int accountCount = 0;
        for (HouseholdAccount account : accounts) {
            accountCount++;
            required += account.headcount() * totalCreditsPerResident();
            double nonTransportSpend = Math.max(0, account.serviceSpendingCredits()
                    - account.transportSpendingCredits());
            double generalRequirement = categories.residentRequirementCredits(account.headcount(),
                    account.incomeStratum()) * generalShare;
            paid += Math.min(account.headcount() * totalCreditsPerResident(),
                    Math.max(0, nonTransportSpend - generalRequirement));
        }
        if (accountCount == 0) return clamp(unobservedCoverage);
        if (required <= 0) return 0;
        return clamp(paid / required);
    }

    /** Portion of this household's service payment that paid for education or healthcare. */
    public double paidCredits(HouseholdAccount account, SystemEconomy economy,
                              ServiceCategoryPolicy categories) {
        if (economy == null || account.headcount() <= 0) return 0;
        double nonTransportSpend = Math.max(0, account.serviceSpendingCredits()
                - account.transportSpendingCredits());
        double generalRequirement = categories.residentRequirementCredits(account.headcount(),
                account.incomeStratum()) * economy.householdServiceRequirementShare();
        return Math.min(account.headcount() * totalCreditsPerResident(),
                Math.max(0, nonTransportSpend - generalRequirement));
    }

    private static long target(double value) {
        return value <= 0 ? 0 : (long) Math.ceil(value);
    }

    private static double clamp(double value) {
        return Double.isFinite(value) ? Math.clamp(value, 0, 1) : 0;
    }

    private static boolean valid(double value) {
        return Double.isFinite(value) && value >= 0;
    }
}
