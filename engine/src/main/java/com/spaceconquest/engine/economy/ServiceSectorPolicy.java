package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.Profession;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Operating parameters and an indicative global services-employment reference. */
public record ServiceSectorPolicy(double globalServiceEmploymentReferenceFraction,
                                  double householdServiceRequirementShare,
                                  double publicServiceRequirementShare,
                                  double referenceDailyServiceWorkerWageCredits,
                                  double consumerGoodsOperatingCostShare,
                                  double serviceRequirementUnitsPerResidentDay,
                                  double serviceUnitsPerWorkerDay,
                                  double factoryServiceUnitsPerWorkerDay,
                                  double efficiencyDeficitFloor,
                                  double efficiencySurplusCap,
                                  double fullSurplusCoverageRatio,
                                  double unobservedServiceCoverage,
                                  double operatingCashReserveDays,
                                  String operatingInputMaterialId) {
    public record FundingSplit(double householdRequirementCredits, double publicRequirementCredits,
                              double factoryRequirementCredits) {
        public FundingSplit(double householdRequirementCredits, double publicRequirementCredits) {
            this(householdRequirementCredits, publicRequirementCredits, 0.0);
        }
    }

    public ServiceSectorPolicy(double globalServiceEmploymentReferenceFraction,
                               double householdServiceRequirementShare,
                               double publicServiceRequirementShare,
                               double referenceDailyServiceWorkerWageCredits,
                               double consumerGoodsOperatingCostShare) {
        this(globalServiceEmploymentReferenceFraction,
                householdServiceRequirementShare, publicServiceRequirementShare,
                referenceDailyServiceWorkerWageCredits, consumerGoodsOperatingCostShare,
                0.18, 1.05, 0.05,
                -0.30, 0.30, 2.0, 0.0, 10.0, "consumer_goods");
    }

    public ServiceSectorPolicy(double globalServiceEmploymentReferenceFraction,
                               double householdServiceRequirementShare,
                               double publicServiceRequirementShare,
                               double referenceDailyServiceWorkerWageCredits,
                               double consumerGoodsOperatingCostShare,
                               double efficiencyDeficitFloor,
                               double efficiencySurplusCap,
                               double fullSurplusCoverageRatio) {
        this(globalServiceEmploymentReferenceFraction,
                householdServiceRequirementShare, publicServiceRequirementShare,
                referenceDailyServiceWorkerWageCredits, consumerGoodsOperatingCostShare,
                0.18, 1.05, 0.05, efficiencyDeficitFloor, efficiencySurplusCap,
                fullSurplusCoverageRatio, 0.0, 10.0, "consumer_goods");
    }

    public ServiceSectorPolicy(double globalServiceEmploymentReferenceFraction,
                               double householdServiceRequirementShare,
                               double publicServiceRequirementShare,
                               double referenceDailyServiceWorkerWageCredits,
                               double consumerGoodsOperatingCostShare,
                               double serviceRequirementUnitsPerResidentDay,
                               double serviceUnitsPerWorkerDay,
                               double efficiencyDeficitFloor,
                               double efficiencySurplusCap,
                               double fullSurplusCoverageRatio) {
        this(globalServiceEmploymentReferenceFraction,
                householdServiceRequirementShare, publicServiceRequirementShare,
                referenceDailyServiceWorkerWageCredits, consumerGoodsOperatingCostShare,
                serviceRequirementUnitsPerResidentDay, serviceUnitsPerWorkerDay, 0.05,
                efficiencyDeficitFloor, efficiencySurplusCap, fullSurplusCoverageRatio, 0.0,
                10.0, "consumer_goods");
    }

    public ServiceSectorPolicy(double globalServiceEmploymentReferenceFraction,
                               double householdServiceRequirementShare,
                               double publicServiceRequirementShare,
                               double referenceDailyServiceWorkerWageCredits,
                               double consumerGoodsOperatingCostShare,
                               double serviceRequirementUnitsPerResidentDay,
                               double serviceUnitsPerWorkerDay,
                               double factoryServiceUnitsPerWorkerDay,
                               double efficiencyDeficitFloor,
                               double efficiencySurplusCap,
                               double fullSurplusCoverageRatio) {
        this(globalServiceEmploymentReferenceFraction,
                householdServiceRequirementShare, publicServiceRequirementShare,
                referenceDailyServiceWorkerWageCredits, consumerGoodsOperatingCostShare,
                serviceRequirementUnitsPerResidentDay, serviceUnitsPerWorkerDay,
                factoryServiceUnitsPerWorkerDay, efficiencyDeficitFloor, efficiencySurplusCap,
                fullSurplusCoverageRatio, 0.0, 10.0, "consumer_goods");
    }

    public ServiceSectorPolicy(double globalServiceEmploymentReferenceFraction,
                               double householdServiceRequirementShare,
                               double publicServiceRequirementShare,
                               double referenceDailyServiceWorkerWageCredits,
                               double consumerGoodsOperatingCostShare,
                               double serviceRequirementUnitsPerResidentDay,
                               double serviceUnitsPerWorkerDay,
                               double factoryServiceUnitsPerWorkerDay,
                               double efficiencyDeficitFloor,
                               double efficiencySurplusCap,
                               double fullSurplusCoverageRatio,
                               double unobservedServiceCoverage) {
        this(globalServiceEmploymentReferenceFraction,
                householdServiceRequirementShare, publicServiceRequirementShare,
                referenceDailyServiceWorkerWageCredits, consumerGoodsOperatingCostShare,
                serviceRequirementUnitsPerResidentDay, serviceUnitsPerWorkerDay,
                factoryServiceUnitsPerWorkerDay, efficiencyDeficitFloor, efficiencySurplusCap,
                fullSurplusCoverageRatio, unobservedServiceCoverage, 10.0, "consumer_goods");
    }

    /** Preserves the prior full policy constructor while adding a default working-capital horizon. */
    public ServiceSectorPolicy(double globalServiceEmploymentReferenceFraction,
                               double householdServiceRequirementShare,
                               double publicServiceRequirementShare,
                               double referenceDailyServiceWorkerWageCredits,
                               double consumerGoodsOperatingCostShare,
                               double serviceRequirementUnitsPerResidentDay,
                               double serviceUnitsPerWorkerDay,
                               double factoryServiceUnitsPerWorkerDay,
                               double efficiencyDeficitFloor,
                               double efficiencySurplusCap,
                               double fullSurplusCoverageRatio,
                               double unobservedServiceCoverage,
                               String operatingInputMaterialId) {
        this(globalServiceEmploymentReferenceFraction, householdServiceRequirementShare,
                publicServiceRequirementShare, referenceDailyServiceWorkerWageCredits,
                consumerGoodsOperatingCostShare, serviceRequirementUnitsPerResidentDay,
                serviceUnitsPerWorkerDay, factoryServiceUnitsPerWorkerDay, efficiencyDeficitFloor,
                efficiencySurplusCap, fullSurplusCoverageRatio, unobservedServiceCoverage,
                10.0, operatingInputMaterialId);
    }

    public ServiceSectorPolicy {
        if (!fraction(globalServiceEmploymentReferenceFraction)
                || !fraction(householdServiceRequirementShare)
                || !fraction(publicServiceRequirementShare)
                || Math.abs(householdServiceRequirementShare + publicServiceRequirementShare - 1.0) > 1e-9
                || !positive(referenceDailyServiceWorkerWageCredits)
                || !fraction(consumerGoodsOperatingCostShare)
                || consumerGoodsOperatingCostShare >= 1.0
                || !positive(serviceRequirementUnitsPerResidentDay)
                || !positive(serviceUnitsPerWorkerDay)
                || !positive(factoryServiceUnitsPerWorkerDay)
                || !Double.isFinite(efficiencyDeficitFloor)
                || efficiencyDeficitFloor < -1.0 || efficiencyDeficitFloor >= 0.0
                || !Double.isFinite(efficiencySurplusCap) || efficiencySurplusCap < 0.0
                || !Double.isFinite(fullSurplusCoverageRatio) || fullSurplusCoverageRatio <= 1.0
                || !fraction(unobservedServiceCoverage)
                || !positive(operatingCashReserveDays)
                || operatingInputMaterialId == null || operatingInputMaterialId.isBlank()) {
            throw new IllegalArgumentException("Invalid service-sector policy");
        }
    }

    /** Daily service need is scenario data and is separate from the employment benchmark. */
    public double dailyRequiredServiceUnits(long residentPopulation) {
        if (residentPopulation < 0) throw new IllegalArgumentException("Negative resident population");
        return residentPopulation * serviceRequirementUnitsPerResidentDay;
    }

    /** Output capacity for a staffed daily service workforce. */
    public double dailyServiceCapacityUnits(long serviceWorkers) {
        if (serviceWorkers < 0) throw new IllegalArgumentException("Negative service workforce");
        return serviceWorkers * serviceUnitsPerWorkerDay;
    }

    /** Demand and opening cash determine paid positions; the global reference is descriptive, not a cap. */
    public long fundedWorkerTargetForDemand(double requiredServiceUnits, double availableCredits) {
        if (!Double.isFinite(requiredServiceUnits) || requiredServiceUnits < 0.0
                || !Double.isFinite(availableCredits) || availableCredits < 0.0) {
            throw new IllegalArgumentException("Invalid service workforce demand or funding");
        }
        long workersNeeded = (long) Math.ceil(requiredServiceUnits / serviceUnitsPerWorkerDay);
        double dailyCostPerWorker = serviceUnitCostCredits() * serviceUnitsPerWorkerDay;
        long workersFunded = (long) Math.floor(availableCredits / dailyCostPerWorker);
        return Math.min(workersNeeded, workersFunded);
    }

    /** Factory demand grows with staffed operations and remains separate from resident demand. */
    public double dailyFactoryRequirementUnits(long activeFactoryWorkerDays) {
        if (activeFactoryWorkerDays < 0) throw new IllegalArgumentException("Negative factory worker-days");
        return activeFactoryWorkerDays * factoryServiceUnitsPerWorkerDay;
    }

    /**
     * Shared facility-efficiency adjustment from local delivered-service coverage.
     * Full required coverage is neutral, zero coverage reaches the deficit floor and
     * the configured surplus ratio reaches the bonus cap.
     */
    public double efficiencyModifier(double coverageRatio) {
        if (!Double.isFinite(coverageRatio) || coverageRatio < 0.0) {
            throw new IllegalArgumentException("Invalid service coverage ratio");
        }
        if (coverageRatio <= 1.0) return efficiencyDeficitFloor * (1.0 - coverageRatio);
        double surplusProgress = (coverageRatio - 1.0) / (fullSurplusCoverageRatio - 1.0);
        return efficiencySurplusCap * Math.clamp(surplusProgress, 0.0, 1.0);
    }

    public double efficiencyMultiplier(double coverageRatio) {
        return 1.0 + efficiencyModifier(coverageRatio);
    }

    public FundingSplit allocateServiceRequirement(double totalRequirementCredits) {
        return allocateServiceRequirement(totalRequirementCredits, householdServiceRequirementShare);
    }

    /** Splits resident-facing demand by policy while keeping factory purchases on their own payer. */
    public FundingSplit allocateResidentAndFactoryRequirement(double residentRequirementCredits,
                                                              double factoryRequirementCredits) {
        return allocateServiceRequirement(residentRequirementCredits, householdServiceRequirementShare,
                factoryRequirementCredits);
    }

    public FundingSplit allocateServiceRequirement(double totalRequirementCredits,
                                                   double householdRequirementShare) {
        return allocateServiceRequirement(totalRequirementCredits, householdRequirementShare, 0.0);
    }

    public FundingSplit allocateServiceRequirement(double residentRequirementCredits,
                                                   double householdRequirementShare,
                                                   double factoryRequirementCredits) {
        if (!Double.isFinite(residentRequirementCredits) || residentRequirementCredits < 0.0
                || !Double.isFinite(factoryRequirementCredits) || factoryRequirementCredits < 0.0) {
            throw new IllegalArgumentException("Invalid service requirement");
        }
        if (!fraction(householdRequirementShare)) {
            throw new IllegalArgumentException("Invalid household service requirement share");
        }
        return new FundingSplit(residentRequirementCredits * householdRequirementShare,
                residentRequirementCredits * (1.0 - householdRequirementShare), factoryRequirementCredits);
    }

    /** Funding need for the resident service requirement, independent of employment comparisons. */
    public FundingSplit dailyFundingRequirement(long residentPopulation) {
        return dailyFundingRequirementWithFactoryCredits(residentPopulation, 0.0);
    }

    /** Resident funding requirement with an explicit household share. */
    public FundingSplit dailyResidentFundingRequirement(long residentPopulation,
                                                        double householdRequirementShare) {
        double totalCredits = dailyRequiredServiceUnits(residentPopulation) * serviceUnitCostCredits();
        return allocateServiceRequirement(totalCredits, householdRequirementShare);
    }

    /** Resident service demand plus factory support paid from facility funds. */
    public FundingSplit dailyFundingRequirementWithFactoryCredits(long residentPopulation,
                                                                   double factoryRequirementCredits) {
        double totalCredits = dailyRequiredServiceUnits(residentPopulation) * serviceUnitCostCredits();
        return allocateResidentAndFactoryRequirement(totalCredits, factoryRequirementCredits);
    }

    /** Resident service demand plus factory support derived from active factory worker-days. */
    public FundingSplit dailyFundingRequirementForFactoryWorkforce(long residentPopulation,
                                                                     long activeFactoryWorkerDays) {
        double factoryCredits = dailyFactoryRequirementUnits(activeFactoryWorkerDays) * serviceUnitCostCredits();
        return dailyFundingRequirementWithFactoryCredits(residentPopulation, factoryCredits);
    }

    public double dailyFactoryRequirementCredits(long activeFactoryWorkerDays) {
        return dailyFactoryRequirementUnits(activeFactoryWorkerDays) * serviceUnitCostCredits();
    }

    public double serviceUnitCostCredits() {
        return referenceDailyServiceWorkerWageCredits
                / serviceUnitsPerWorkerDay / (1.0 - consumerGoodsOperatingCostShare);
    }

    /** Converts a cash reserve into the daily operating budget it is intended to support. */
    public double dailyOperatingBudgetFromCash(double cashCredits) {
        if (!Double.isFinite(cashCredits) || cashCredits < 0.0)
            throw new IllegalArgumentException("Invalid service working capital");
        return cashCredits / operatingCashReserveDays;
    }

    /** Converts current funds, staffed labor and local consumer-goods supply into partial service output. */
    public ServiceSectorProductionPlan planProduction(double requiredUnits, double availableWorkerOutputUnits,
                                                       double availableCredits,
                                                       double consumerGoodsSupplyFraction) {
        if (!Double.isFinite(requiredUnits) || requiredUnits < 0.0
                || !Double.isFinite(availableWorkerOutputUnits) || availableWorkerOutputUnits < 0.0
                || !Double.isFinite(availableCredits) || availableCredits < 0.0
                || !fraction(consumerGoodsSupplyFraction)) {
            throw new IllegalArgumentException("Invalid service production inputs");
        }
        double unitCost = serviceUnitCostCredits();
        double fundedUnits = unitCost <= 0 ? 0 : availableCredits / unitCost;
        double inputCoverageMultiplier = 1.0 - consumerGoodsOperatingCostShare
                * (1.0 - consumerGoodsSupplyFraction);
        double inputLimitedUnits = requiredUnits * inputCoverageMultiplier;
        double delivered = Math.min(requiredUnits, Math.min(availableWorkerOutputUnits,
                Math.min(fundedUnits, inputLimitedUnits)));
        double receipts = delivered * unitCost;
        double inputCosts = receipts * consumerGoodsOperatingCostShare;
        return new ServiceSectorProductionPlan(requiredUnits, delivered, delivered,
                receipts, inputCosts, receipts - inputCosts, requiredUnits - delivered);
    }

    public ServiceFundingPlan planFunding(double totalRequirementCredits,
                                          double householdFundsCredits,
                                          double publicAppropriationCredits) {
        return planFunding(totalRequirementCredits, householdFundsCredits, publicAppropriationCredits, 0.0, 0.0);
    }

    public ServiceFundingPlan planFunding(double totalRequirementCredits,
                                          double householdFundsCredits,
                                          double remainingPublicAppropriationCredits,
                                          double publicPayrollAlreadyFundedCredits) {
        FundingSplit split = allocateServiceRequirement(totalRequirementCredits);
        return ServiceFundingPlan.settle(split, householdFundsCredits,
                remainingPublicAppropriationCredits, publicPayrollAlreadyFundedCredits, 0.0);
    }

    public ServiceFundingPlan planFunding(double residentRequirementCredits, double factoryRequirementCredits,
                                          double householdFundsCredits, double remainingPublicAppropriationCredits,
                                          double publicPayrollAlreadyFundedCredits, double factoryFundsCredits) {
        FundingSplit split = allocateResidentAndFactoryRequirement(residentRequirementCredits,
                factoryRequirementCredits);
        return ServiceFundingPlan.settle(split, householdFundsCredits, remainingPublicAppropriationCredits,
                publicPayrollAlreadyFundedCredits, factoryFundsCredits);
    }

    public ServiceFundingPlan planFunding(double totalRequirementCredits,
                                          double householdFundsCredits,
                                          double remainingPublicAppropriationCredits,
                                          double publicPayrollAlreadyFundedCredits,
                                          double householdRequirementShare) {
        FundingSplit split = allocateServiceRequirement(totalRequirementCredits, householdRequirementShare);
        return ServiceFundingPlan.settle(split, householdFundsCredits,
                remainingPublicAppropriationCredits, publicPayrollAlreadyFundedCredits, 0.0);
    }

    public static ServiceSectorPolicy load() {
        return Loaded.VALUE;
    }

    static void validateReferenceWage(ServiceSectorPolicy policy, double professionWage) {
        if (!Double.isFinite(professionWage)
                || Math.abs(policy.referenceDailyServiceWorkerWageCredits() - professionWage) > 1e-9) {
            throw new IllegalStateException("Service-sector reference wage must match the service_worker profession wage");
        }
    }

    private static boolean fraction(double value) {
        return Double.isFinite(value) && value >= 0.0 && value <= 1.0;
    }

    private static boolean positive(double value) {
        return Double.isFinite(value) && value > 0.0;
    }

    private static final class Loaded {
        private static final ServiceSectorPolicy VALUE = read();

        private static ServiceSectorPolicy read() {
            try (var input = ServiceSectorPolicy.class.getResourceAsStream("/service_sector_policy.json")) {
                if (input == null) throw new IOException("Missing service-sector policy");
                ServiceSectorPolicy policy = new ObjectMapper().readValue(input, ServiceSectorPolicy.class);
                validateReferenceWage(policy, Profession.getBaseWageForProfession("service_worker"));
                return policy;
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}
