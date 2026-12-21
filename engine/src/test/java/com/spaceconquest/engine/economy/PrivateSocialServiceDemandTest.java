package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class PrivateSocialServiceDemandTest {
    @Test
    void privateShareFundsTeachersScientistsAndMedicalWorkers() {
        long residents = 100_000;
        SystemEconomy economy = SystemEconomy.createDefault("sol", "empire", residents)
                .withSocietalFundingShares(0.35, 0.30, 0.10, residents);
        var fullNeed = PublicSectorBudgetRequirements.forPopulation(residents,
                economy.householdServiceRequirementShare(), economy.publicTransportShare(),
                economy.transportBiofuelShare());

        var privateDemand = PrivateSocialServiceDemand.forPopulation(economy, residents);

        assertEquals(fullNeed.education() * 0.65 / residents,
                privateDemand.educationCreditsPerResident(), 1e-9);
        assertEquals(fullNeed.healthServices() * 0.70 / residents,
                privateDemand.healthCreditsPerResident(), 1e-9);
        var workers = PrivateSocialServiceDemand.privateWorkerTargets(economy, residents, 1, 1);
        assertEquals(ceil(residents * WorkforceSkillPolicy.teacherTargetPerResident() * 0.65),
                workers.get("teacher"));
        assertEquals(ceil(residents * WorkforceSkillPolicy.scientistTargetPerResident() * 0.65),
                workers.get("scientist"));
        assertEquals(ceil(residents * HealthWorkforcePolicy.load().requiredWorkersPerResident() * 0.70),
                workers.get("medical_worker"));
        assertFalse(workers.containsKey("service_worker"));
    }

    @Test
    void householdFeesScalePrivateStaffingWithoutAddingGenericServiceUnits() {
        long residents = 1_000;
        SystemEconomy economy = SystemEconomy.createDefault("sol", "empire", residents)
                .withSocietalFundingShares(0.35, 0.30, 0.10, residents);
        var demand = PrivateSocialServiceDemand.forPopulation(economy, residents);
        var categories = ServiceCategoryPolicy.load();
        double generalFees = categories.residentRequirementCredits(residents, "comfortable")
                * economy.householdServiceRequirementShare();
        double privateFees = residents * demand.totalCreditsPerResident();
        double serviceFees = generalFees + privateFees * 0.5;
        var household = new HouseholdAccount("earth", "sol", "empire", "human", "industrial_worker",
                residents, serviceFees, 0, 0, 0, 0, java.util.Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none())
                .withServiceSpendingCredits(serviceFees);

        assertEquals(privateFees * 0.5, demand.paidCredits(household, economy, categories), 1e-9);
        assertEquals(0.5, demand.fundedCoverage(java.util.List.of(household), economy,
                categories, 0.5), 1e-9);
        assertEquals(0, PrivateSocialServiceDemand.privateWorkerTargets(economy, residents, 0, 0)
                .get("teacher"));
        assertEquals(0, PrivateSocialServiceDemand.privateWorkerTargets(economy, residents, 0, 0)
                .get("medical_worker"));
    }

    @Test
    void openingCoverageSeedsPrivateSpecialistJobsBeforeFirstFeeSettlement() {
        long residents = 100_000;
        SystemEconomy economy = SystemEconomy.createDefault("sol", "empire", residents)
                .withSocietalFundingShares(0.35, 0.30, 0.10, residents);
        var demand = PrivateSocialServiceDemand.forPopulation(economy, residents);
        var categories = ServiceCategoryPolicy.load();
        var openingAccount = new HouseholdAccount("earth", "sol", "empire", "human", "teacher",
                residents, 0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0,
                HouseholdWellbeing.healthy(), HouseholdEmployment.none());

        double openingCoverage = demand.fundedCoverage(java.util.List.of(openingAccount), economy,
                categories, 0.5, false);
        double observedNoPayment = demand.fundedCoverage(java.util.List.of(openingAccount), economy,
                categories, 0.5, true);

        assertEquals(0.5, openingCoverage, 1e-9);
        assertEquals(0, observedNoPayment, 1e-9);
        var openingWorkers = PrivateSocialServiceDemand.privateWorkerTargets(economy, residents,
                openingCoverage, openingCoverage);
        assertEquals(ceil(residents * WorkforceSkillPolicy.teacherTargetPerResident() * 0.65 * 0.5),
                openingWorkers.get("teacher"));
        assertEquals(ceil(residents * HealthWorkforcePolicy.load().requiredWorkersPerResident() * 0.70 * 0.5),
                openingWorkers.get("medical_worker"));
    }

    private static long ceil(double value) {
        return (long) Math.ceil(value);
    }
}
