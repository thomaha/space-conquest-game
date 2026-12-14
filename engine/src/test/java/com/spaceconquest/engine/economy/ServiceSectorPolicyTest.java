package com.spaceconquest.engine.economy;

import org.junit.jupiter.api.Test;
import com.spaceconquest.engine.DataModelLoader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Map;

class ServiceSectorPolicyTest {
    @Test
    void serviceCostReferenceMustMatchTheProfessionPayrollRate() {
        var policy = ServiceSectorPolicy.load();

        ServiceSectorPolicy.validateReferenceWage(policy, 35.0);
        assertThrows(IllegalStateException.class,
                () -> ServiceSectorPolicy.validateReferenceWage(policy, 40.0));
    }

    @Test
    void serviceCategoriesSeparateDemandWithoutDuplicatingTheExistingAggregateEnvelope() {
        var policy = ServiceCategoryPolicy.load();

        assertEquals(0.18, policy.totalResidentUnits(1, "basic"), 1e-9);
        assertEquals(0.18, policy.totalResidentUnits(1, "comfortable"), 1e-9);
        assertEquals(0.18, policy.totalResidentUnits(1, "affluent"), 1e-9);
        assertEquals(0.04, policy.operational().factoryUnitsPerWorkerDay(), 1e-9);
        assertEquals(0.01, policy.professional().factoryUnitsPerWorkerDay(), 1e-9);
        assertEquals(35.0, policy.operational().referenceDailyWageCredits(), 1e-9);
        assertEquals(70.0, policy.professional().referenceDailyWageCredits(), 1e-9);
        assertTrue(policy.professional().dailyUnitCostCredits() > policy.operational().dailyUnitCostCredits());
        assertTrue(policy.residentRequirementCredits(1, "affluent")
                > policy.residentRequirementCredits(1, "basic"));
    }

    @Test
    void operatingInputForecastUsesEachCategoryInputShare() {
        var operational = new ServiceCategoryPolicy.Category("service_worker", 25, 1.05,
                Map.of("basic", 0.14, "comfortable", 0.12, "affluent", 0.10),
                0.04, 0.04, 0.10, 0.5);
        var professional = new ServiceCategoryPolicy.Category("professional_service_worker", 50, 1.05,
                Map.of("basic", 0.04, "comfortable", 0.06, "affluent", 0.08),
                0.01, 0.01, 0.20, 0.5);
        var policy = new ServiceCategoryPolicy(Map.of("operational", operational, "professional", professional));
        var demand = Map.of("operational", 10.0, "professional", 5.0);

        double expected = 10 * operational.dailyUnitCostCredits() * 0.10
                + 5 * professional.dailyUnitCostCredits() * 0.20;
        assertEquals(expected, policy.operatingInputCostCredits(demand), 1e-9);
    }

    @Test void aggregateServiceWorkerIsADataDefinedPaidProfession() throws Exception {
        var worker = DataModelLoader.loadProfessions().stream()
                .filter(profession -> profession.id().equals("service_worker"))
                .findFirst().orElseThrow();
        assertEquals(35.0, worker.baseWageCreditsPerTurn(), 1e-9);
        assertEquals(35.0, ServiceSectorPolicy.load().referenceDailyServiceWorkerWageCredits(), 1e-9);
    }

    @Test
    void globalEmploymentReferenceIsSeparateFromLocalServiceOperations() {
        var policy = ServiceSectorPolicy.load();

        assertEquals(0.506, policy.globalServiceEmploymentReferenceFraction());
        assertEquals(0.86, policy.householdServiceRequirementShare());
        assertEquals(0.14, policy.publicServiceRequirementShare());
        assertEquals(35.0, policy.referenceDailyServiceWorkerWageCredits());
        assertEquals(0.025, policy.consumerGoodsOperatingCostShare());
        assertEquals("consumer_goods", policy.operatingInputMaterialId());
        assertEquals(0.18, policy.serviceRequirementUnitsPerResidentDay());
        assertEquals(1.05, policy.serviceUnitsPerWorkerDay());
        assertEquals(0.05, policy.factoryServiceUnitsPerWorkerDay());
        assertEquals(0.75, policy.unobservedServiceCoverage());
        assertEquals(1_494_000_000.0, policy.dailyRequiredServiceUnits(8_300_000_000L), 0.001);
        assertEquals(1_050.0, policy.dailyServiceCapacityUnits(1_000));
        assertEquals(50.0, policy.dailyFactoryRequirementUnits(1_000));
        assertEquals(1_709.4017094017, policy.dailyFactoryRequirementCredits(1_000), 1e-8);
        var residentFunding = policy.dailyFundingRequirement(8_300_000_000L);
        assertEquals(43_926_153_846.15388, residentFunding.householdRequirementCredits(), 0.001);
        assertEquals(7_150_769_230.76922, residentFunding.publicRequirementCredits(), 0.001);
        var withFactoryDemand = policy.dailyFundingRequirementWithFactoryCredits(8_300_000_000L,
                10_000_000_000.0);
        assertEquals(43_926_153_846.15388, withFactoryDemand.householdRequirementCredits(), 0.001);
        assertEquals(7_150_769_230.76922, withFactoryDemand.publicRequirementCredits(), 0.001);
        assertEquals(10_000_000_000.0, withFactoryDemand.factoryRequirementCredits(), 0.001);
        var fromFactoryWorkforce = policy.dailyFundingRequirementForFactoryWorkforce(100, 1_000L);
        assertEquals(529.2307692308, fromFactoryWorkforce.householdRequirementCredits(), 1e-9);
        assertEquals(86.1538461538, fromFactoryWorkforce.publicRequirementCredits(), 1e-9);
        assertEquals(1_709.4017094017, fromFactoryWorkforce.factoryRequirementCredits(), 1e-8);
        var funding = policy.allocateServiceRequirement(100_000.0);
        assertEquals(86_000.0, funding.householdRequirementCredits(), 0.001);
        assertEquals(14_000.0, funding.publicRequirementCredits(), 0.001);
        assertEquals(100_000.0, funding.householdRequirementCredits() + funding.publicRequirementCredits(), 0.001);
    }

    @Test
    void facilityEfficiencySlidesFromDeficitPenaltyToSurplusBonus() {
        var policy = ServiceSectorPolicy.load();

        assertEquals(-0.30, policy.efficiencyModifier(0.0), 1e-9);
        assertEquals(-0.15, policy.efficiencyModifier(0.5), 1e-9);
        assertEquals(0.0, policy.efficiencyModifier(1.0), 1e-9);
        assertEquals(0.15, policy.efficiencyModifier(1.5), 1e-9);
        assertEquals(0.30, policy.efficiencyModifier(2.0), 1e-9);
        assertEquals(0.30, policy.efficiencyModifier(3.0), 1e-9);
        assertThrows(IllegalArgumentException.class, () -> policy.efficiencyModifier(-0.1));
        assertThrows(IllegalArgumentException.class, () -> policy.efficiencyModifier(Double.NaN));
    }

    @Test
    void serviceCategoriesUseDistinctProfessionsAndHouseholdStrata() {
        var policy = ServiceCategoryPolicy.load();
        assertEquals("service_worker", policy.operational().workerProfessionId());
        assertEquals("professional_service_worker", policy.professional().workerProfessionId());
        assertEquals(0.14, policy.operational().residentUnits(1, "basic"), 1e-9);
        assertEquals(0.08, policy.professional().residentUnits(1, "affluent"), 1e-9);
        assertEquals(35.0, policy.operational().referenceDailyWageCredits(), 1e-9);
        assertEquals(70.0, policy.professional().referenceDailyWageCredits(), 1e-9);
        assertEquals(0.18, policy.totalResidentUnits(1, "basic"), 1e-9);
        assertEquals(0.18, policy.totalResidentUnits(1, "comfortable"), 1e-9);
        assertEquals(0.18, policy.totalResidentUnits(1, "affluent"), 1e-9);
    }

    @Test
    void factoryServiceDemandAndSensitivityCanVaryByApplication() {
        var policy = ServiceCategoryPolicy.load();
        assertEquals(0.25, policy.factoryDemand(100, "food_processing").get("professional"), 1e-9);
        assertEquals(2.5, policy.factoryDemand(100, "electronics").get("professional"), 1e-9);
        assertEquals(1.0, policy.factoryDemand(100, "unprofiled_process").get("professional"), 1e-9);

        var account = ServiceSectorAccount.empty("body").settleAgainstCategories(
                100, 0, 0, 0, 0, 0, 20, 20, 10, 1,
                java.util.Map.of("operational", 10.0, "professional", 10.0),
                java.util.Map.of("operational", 10.0, "professional", 0.0));
        assertEquals(0.8, policy.weightedFactoryCoverage(account, "food_processing"), 1e-9);
        assertEquals(0.35, policy.weightedFactoryCoverage(account, "electronics"), 1e-9);
    }

    @Test
    void purchasedServiceSurplusImprovesFactoryAndHouseholdSatisfaction() {
        var required = Map.of("operational", 10.0, "professional", 10.0);
        var baseline = Map.of("operational", 5.0, "professional", 5.0);
        var delivered = Map.of("operational", 10.0, "professional", 5.0);
        var account = ServiceSectorAccount.empty("body").settleAgainstCategories(
                100, 0, 0, 0, 0, 0, 20, 10, 15, 1, required, baseline, delivered);
        var policy = ServiceCategoryPolicy.load();

        assertEquals(1.5, account.coverageRatio(), 1e-9);
        assertEquals(2.0, account.categoryCoverageRatio("operational"), 1e-9);
        assertEquals(1.0, account.categoryCoverageRatio("professional"), 1e-9);
        assertEquals(1.8, policy.weightedFactoryCoverage(account, "food_processing"), 1e-9);
        assertEquals(1.35, policy.weightedFactoryCoverage(account, "electronics"), 1e-9);
        assertEquals(1.7777777778, policy.householdCoverage("basic", account.categoryResults(), 0.0), 1e-9);
    }

    @Test
    void fundedServiceWorkforceScalesToActualDemandAndAvailableCash() {
        var policy = ServiceSectorPolicy.load();
        long workersNeeded = 2_000_000L;
        double demandUnits = workersNeeded * policy.serviceUnitsPerWorkerDay();
        double cash = workersNeeded
                * policy.serviceUnitCostCredits() * policy.serviceUnitsPerWorkerDay() + 1.0;

        assertEquals(workersNeeded,
                policy.fundedWorkerTargetForDemand(demandUnits, cash));
        assertEquals(0, policy.fundedWorkerTargetForDemand(demandUnits, 0));
    }

    @Test
    void policyRejectsInvalidFractionsAndNegativePopulation() {
        assertThrows(IllegalArgumentException.class, () -> new ServiceSectorPolicy(1.01, 0.86, 0.14, 25, 0.10));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSectorPolicy(Double.NaN, 0.86, 0.14, 25, 0.10));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSectorPolicy(0.58, 0.7, 0.2, 25, 0.10));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSectorPolicy(0.58, 0.86, 0.14, 0, 0.10));
        assertThrows(IllegalArgumentException.class, () -> new ServiceSectorPolicy(0.58, 0.86, 0.14, 25, 1.0));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceSectorPolicy(0.506, 0.86, 0.14, 25, 0.10,
                        0.0, 1.0, -0.30, 0.30, 2.0));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceSectorPolicy(0.506, 0.86, 0.14, 25, 0.10, -1.01, 0.30, 2.0));
        assertThrows(IllegalArgumentException.class,
                () -> new ServiceSectorPolicy(0.506, 0.86, 0.14, 25, 0.10, -0.30, 0.30, 1.0));
        assertThrows(IllegalArgumentException.class, () -> ServiceSectorPolicy.load().dailyRequiredServiceUnits(-1));
        assertThrows(IllegalArgumentException.class, () -> ServiceSectorPolicy.load().dailyServiceCapacityUnits(-1));
        assertThrows(IllegalArgumentException.class, () -> ServiceSectorPolicy.load().dailyFactoryRequirementUnits(-1));
        assertThrows(IllegalArgumentException.class,
                () -> ServiceSectorPolicy.load().allocateServiceRequirement(-1.0));
    }

    @Test
    void householdAndPublicRequirementsAreOnlyFundedByTheirOwnSources() {
        var plan = ServiceSectorPolicy.load().planFunding(100_000.0, 60_000.0, 5_000.0, 4_000.0);

        assertEquals(86_000.0, plan.householdRequiredCredits(), 0.001);
        assertEquals(14_000.0, plan.publicRequiredCredits(), 0.001);
        assertEquals(60_000.0, plan.householdFundedCredits(), 0.001);
        assertEquals(4_000.0, plan.publicPayrollAlreadyFundedCredits(), 0.001);
        assertEquals(5_000.0, plan.publicAdditionalFundingCredits(), 0.001);
        assertEquals(9_000.0, plan.publicFundedCredits(), 0.001);
        assertEquals(31_000.0, plan.householdUnfundedCredits() + plan.publicUnfundedCredits(), 0.001);
        assertEquals(69_000.0, plan.totalFundedCredits(), 0.001);
        assertEquals(60_000.0 / 86_000.0, plan.householdFundingFraction(), 1e-9);
        assertEquals(9_000.0 / 14_000.0, plan.publicFundingFraction(), 1e-9);
        assertEquals(0.69, plan.overallFundingFraction(), 1e-9);
    }

    @Test
    void factoryServiceDemandUsesFacilityFundsWithoutReducingResidentFunding() {
        var plan = ServiceSectorPolicy.load().planFunding(
                100.0, 40.0, 80.0, 10.0, 5.0, 20.0);

        assertEquals(86.0, plan.householdRequiredCredits(), 1e-9);
        assertEquals(14.0, plan.publicRequiredCredits(), 1e-9);
        assertEquals(40.0, plan.factoryRequiredCredits(), 1e-9);
        assertEquals(80.0, plan.householdFundedCredits(), 1e-9);
        assertEquals(14.0, plan.publicFundedCredits(), 1e-9);
        assertEquals(20.0, plan.factoryFundedCredits(), 1e-9);
        assertEquals(6.0, plan.householdUnfundedCredits(), 1e-9);
        assertEquals(0.0, plan.publicUnfundedCredits(), 1e-9);
        assertEquals(20.0, plan.factoryUnfundedCredits(), 1e-9);
        assertEquals(114.0, plan.totalFundedCredits(), 1e-9);
        assertEquals(26.0, plan.totalUnfundedCredits(), 1e-9);
    }

    @Test
    void serviceOutputIsPartialAndBoundedByFundingWorkersAndLocalInputs() {
        var policy = ServiceSectorPolicy.load();
        var plan = policy.planProduction(10, 10, 1_000, 0.5);

        assertEquals(10, plan.requiredUnits(), 1e-9);
        assertEquals(9.875, plan.deliveredUnits(), 1e-9);
        assertEquals(9.875, plan.workerOutputUnits(), 1e-9);
        assertEquals(337.6068376068, plan.receiptsCredits(), 1e-8);
        assertEquals(8.4401709402, plan.consumerGoodsInputCredits(), 1e-8);
        assertEquals(329.1666666666, plan.payrollCredits(), 1e-8);
        assertEquals(0.125, plan.unmetUnits(), 1e-9);

        var inputLimited = policy.planProduction(10, 8, 1_000, 0.5);
        assertEquals(8, inputLimited.deliveredUnits(), 1e-9);

        var moneyLimited = policy.planProduction(10, 10, 51.2820512821, 1.0);
        assertEquals(1.5, moneyLimited.deliveredUnits(), 1e-9);
        assertEquals(50, moneyLimited.payrollCredits(), 1e-8);

        var workerLimited = policy.planProduction(10, policy.dailyServiceCapacityUnits(2), 1_000, 1.0);
        assertEquals(2.1, workerLimited.deliveredUnits(), 1e-9);

        var lowOutputPolicy = new ServiceSectorPolicy(0.506, 0.86, 0.14, 25, 0.10,
                0.18, 0.5, -0.30, 0.30, 2.0);
        var lowerOutput = lowOutputPolicy.planProduction(10,
                lowOutputPolicy.dailyServiceCapacityUnits(8), 1_000, 1.0);
        assertEquals(4, lowerOutput.deliveredUnits(), 1e-9);
        assertEquals(55.5555555556, lowOutputPolicy.serviceUnitCostCredits(), 1e-8);
    }

    @Test
    void zeroConsumerGoodsShareDoesNotRequireAnInputPurchase() {
        var noInputPolicy = new ServiceSectorPolicy(0.506, 0.86, 0.14, 25, 0,
                0.18, 1.0, 0.05, -0.30, 0.30, 2.0, 0.0);

        var plan = noInputPolicy.planProduction(10, 10, 1_000, 0.0);

        assertEquals(10, plan.deliveredUnits(), 1e-9);
        assertEquals(250, plan.receiptsCredits(), 1e-9);
        assertEquals(0, plan.consumerGoodsInputCredits(), 1e-9);
        assertEquals(250, plan.payrollCredits(), 1e-9);
    }

    @Test
    void serviceProductionRejectsInvalidInputs() {
        var policy = ServiceSectorPolicy.load();

        assertThrows(IllegalArgumentException.class, () -> policy.planProduction(-1, 1, 100, 1));
        assertThrows(IllegalArgumentException.class, () -> policy.planProduction(1, -1, 100, 1));
        assertThrows(IllegalArgumentException.class, () -> policy.planProduction(1, 1, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> policy.planProduction(1, 1, 100, 1.1));
    }

    @Test
    void rejectsInvalidPayerBalances() {
        assertThrows(IllegalArgumentException.class,
                () -> ServiceSectorPolicy.load().planFunding(100.0, -1.0, 10.0));
        assertThrows(IllegalArgumentException.class,
                () -> ServiceSectorPolicy.load().planFunding(100.0, 10.0, Double.NaN));
    }

    @Test
    void existingPublicPayrollCannotOverfillItsRequirement() {
        var plan = ServiceSectorPolicy.load().planFunding(100_000.0, 86_000.0, 1_000_000.0, 20_000.0);

        assertEquals(14_000.0, plan.publicFundedCredits(), 0.001);
        assertEquals(0.0, plan.publicAdditionalFundingCredits(), 0.001);
        assertEquals(1.0, plan.publicFundingFraction(), 1e-9);
    }

    @Test
    void systemSpecificFundingShareOverridesTheScenarioDefault() {
        var funding = ServiceSectorPolicy.load().dailyResidentFundingRequirement(8_300_000_000L, 0.60);

        assertEquals(51_076_923_076.9231,
                funding.householdRequirementCredits() + funding.publicRequirementCredits(), 0.001);
        assertEquals(30_646_153_846.1538, funding.householdRequirementCredits(), 0.001);
        assertEquals(20_430_769_230.7692, funding.publicRequirementCredits(), 0.001);
    }

    @Test
    void zeroRequirementHasFullCoverageWithoutMovingMoney() {
        var plan = ServiceSectorPolicy.load().planFunding(0.0, 0.0, 0.0);

        assertEquals(1.0, plan.householdFundingFraction());
        assertEquals(1.0, plan.publicFundingFraction());
        assertEquals(1.0, plan.overallFundingFraction());
        assertEquals(0.0, plan.totalFundedCredits());
    }
}
