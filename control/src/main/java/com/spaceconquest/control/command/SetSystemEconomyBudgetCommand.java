package com.spaceconquest.control.command;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.economy.SystemEconomy;
import com.spaceconquest.engine.economy.SystemEconomyProcessor;
import com.spaceconquest.engine.economy.WorkforceSkillPolicy;
import com.spaceconquest.engine.economy.HealthWorkforcePolicy;
import com.spaceconquest.engine.economy.PublicSectorStaffingPolicy;

import java.util.ArrayList;
import java.util.List;

/**
 * Command to set independent public-service funding percentages for a solar system.
 */
public record SetSystemEconomyBudgetCommand(
        String empireId,
        String systemId,
        double educationAllocation,
        double lawAndOrderAllocation,
        double healthAndWelfareAllocation,
        double welfareAllocation,
        double publicServicesAllocation,
        double infrastructureAllocation,
        double planetaryMilitiasAllocation,
        double taxRate,
        double empireContributionRate,
        double middleTaxRate,
        double highTaxRate
) implements GameCommand {

    public SetSystemEconomyBudgetCommand(String empireId, String systemId, double educationAllocation,
            double lawAndOrderAllocation, double healthAndWelfareAllocation, double welfareAllocation,
            double publicServicesAllocation, double infrastructureAllocation, double planetaryMilitiasAllocation,
            double taxRate, double empireContributionRate) {
        this(empireId, systemId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                welfareAllocation, publicServicesAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                taxRate, empireContributionRate, taxRate, taxRate);
    }

    public SetSystemEconomyBudgetCommand(String empireId, String systemId, double educationAllocation,
            double lawAndOrderAllocation, double healthAndWelfareAllocation, double welfareAllocation,
            double infrastructureAllocation, double planetaryMilitiasAllocation, double taxRate,
            double empireContributionRate) {
        this(empireId, systemId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                welfareAllocation, healthAndWelfareAllocation, infrastructureAllocation,
                planetaryMilitiasAllocation, taxRate, empireContributionRate);
    }

    public SetSystemEconomyBudgetCommand(String empireId, String systemId, double educationAllocation,
            double lawAndOrderAllocation, double healthAndWelfareAllocation, double infrastructureAllocation,
            double planetaryMilitiasAllocation, double taxRate, double empireContributionRate) {
        this(empireId, systemId, educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation,
                healthAndWelfareAllocation, healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                taxRate, empireContributionRate);
    }

    public SetSystemEconomyBudgetCommand(
            String empireId, String systemId, double educationAllocation, double lawAndOrderAllocation,
            double healthAndWelfareAllocation, double infrastructureAllocation,
            double planetaryMilitiasAllocation, double taxRate
    ) {
        this(empireId, systemId, educationAllocation, lawAndOrderAllocation,
                healthAndWelfareAllocation, healthAndWelfareAllocation, infrastructureAllocation, planetaryMilitiasAllocation,
                taxRate, 0.0);
    }

    @Override
    public boolean validate(GameState state) {
        if (state == null || empireId == null || systemId == null) return false;
        Empire empire = state.empires().stream().filter(e -> e.id().equals(empireId)).findFirst().orElse(null);
        if (empire == null) return false;

        boolean isHiveMind = "Hive Mind".equalsIgnoreCase(empire.societyStructure())
                || "Hive mind".equalsIgnoreCase(empire.societyStructure());
        if (isHiveMind) return false;

        if (!taxRate(taxRate) || !taxRate(middleTaxRate) || !taxRate(highTaxRate)
                || middleTaxRate < taxRate || highTaxRate < middleTaxRate) return false;
        if (!Double.isFinite(empireContributionRate)
                || empireContributionRate < -1.0 || empireContributionRate > 1.0) return false;
        if (!fraction(educationAllocation) || !fraction(lawAndOrderAllocation)
                || !fraction(healthAndWelfareAllocation) || !fraction(welfareAllocation)
                || !fraction(publicServicesAllocation) || !fraction(infrastructureAllocation)
                || !fraction(planetaryMilitiasAllocation)) return false;
        return empire.controlledSystemIds() != null
                && empire.controlledSystemIds().contains(systemId)
                && state.solarSystems().stream().anyMatch(system -> systemId.equals(system.id()));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;

        FundingLevels budget = fundingLevels();
        long systemPop = com.spaceconquest.engine.economy.SystemEconomyPopulation.count(state, systemId);

        SystemEconomy existing = state.systemEconomies().stream()
                .filter(se -> se.systemId().equals(systemId))
                .findFirst().orElse(null);

        SystemEconomy newEconomy = buildNewSystemEconomy(state, existing, budget, systemPop);

        SystemEconomyProcessor processor = new SystemEconomyProcessor();
        SystemEconomy updatedEconomy = processor.processSystemEconomy(newEconomy, systemPop, false)
                .withAccumulatedMilitiaInvestment(newEconomy.accumulatedMilitiaInvestment())
                .withCurrentBudget(state);

        List<SystemEconomy> updatedList = new ArrayList<>(state.systemEconomies());
        updatedList.removeIf(se -> se.systemId().equals(systemId));
        updatedList.add(updatedEconomy);

        return state.withSystemEconomies(updatedList);
    }

    private FundingLevels fundingLevels() {
        return new FundingLevels(educationAllocation, lawAndOrderAllocation, healthAndWelfareAllocation, welfareAllocation,
                publicServicesAllocation, infrastructureAllocation, planetaryMilitiasAllocation);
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

    private SystemEconomy buildNewSystemEconomy(GameState state, SystemEconomy existing, FundingLevels b, long systemPop) {
        var staffing = PublicSectorStaffingPolicy.load();
        double accumulatedInvestment = existing != null ? existing.accumulatedMilitiaInvestment() : 5000.0;
        Double serviceShare = existing == null ? null : existing.householdServiceRequirementShare();
        double transportShare = existing == null
                ? com.spaceconquest.engine.economy.PlanetaryTransportPolicy.publicTransportShare()
                : existing.publicTransportShare();
        double biofuelShare = existing == null
                ? com.spaceconquest.engine.economy.PlanetaryTransportPolicy.referenceBiofuelShare()
                : existing.transportBiofuelShare();
        double share = serviceShare == null ? com.spaceconquest.engine.economy.ServiceSectorPolicy.load()
                .householdServiceRequirementShare() : serviceShare;
        var needs = com.spaceconquest.engine.economy.PublicSectorBudgetRequirements.forSystem(
                state, systemId, empireId, systemPop, share, transportShare, biofuelShare);
        double requiredBudget = needs.education() * b.edu() + needs.lawAndOrder() * b.law()
                + needs.healthServices() * b.health() + needs.welfare() * b.welfare()
                + needs.publicServices() * b.publicServices() + needs.infrastructure() * b.infra()
                + needs.planetaryMilitias() * b.militia();
        return new SystemEconomy(
                systemId,
                empireId,
                b.edu(),
                b.law(),
                b.health(),
                b.infra(),
                b.militia(),
                requiredBudget,
                accumulatedInvestment,
                existing != null ? existing.educationLevel() : 1.0,
                existing != null ? existing.lawAndOrderLevel() : 1.0,
                existing != null ? existing.healthAndWelfareLevel() : 1.0,
                existing != null ? existing.infrastructureLevel() : 1.0,
                existing != null ? existing.planetaryMilitiaLevel() : 1.0,
                existing != null ? existing.employedTeachers() : staff(systemPop, WorkforceSkillPolicy.teacherTargetPerResident()),
                existing != null ? existing.employedScientists() : staff(systemPop, WorkforceSkillPolicy.scientistTargetPerResident()),
                existing != null ? existing.employedPolice() : staff(systemPop, staffing.policePerResident()),
                existing != null ? existing.employedMedicalWorkers() : staff(systemPop,
                        HealthWorkforcePolicy.load().requiredWorkersPerResident()),
                existing != null ? existing.employedEngineers() : staff(systemPop, staffing.engineersPerResident()),
                existing != null ? existing.employedTechnicians() : staff(systemPop, staffing.techniciansPerResident()),
                existing != null ? existing.employedSoldiers() : staff(systemPop, staffing.soldiersPerResident()),
                existing != null ? existing.recruitableSoldiers() : staff(systemPop, staffing.recruitableSoldiersPerResident()),
                taxRate,
                empireContributionRate, systemPop <= 0 ? 0.0 : requiredBudget / systemPop,
                existing == null ? null : existing.householdServiceRequirementShare(),
                b.welfare(),
                b.publicServices(), transportShare, biofuelShare
        ).withPersonalTaxRates(taxRate, middleTaxRate, highTaxRate);
    }

    private long staff(long population, double share) {
        return Math.max(0, Math.round(Math.max(0, population) * share));
    }

    private static boolean fraction(double value) {
        return Double.isFinite(value) && value >= 0.0 && value <= 1.0;
    }

    private static boolean taxRate(double value) {
        return Double.isFinite(value) && value >= 0.0 && value <= 0.50;
    }

    private record FundingLevels(double edu, double law, double health, double welfare,
                                 double publicServices, double infra, double militia) {}
}
