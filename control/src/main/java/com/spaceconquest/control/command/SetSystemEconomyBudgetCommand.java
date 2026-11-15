package com.spaceconquest.control.command;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.economy.SystemEconomyProcessor;

import java.util.ArrayList;
import java.util.List;

/**
 * Command to configure public sector budget allocations and total funding for a solar system.
 */
public record SetSystemEconomyBudgetCommand(
        String empireId,
        String systemId,
        double educationAllocation,
        double lawAndOrderAllocation,
        double healthAndWelfareAllocation,
        double infrastructureAllocation,
        double planetaryMilitiasAllocation,
        double totalBudgetCredits,
        double taxRate,
        double empireContributionRate
) implements GameCommand {

    public SetSystemEconomyBudgetCommand(
            String empireId, String systemId, double educationAllocation, double lawAndOrderAllocation,
            double healthAndWelfareAllocation, double infrastructureAllocation,
            double planetaryMilitiasAllocation, double totalBudgetCredits, double taxRate
    ) {
        this(empireId, systemId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                totalBudgetCredits, taxRate, 0.0);
    }

    private record NormalizedBudget(double edu, double law, double health, double infra, double militia) {}

    @Override
    public boolean validate(GameState state) {
        if (state == null || empireId == null || systemId == null) return false;
        Empire empire = state.empires().stream().filter(e -> e.id().equals(empireId)).findFirst().orElse(null);
        if (empire == null) return false;

        boolean isHiveMind = "Hive Mind".equalsIgnoreCase(empire.societyStructure())
                || "Hive mind".equalsIgnoreCase(empire.societyStructure());
        if (isHiveMind) return false;

        if (!Double.isFinite(totalBudgetCredits) || totalBudgetCredits < 0) return false;
        if (!Double.isFinite(taxRate) || taxRate < 0.0 || taxRate > 0.50) return false;
        if (!Double.isFinite(empireContributionRate)
                || empireContributionRate < -1.0 || empireContributionRate > 1.0) return false;
        if (!Double.isFinite(educationAllocation) || educationAllocation < 0.0
                || !Double.isFinite(lawAndOrderAllocation) || lawAndOrderAllocation < 0.0
                || !Double.isFinite(healthAndWelfareAllocation) || healthAndWelfareAllocation < 0.0
                || !Double.isFinite(infrastructureAllocation) || infrastructureAllocation < 0.0
                || !Double.isFinite(planetaryMilitiasAllocation) || planetaryMilitiasAllocation < 0.0) return false;
        return empire.controlledSystemIds() != null
                && empire.controlledSystemIds().contains(systemId)
                && state.solarSystems().stream().anyMatch(system -> systemId.equals(system.id()));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;

        NormalizedBudget budget = normalizeBudgetAllocations();
        long systemPop = findSystemPopulation(state.solarSystems(), systemId);

        SystemEconomy existing = state.systemEconomies().stream()
                .filter(se -> se.systemId().equals(systemId))
                .findFirst().orElse(null);

        SystemEconomy newEconomy = buildNewSystemEconomy(existing, budget, systemPop);

        SystemEconomyProcessor processor = new SystemEconomyProcessor();
        SystemEconomy updatedEconomy = processor.processSystemEconomy(newEconomy, systemPop, false)
                .withAccumulatedMilitiaInvestment(newEconomy.accumulatedMilitiaInvestment());

        List<SystemEconomy> updatedList = new ArrayList<>(state.systemEconomies());
        updatedList.removeIf(se -> se.systemId().equals(systemId));
        updatedList.add(updatedEconomy);

        return state.withSystemEconomies(updatedList);
    }

    private NormalizedBudget normalizeBudgetAllocations() {
        double edu = Math.max(0.0, educationAllocation);
        double law = Math.max(0.0, lawAndOrderAllocation);
        double health = Math.max(0.0, healthAndWelfareAllocation);
        double infra = Math.max(0.0, infrastructureAllocation);
        double militia = Math.max(0.0, planetaryMilitiasAllocation);

        double sum = edu + law + health + infra + militia;
        if (sum > 0.0) {
            return new NormalizedBudget(edu / sum, law / sum, health / sum, infra / sum, militia / sum);
        }
        return new NormalizedBudget(0.20, 0.20, 0.20, 0.20, 0.20);
    }

    private long findSystemPopulation(List<SolarSystem> solarSystems, String targetSysId) {
        if (solarSystems == null) return 0L;
        for (SolarSystem sys : solarSystems) {
            if (sys.id().equals(targetSysId)) {
                return calculateTotalSystemPopulation(sys);
            }
        }
        return 0L;
    }

    private long calculateTotalSystemPopulation(SolarSystem sys) {
        long systemPop = 0;
        if (sys.planets() != null) {
            for (Planet p : sys.planets()) {
                if (p.populations() != null) {
                    for (Population pop : p.populations()) {
                        systemPop += pop.totalCount();
                    }
                }
                if (p.moons() != null) {
                    for (Moon m : p.moons()) {
                        if (m.populations() != null) {
                            for (Population pop : m.populations()) {
                                systemPop += pop.totalCount();
                            }
                        }
                    }
                }
            }
        }
        return systemPop;
    }

    private SystemEconomy buildNewSystemEconomy(SystemEconomy existing, NormalizedBudget b, long systemPop) {
        double accumulatedInvestment = existing != null ? existing.accumulatedMilitiaInvestment() : 5000.0;
        return new SystemEconomy(
                systemId,
                empireId,
                b.edu(),
                b.law(),
                b.health(),
                b.infra(),
                b.militia(),
                totalBudgetCredits,
                accumulatedInvestment,
                existing != null ? existing.educationLevel() : 1.0,
                existing != null ? existing.lawAndOrderLevel() : 1.0,
                existing != null ? existing.healthAndWelfareLevel() : 1.0,
                existing != null ? existing.infrastructureLevel() : 1.0,
                existing != null ? existing.planetaryMilitiaLevel() : 1.0,
                existing != null ? existing.employedTeachers() : staff(systemPop, 0.0005),
                existing != null ? existing.employedScientists() : staff(systemPop, 0.0003),
                existing != null ? existing.employedPolice() : staff(systemPop, 0.0008),
                existing != null ? existing.employedMedics() : staff(systemPop, 0.0004),
                existing != null ? existing.employedEngineers() : staff(systemPop, 0.0010),
                existing != null ? existing.employedTechnicians() : staff(systemPop, 0.0015),
                existing != null ? existing.employedSoldiers() : staff(systemPop, 0.0012),
                existing != null ? existing.recruitableSoldiers() : staff(systemPop, 0.0050),
                taxRate,
                empireContributionRate, systemPop <= 0 ? 0.0 : totalBudgetCredits / systemPop
        );
    }

    private long staff(long population, double share) {
        return Math.max(0, Math.round(Math.max(0, population) * share));
    }
}
