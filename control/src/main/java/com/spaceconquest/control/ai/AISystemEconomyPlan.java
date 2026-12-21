package com.spaceconquest.control.ai;

import com.spaceconquest.control.command.SetSystemEconomyBudgetCommand;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.*;
import java.util.*;

/** Snapshot-only sector, taxation and signed-transfer proposal from settled local finances. */
public record AISystemEconomyPlan(SetSystemEconomyBudgetCommand expected, SetSystemEconomyBudgetCommand proposed) {
    private record Context(List<PlanetaryBalanceSheet> sheets, List<HouseholdAccount> households,
                           double net, double localCash, double debt, double hardship,
                           double taxableIncome) {}
    public static SetSystemEconomyBudgetCommand settings(SystemEconomy economy) {
        return economy == null ? null : new SetSystemEconomyBudgetCommand(economy.empireId(), economy.systemId(), economy.educationAllocation(),
                economy.lawAndOrderAllocation(), economy.healthAndWelfareAllocation(), economy.welfareAllocation(),
                economy.publicServicesAllocation(),
                economy.infrastructureAllocation(), economy.planetaryMilitiasAllocation(),
                economy.taxRate(), economy.empireContributionRate(), economy.middleTaxRate(), economy.highTaxRate());
    }
    public static AISystemEconomyPlan quote(GameState state, String empireId, String systemId, EconomicPolicy policy) {
        var empire = state.empires().stream().filter(value -> empireId.equals(value.id())).findFirst().orElse(null);
        var system = state.solarSystems().stream().filter(value -> systemId.equals(value.id())).findFirst().orElse(null);
        if (empire == null || system == null || !empire.controlledSystemIds().contains(systemId)
                || (empire.societyStructure() != null && empire.societyStructure().toLowerCase(Locale.ROOT).contains("hive"))) return null;
        long population = SystemEconomyPopulation.count(state, systemId); if (population <= 0) return null;
        var existing = state.systemEconomies().stream().filter(value -> systemId.equals(value.systemId())).findFirst().orElse(null);
        var current = existing == null ? SystemEconomy.createDefault(systemId, empireId, population) : existing;
        var context = context(state, empireId, systemId);
        double currentBudget = current.budget(state);
        var need = PublicSectorBudgetRequirements.forSystem(state, systemId, empireId, population,
                current.householdServiceRequirementShare(), current.publicTransportShare(), current.transportBiofuelShare());
        var weights = allocations(state, empire, system, current, context, policy, need, currentBudget);
        double budget = need.education() * weights[0] + need.lawAndOrder() * weights[1]
                + need.healthServices() * weights[2] + need.welfare() * weights[3]
                + need.publicServices() * weights[4] + need.infrastructure() * weights[5]
                + need.planetaryMilitias() * weights[6];
        double taxTarget = taxTarget(current, currentBudget, budget, context, policy);
        double tax = Math.clamp(step(current.taxRate(), taxTarget, policy.taxStep()), policy.minimumTaxRate(), policy.maximumTaxRate());
        double taxChange = tax - current.taxRate();
        double middleTax = Math.clamp(current.middleTaxRate() + taxChange,
                policy.minimumTaxRate(), policy.maximumTaxRate());
        double highTax = Math.clamp(current.highTaxRate() + taxChange,
                policy.minimumTaxRate(), policy.maximumTaxRate());
        double transfer = transfer(state, empire, system, current, currentBudget, budget, context, policy);
        var command = new SetSystemEconomyBudgetCommand(empireId, systemId, weights[0], weights[1],
                weights[2], weights[3], weights[4], weights[5], weights[6], tax, transfer,
                middleTax, highTax);
        var expected = settings(existing);
        return command.equals(expected) ? null : new AISystemEconomyPlan(expected, command);
    }
    private static Context context(GameState state, String empireId, String systemId) {
        var sheets = state.planetaryBalanceSheets().stream().filter(sheet -> empireId.equals(sheet.empireId()) && systemId.equals(sheet.systemId())).toList();
        var households = state.householdAccounts().stream().filter(account -> empireId.equals(account.empireId()) && systemId.equals(account.systemId())).toList();
        double people = households.stream().mapToDouble(HouseholdAccount::headcount).sum();
        double hardship = people == 0 ? 1 : households.stream().mapToDouble(account -> account.headcount() * account.wellbeing().materialCoverage()).sum() / people;
        return new Context(sheets, households,
                sheets.stream().mapToDouble(PlanetaryBalanceSheet::netBalanceCredits).sum(),
                sheets.stream().mapToDouble(PlanetaryBalanceSheet::uncollectedLocalCredits).sum(),
                sheets.stream().mapToDouble(PlanetaryBalanceSheet::outstandingDebtCredits).sum(), hardship,
                households.stream().mapToDouble(account -> Math.max(0, account.wageIncomeCredits())
                        + (account.incomeStatus().recentDailyTaxableArtisanIncomePerResidentCredits().isEmpty()
                        ? Math.max(0, account.selfEmploymentIncomeCredits())
                        : account.incomeStatus().estimatedDailyTaxableArtisanIncomePerResidentCredits()
                                * account.headcount())).sum());
    }
    private static double[] allocations(GameState state, Empire empire, SolarSystem system,
            SystemEconomy current, Context context, EconomicPolicy policy,
            PublicSectorBudgetRequirements need, double currentBudget) {
        boolean war = state.diplomaticRelations().stream().anyMatch(relation -> "TOTAL_WAR".equals(relation.tier())
                && (empire.id().equals(relation.empireAId()) || empire.id().equals(relation.empireBId())));
        var bodies = new HashSet<String>(); system.planets().forEach(planet -> { bodies.add(planet.id()); planet.moons().forEach(moon -> bodies.add(moon.id())); });
        boolean powerShortage = state.powerGrids().stream().anyMatch(grid -> bodies.contains(grid.entityId()) && (grid.isDeficitBrownoutActive() || grid.netBalanceKw() < 0));
        boolean research = state.researchProjects().stream().anyMatch(project -> project.ownerType()
                == com.spaceconquest.engine.technology.ResearchOwnerType.EMPIRE
                && empire.id().equals(project.empireId()) && project.assignedScientists() > 0);
        double unemployed = state.householdAccounts().stream().filter(account -> system.id().equals(account.systemId()) && empire.id().equals(account.empireId()))
                .mapToDouble(account -> account.employment().unemploymentPressure() * account.headcount()).sum();
        double people = state.householdAccounts().stream().filter(account -> system.id().equals(account.systemId()) && empire.id().equals(account.empireId())).mapToDouble(HouseholdAccount::headcount).sum();
        double hardshipNeed = 1 - context.hardship() + (people == 0 ? 0 : unemployed / people);
        double serviceSatisfaction = people <= 0 ? 0 : state.householdAccounts().stream()
                .filter(account -> system.id().equals(account.systemId()) && empire.id().equals(account.empireId()))
                .mapToDouble(account -> account.headcount() * account.wellbeing().generalServiceSatisfaction()).sum() / people;
        double serviceNeed = Math.max(0, 1 - serviceSatisfaction);
        double[] needs = {Math.max(0, 1 - current.educationLevel()) + (research ? 1 : 0), Math.max(0, 1 - current.lawAndOrderLevel()),
                Math.max(0, 1 - current.healthAndWelfareLevel()), hardshipNeed, serviceNeed,
                Math.max(0, 1 - current.infrastructureLevel()) + (powerShortage ? 1 : 0),
                Math.max(0, 1 - current.planetaryMilitiaLevel()) + (war ? 1 : 0)};
        var sectors = List.of("education", "law", "health", "welfare", "services", "infrastructure", "militia");
        double[] target = new double[7];
        for (int i = 0; i < 7; i++) target[i] = Math.clamp(
                policy.baseWeights().get(sectors.get(i)) + policy.needWeights().get(sectors.get(i)) * needs[i], 0, 1);
        double fullRequirement = need.total();
        if (fiscalStress(context, currentBudget, policy)) {
            double spendingCut = Math.max(0, -context.net()) * policy.deficitSpendingShare()
                    + context.debt() / policy.debtRepaymentHorizonDays();
            double minimumBudget = fullRequirement * policy.minimumBudgetCoverage();
            double fiscalCeiling = Math.min(currentBudget, Math.max(minimumBudget, currentBudget - spendingCut));
            double targetBudget = weightedBudget(need, target);
            if (targetBudget > fiscalCeiling && targetBudget > 0) {
                double scale = fiscalCeiling / targetBudget;
                for (int i = 0; i < target.length; i++) target[i] *= scale;
            }
        }
        double[] source = {current.educationAllocation(), current.lawAndOrderAllocation(), current.healthAndWelfareAllocation(),
                current.welfareAllocation(), current.publicServicesAllocation(), current.infrastructureAllocation(),
                current.planetaryMilitiasAllocation()};
        double maxDifference = 0;
        for (int i = 0; i < 7; i++) maxDifference = Math.max(maxDifference, Math.abs(target[i] - source[i]));
        double fraction = maxDifference == 0 ? 0 : Math.min(1, policy.allocationStep() / maxDifference);
        for (int i = 0; i < 7; i++) target[i] = source[i] + (target[i] - source[i]) * fraction;
        return target;
    }
    private static double weightedBudget(PublicSectorBudgetRequirements need, double[] weights) {
        return need.education() * weights[0] + need.lawAndOrder() * weights[1]
                + need.healthServices() * weights[2] + need.welfare() * weights[3]
                + need.publicServices() * weights[4] + need.infrastructure() * weights[5]
                + need.planetaryMilitias() * weights[6];
    }
    private static double taxTarget(SystemEconomy current, double currentBudget, double budget,
                                    Context context, EconomicPolicy policy) {
        boolean fiscalStress = fiscalStress(context, currentBudget, policy);
        if (context.hardship() < policy.hardshipCoverageThreshold() && !fiscalStress)
            return policy.minimumTaxRate();
        if (context.sheets().isEmpty()) return policy.baselineTaxRate();
        double debtRepayment = context.debt() / policy.debtRepaymentHorizonDays();
        if (!fiscalStress && Math.abs(context.net()) <= currentBudget * policy.fiscalDeadbandFraction())
            return current.taxRate();
        double budgetChange = budget - currentBudget;
        double requiredRevenueChange = debtRepayment - context.net() + budgetChange;
        if (context.taxableIncome() > 0)
            return capAwareTaxTarget(current, requiredRevenueChange, context, policy);
        double incomeTax = context.sheets().stream().mapToDouble(PlanetaryBalanceSheet::incomeTaxRevenue).sum();
        double taxableIncome = context.taxableIncome();
        if (taxableIncome <= 0 && current.taxRate() > 0) taxableIncome = incomeTax / current.taxRate();
        if (taxableIncome <= 0) return context.net() < 0 || context.debt() > 0
                ? policy.maximumTaxRate() : policy.minimumTaxRate();
        return Math.clamp(current.taxRate() + requiredRevenueChange / taxableIncome,
                policy.minimumTaxRate(), policy.maximumTaxRate());
    }

    private static double capAwareTaxTarget(SystemEconomy current, double neededRevenueChange,
                                            Context context, EconomicPolicy policy) {
        double currentEstimate = estimatedIncomeTax(current.taxRate(), current.middleTaxRate(),
                current.highTaxRate(), context.households());
        double low = policy.minimumTaxRate();
        double high = policy.maximumTaxRate();
        for (int iteration = 0; iteration < 32; iteration++) {
            double basic = (low + high) / 2.0;
            double shift = basic - current.taxRate();
            double middle = Math.clamp(current.middleTaxRate() + shift,
                    policy.minimumTaxRate(), policy.maximumTaxRate());
            double upper = Math.clamp(current.highTaxRate() + shift,
                    policy.minimumTaxRate(), policy.maximumTaxRate());
            double revenueChange = estimatedIncomeTax(basic, middle, upper, context.households())
                    - currentEstimate;
            if (revenueChange < neededRevenueChange) low = basic;
            else high = basic;
        }
        return (low + high) / 2.0;
    }

    private static double estimatedIncomeTax(double basicRate, double middleRate, double highRate,
                                             List<HouseholdAccount> households) {
        double dailyTax = 0;
        for (var account : households) {
            if (account.headcount() <= 0) continue;
            double monthlyIncome = account.incomeStatus().recentDailyTaxableArtisanIncomePerResidentCredits().isEmpty()
                    ? 30.0 * (account.wageIncomeCredits() + account.selfEmploymentIncomeCredits())
                            / account.headcount()
                    : 30.0 * account.wageIncomeCredits() / account.headcount()
                            + 30.0 * account.incomeStatus().estimatedDailyTaxableArtisanIncomePerResidentCredits();
            dailyTax += PersonalIncomeTax.dailyTax(monthlyIncome, account.headcount(),
                    basicRate, middleRate, highRate);
        }
        return dailyTax;
    }
    private static double transfer(GameState state, Empire empire, SolarSystem system, SystemEconomy current,
                                   double currentBudget, double budget, Context context, EconomicPolicy policy) {
        long ownedPopulation = state.solarSystems().stream().filter(value -> empire.controlledSystemIds().contains(value.id()))
                .mapToLong(value -> SystemEconomyPopulation.count(state, value.id())).sum();
        double share = ownedPopulation <= 0 ? 0 : (double) SystemEconomyPopulation.count(state, system.id()) / ownedPopulation;
        double affordableRate = Math.min(policy.maximumTransferRate(), Math.max(0, empire.treasuryCredits() - policy.treasuryReserveCredits())
                * share / (policy.subsidyCashHorizonDays() * Math.max(1, budget)));
        double target = 0;
        if (!context.sheets().isEmpty() && fiscalStress(context, currentBudget, policy))
            target = -Math.min(affordableRate, (Math.max(0, -context.net()) + context.debt() / policy.localReserveDays()) / Math.max(1, budget));
        else if (!context.sheets().isEmpty() && context.localCash() > currentBudget * policy.localReserveDays())
            target = Math.min(policy.maximumTransferRate(), (context.localCash() - currentBudget * policy.localReserveDays()) / (Math.max(1, currentBudget) * policy.localReserveDays()));
        return Math.clamp(step(current.empireContributionRate(), target, policy.transferStep()), Math.min(0, target), Math.max(0, target));
    }
    private static boolean fiscalStress(Context context, double currentBudget, EconomicPolicy policy) {
        return context.debt() > 0 || context.net() < -Math.max(1, currentBudget) * policy.fiscalDeadbandFraction();
    }
    private static double step(double source, double target, double amount) { return source + Math.clamp(target - source, -amount, amount); }
}
