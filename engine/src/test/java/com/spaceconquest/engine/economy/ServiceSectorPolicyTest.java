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

        ServiceSectorPolicy.validateReferenceWage(policy, 14.0);
        assertThrows(IllegalStateException.class,
                () -> ServiceSectorPolicy.validateReferenceWage(policy, 40.0));
    }

    @Test
    void serviceCategoriesSeparateDemandWithoutDuplicatingTheExistingAggregateEnvelope() {
        var policy = ServiceCategoryPolicy.load();

        assertEquals(0.18, policy.totalResidentUnits(1, "basic"), 1e-9);
        assertEquals(0.18, policy.totalResidentUnits(1, "comfortable"), 1e-9);
        assertEquals(0.18, policy.totalResidentUnits(1, "affluent"), 1e-9);
        assertEquals(0.035, policy.basic().factoryUnitsPerWorkerDay(), 1e-9);
        assertEquals(0.01, policy.skilled().factoryUnitsPerWorkerDay(), 1e-9);
        assertEquals(0.005, policy.professional().factoryUnitsPerWorkerDay(), 1e-9);
        assertEquals(14.0, policy.basic().referenceDailyWageCredits(), 1e-9);
        assertEquals(35.0, policy.skilled().referenceDailyWageCredits(), 1e-9);
        assertEquals(150.0, policy.professional().referenceDailyWageCredits(), 1e-9);
        assertTrue(policy.skilled().dailyUnitCostCredits() > policy.basic().dailyUnitCostCredits());
        assertTrue(policy.professional().dailyUnitCostCredits() > policy.skilled().dailyUnitCostCredits());
        assertTrue(policy.residentRequirementCredits(1, "affluent")
                > policy.residentRequirementCredits(1, "basic"));
    }

    @Test
    void eachTierPriceSplitsGrossPayBetweenCashWagesAndOperatingGoods() {
        var categories = ServiceCategoryPolicy.load();
        var aggregate = ServiceSectorPolicy.load();

        for (var category : categories.categories().values()) {
            assertEquals(aggregate.consumerGoodsOperatingCostShare(),
                    category.consumerGoodsOperatingCostShare(), 1e-9);
            double grossReceipts = category.dailyUnitCostCredits() * category.unitsPerWorkerDay();
            assertEquals(category.referenceDailyWageCredits(), grossReceipts, 1e-9);
            assertEquals(category.dailyCashWageCredits(),
                    grossReceipts * (1.0 - category.consumerGoodsOperatingCostShare()), 1e-9);
        }
    }

    @Test
    void operatingInputForecastUsesEachCategoryInputShare() {
        var basic = new ServiceCategoryPolicy.Category("service_worker", 14, 1.05,
                Map.of("basic", 0.14, "comfortable", 0.10, "affluent", 0.06, "artisan", 0.07),
                0.035, 0.04, 0.10, 0.5);
        var skilled = new ServiceCategoryPolicy.Category("skilled_service_worker", 35, 1.05,
                Map.of("basic", 0.03, "comfortable", 0.05, "affluent", 0.06, "artisan", 0.015),
                0.01, 0.005, 0.10, 0.25);
        var professional = new ServiceCategoryPolicy.Category("professional_service_worker", 70, 1.05,
                Map.of("basic", 0.01, "comfortable", 0.03, "affluent", 0.06, "artisan", 0.005),
                0.005, 0.005, 0.20, 0.25);
        var policy = new ServiceCategoryPolicy(Map.of("basic", basic, "skilled", skilled,
                "professional", professional));
        var demand = Map.of("basic", 10.0, "skilled", 5.0, "professional", 5.0);

        double expected = 10 * basic.dailyUnitCostCredits() * 0.10
                + 5 * skilled.dailyUnitCostCredits() * 0.10
                + 5 * professional.dailyUnitCostCredits() * 0.20;
        assertEquals(expected, policy.operatingInputCostCredits(demand), 1e-9);
    }

    @Test void serviceTiersAreDataDefinedPaidProfessions() throws Exception {
        var workers = DataModelLoader.loadProfessions().stream()
                .filter(profession -> java.util.Set.of("service_worker", "skilled_service_worker",
                        "professional_service_worker").contains(profession.id()))
                .toList();
        assertEquals(3, workers.size());
        assertEquals(14.0, workers.stream().filter(worker -> worker.id().equals("service_worker"))
                .findFirst().orElseThrow().baseWageCreditsPerTurn(), 1e-9);
        assertEquals(14.0, ServiceSectorPolicy.load().referenceDailyServiceWorkerWageCredits(), 1e-9);
        assertEquals("comfortable", HouseholdDemandPolicy.load().stratum("skilled_service_worker"));
    }

    @Test
    void globalEmploymentReferenceIsSeparateFromLocalServiceOperations() {
        var policy = ServiceSectorPolicy.load();

        assertEquals(0.506, policy.globalServiceEmploymentReferenceFraction());
        assertEquals(0.50, policy.householdServiceRequirementShare());
        assertEquals(0.50, policy.publicServiceRequirementShare());
        assertEquals(14.0, policy.referenceDailyServiceWorkerWageCredits());
        assertEquals(0.05, policy.consumerGoodsOperatingCostShare());
        assertEquals("consumer_goods", policy.operatingInputMaterialId());
        assertEquals(0.18, policy.serviceRequirementUnitsPerResidentDay());
        assertEquals(1.05, policy.serviceUnitsPerWorkerDay());
        assertEquals(0.05, policy.factoryServiceUnitsPerWorkerDay());
        assertEquals(0.75, policy.unobservedServiceCoverage());
        assertEquals(1_494_000_000.0, policy.dailyRequiredServiceUnits(8_300_000_000L), 0.001);
        assertEquals(1_050.0, policy.dailyServiceCapacityUnits(1_000));
        assertEquals(50.0, policy.dailyFactoryRequirementUnits(1_000));
        assertEquals(666.6666666667, policy.dailyFactoryRequirementCredits(1_000), 1e-8);
        var residentFunding = policy.dailyFundingRequirement(8_300_000_000L);
        assertEquals(9_960_000_000.0, residentFunding.householdRequirementCredits(), 0.001);
        assertEquals(9_960_000_000.0, residentFunding.publicRequirementCredits(), 0.001);
        var withFactoryDemand = policy.dailyFundingRequirementWithFactoryCredits(8_300_000_000L,
                10_000_000_000.0);
        assertEquals(9_960_000_000.0, withFactoryDemand.householdRequirementCredits(), 0.001);
        assertEquals(9_960_000_000.0, withFactoryDemand.publicRequirementCredits(), 0.001);
        assertEquals(10_000_000_000.0, withFactoryDemand.factoryRequirementCredits(), 0.001);
        var fromFactoryWorkforce = policy.dailyFundingRequirementForFactoryWorkforce(100, 1_000L);
        assertEquals(120.0, fromFactoryWorkforce.householdRequirementCredits(), 1e-9);
        assertEquals(120.0, fromFactoryWorkforce.publicRequirementCredits(), 1e-9);
        assertEquals(666.6666666667, fromFactoryWorkforce.factoryRequirementCredits(), 1e-8);
        var funding = policy.allocateServiceRequirement(100_000.0);
        assertEquals(50_000.0, funding.householdRequirementCredits(), 0.001);
        assertEquals(50_000.0, funding.publicRequirementCredits(), 0.001);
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
        assertEquals("service_worker", policy.basic().workerProfessionId());
        assertEquals("skilled_service_worker", policy.skilled().workerProfessionId());
        assertEquals("professional_service_worker", policy.professional().workerProfessionId());
        assertEquals(0.14, policy.basic().residentUnits(1, "basic"), 1e-9);
        assertEquals(0.05, policy.skilled().residentUnits(1, "comfortable"), 1e-9);
        assertEquals(0.06, policy.professional().residentUnits(1, "affluent"), 1e-9);
        assertEquals(0.07, policy.basic().residentUnits(1, "artisan"), 1e-9);
        assertEquals(14.0, policy.basic().referenceDailyWageCredits(), 1e-9);
        assertEquals(35.0, policy.skilled().referenceDailyWageCredits(), 1e-9);
        assertEquals(150.0, policy.professional().referenceDailyWageCredits(), 1e-9);
        assertEquals(0.18, policy.totalResidentUnits(1, "basic"), 1e-9);
        assertEquals(0.18, policy.totalResidentUnits(1, "comfortable"), 1e-9);
        assertEquals(0.18, policy.totalResidentUnits(1, "affluent"), 1e-9);
        assertEquals(0.09, policy.totalResidentUnits(1, "artisan"), 1e-9);
    }

    @Test
    void factoryServiceDemandAndSensitivityCanVaryByApplication() {
        var policy = ServiceCategoryPolicy.load();
        assertEquals(0.25, policy.factoryDemand(100, "food_processing").get("professional"), 1e-9);
        assertEquals(2.0, policy.factoryDemand(100, "electronics").get("professional"), 1e-9);
        assertEquals(0.5, policy.factoryDemand(100, "unprofiled_process").get("professional"), 1e-9);

        var account = ServiceDeliveryRecord.empty("body").settleAgainstCategories(
                100, 0, 0, 0, 0, 0, 20, 20, 10, 1,
                java.util.Map.of("basic", 10.0, "skilled", 0.0, "professional", 10.0),
                java.util.Map.of("basic", 10.0, "skilled", 0.0, "professional", 0.0));
        assertEquals(0.9, policy.weightedFactoryCoverage(account, "food_processing"), 1e-9);
        assertEquals(0.60, policy.weightedFactoryCoverage(account, "electronics"), 1e-9);
    }

    @Test
    void purchasedServiceSurplusImprovesFactoryAndHouseholdSatisfaction() {
        var required = Map.of("basic", 10.0, "skilled", 10.0, "professional", 10.0);
        var baseline = Map.of("basic", 5.0, "skilled", 2.5, "professional", 2.5);
        var delivered = Map.of("basic", 10.0, "skilled", 2.5, "professional", 2.5);
        var account = ServiceDeliveryRecord.empty("body").settleAgainstCategories(
                100, 0, 0, 0, 0, 0, 30, 10, 15, 1, required, baseline, delivered);
        var policy = ServiceCategoryPolicy.load();

        assertEquals(1.5, account.coverageRatio(), 1e-9);
        assertEquals(2.0, account.categoryCoverageRatio("basic"), 1e-9);
        assertEquals(1.0, account.categoryCoverageRatio("skilled"), 1e-9);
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

        assertEquals(50_000.0, plan.householdRequiredCredits(), 0.001);
        assertEquals(50_000.0, plan.publicRequiredCredits(), 0.001);
        assertEquals(50_000.0, plan.householdFundedCredits(), 0.001);
        assertEquals(4_000.0, plan.publicPayrollAlreadyFundedCredits(), 0.001);
        assertEquals(5_000.0, plan.publicAdditionalFundingCredits(), 0.001);
        assertEquals(9_000.0, plan.publicFundedCredits(), 0.001);
        assertEquals(41_000.0, plan.householdUnfundedCredits() + plan.publicUnfundedCredits(), 0.001);
        assertEquals(59_000.0, plan.totalFundedCredits(), 0.001);
        assertEquals(1.0, plan.householdFundingFraction(), 1e-9);
        assertEquals(9_000.0 / 50_000.0, plan.publicFundingFraction(), 1e-9);
        assertEquals(0.59, plan.overallFundingFraction(), 1e-9);
    }

    @Test
    void factoryServiceDemandUsesFacilityFundsWithoutReducingResidentFunding() {
        var plan = ServiceSectorPolicy.load().planFunding(
                100.0, 40.0, 80.0, 10.0, 5.0, 20.0);

        assertEquals(50.0, plan.householdRequiredCredits(), 1e-9);
        assertEquals(50.0, plan.publicRequiredCredits(), 1e-9);
        assertEquals(40.0, plan.factoryRequiredCredits(), 1e-9);
        assertEquals(50.0, plan.householdFundedCredits(), 1e-9);
        assertEquals(15.0, plan.publicFundedCredits(), 1e-9);
        assertEquals(20.0, plan.factoryFundedCredits(), 1e-9);
        assertEquals(0.0, plan.householdUnfundedCredits(), 1e-9);
        assertEquals(35.0, plan.publicUnfundedCredits(), 1e-9);
        assertEquals(20.0, plan.factoryUnfundedCredits(), 1e-9);
        assertEquals(85.0, plan.totalFundedCredits(), 1e-9);
        assertEquals(55.0, plan.totalUnfundedCredits(), 1e-9);
    }

    @Test
    void serviceOutputIsPartialAndBoundedByFundingWorkersAndLocalInputs() {
        var policy = ServiceSectorPolicy.load();
        var plan = policy.planProduction(10, 10, 1_000, 0.5);

        assertEquals(10, plan.requiredUnits(), 1e-9);
        assertEquals(9.75, plan.deliveredUnits(), 1e-9);
        assertEquals(9.75, plan.workerOutputUnits(), 1e-9);
        assertEquals(130.0, plan.receiptsCredits(), 1e-8);
        assertEquals(6.5, plan.consumerGoodsInputCredits(), 1e-8);
        assertEquals(123.5, plan.payrollCredits(), 1e-8);
        assertEquals(0.25, plan.unmetUnits(), 1e-9);

        var inputLimited = policy.planProduction(10, 8, 1_000, 0.5);
        assertEquals(8, inputLimited.deliveredUnits(), 1e-9);

        var moneyLimited = policy.planProduction(10, 10, 50.0, 1.0);
        assertEquals(3.75, moneyLimited.deliveredUnits(), 1e-9);
        assertEquals(47.5, moneyLimited.payrollCredits(), 1e-8);

        var workerLimited = policy.planProduction(10, policy.dailyServiceCapacityUnits(2), 1_000, 1.0);
        assertEquals(2.1, workerLimited.deliveredUnits(), 1e-9);

        var lowOutputPolicy = new ServiceSectorPolicy(0.506, 0.86, 0.14, 25, 0.10,
                0.18, 0.5, -0.30, 0.30, 2.0);
        var lowerOutput = lowOutputPolicy.planProduction(10,
                lowOutputPolicy.dailyServiceCapacityUnits(8), 1_000, 1.0);
        assertEquals(4, lowerOutput.deliveredUnits(), 1e-9);
        assertEquals(50.0, lowOutputPolicy.serviceUnitCostCredits(), 1e-8);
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

        assertEquals(50_000.0, plan.publicFundedCredits(), 0.001);
        assertEquals(30_000.0, plan.publicAdditionalFundingCredits(), 0.001);
        assertEquals(1.0, plan.publicFundingFraction(), 1e-9);
    }

    @Test
    void systemSpecificFundingShareOverridesTheScenarioDefault() {
        var funding = ServiceSectorPolicy.load().dailyResidentFundingRequirement(8_300_000_000L, 0.60);

        assertEquals(19_920_000_000.0,
                funding.householdRequirementCredits() + funding.publicRequirementCredits(), 0.001);
        assertEquals(11_952_000_000.0, funding.householdRequirementCredits(), 0.001);
        assertEquals(7_968_000_000.0, funding.publicRequirementCredits(), 0.001);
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
