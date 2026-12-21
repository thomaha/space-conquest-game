package com.spaceconquest.engine.industry;

import java.util.Map;
import java.util.List;

/** Persistent unsold stock, payroll staffing and the most recent day's facility flows and transactions. */
public record IndustryAccount(
        String facilityId,
        Map<String, Double> unsoldStockKg,
        Map<String, Double> producedKg,
        Map<String, Double> soldKg,
        double inputCostsCredits,
        double wageCostsCredits,
        double salesCredits,
        double tariffCredits,
        double generatedKwh,
        double powerCostsCredits,
        double operatingCashCredits,
        boolean publicSubsidyEnabled,
        double subsidyCredits,
        double maintenanceCostsCredits,
        double maintenanceCoverageFraction,
        int paidWorkers,
        RefineryState refineryState,
        FarmingState farmingState,
        OreInventory oreInventory,
        List<PendingProduction> pendingProduction,
        Map<String, Double> capturedKg,
        Map<String, Double> inputStockKg,
        OreInventory inputOreInventory,
        Map<String, Double> householdRetainedKg,
        double assetConditionFraction
) {
    public IndustryAccount {
        unsoldStockKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(unsoldStockKg);
        producedKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(producedKg);
        soldKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(soldKg);
        generatedKwh = com.spaceconquest.engine.PhysicalUnitRounding.kilowattHours(generatedKwh);
        refineryState = refineryState == null ? RefineryState.empty() : refineryState;
        farmingState = farmingState == null ? FarmingState.empty() : farmingState;
        oreInventory = oreInventory == null ? OreInventory.empty() : oreInventory.aligned(unsoldStockKg);
        pendingProduction = pendingProduction == null ? List.of() : List.copyOf(pendingProduction);
        capturedKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(capturedKg);
        inputStockKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(inputStockKg);
        inputOreInventory = inputOreInventory == null ? OreInventory.empty() : inputOreInventory.aligned(inputStockKg);
        householdRetainedKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(householdRetainedKg);
        if (!Double.isFinite(maintenanceCoverageFraction)) maintenanceCoverageFraction = 1.0;
        maintenanceCoverageFraction = Math.clamp(maintenanceCoverageFraction, 0.0, 1.0);
        if (!Double.isFinite(assetConditionFraction)) assetConditionFraction = 1.0;
        assetConditionFraction = Math.clamp(assetConditionFraction, 0.0, 1.0);
    }

    public IndustryAccount(String facilityId, Map<String, Double> unsoldStockKg, Map<String, Double> producedKg,
                           Map<String, Double> soldKg, double inputCostsCredits, double wageCostsCredits,
                           double salesCredits, double tariffCredits, double generatedKwh, double powerCostsCredits,
                           double operatingCashCredits, boolean publicSubsidyEnabled, double subsidyCredits,
                           double maintenanceCostsCredits, double maintenanceCoverageFraction, int paidWorkers,
                           RefineryState refineryState, FarmingState farmingState, OreInventory oreInventory,
                           List<PendingProduction> pendingProduction, Map<String, Double> capturedKg,
                           Map<String, Double> inputStockKg, Map<String, Double> householdRetainedKg,
                           double assetConditionFraction) {
        this(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits, wageCostsCredits, salesCredits,
                tariffCredits, generatedKwh, powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits, maintenanceCoverageFraction, paidWorkers, refineryState,
                farmingState, oreInventory, pendingProduction, capturedKg, inputStockKg, OreInventory.empty(),
                householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount(String facilityId, Map<String, Double> unsoldStockKg,
                           Map<String, Double> producedKg, Map<String, Double> soldKg,
                           double inputCostsCredits, double wageCostsCredits, double salesCredits,
                           double tariffCredits, double generatedKwh, double powerCostsCredits,
                           double operatingCashCredits, boolean publicSubsidyEnabled, double subsidyCredits,
                           double maintenanceCostsCredits, double maintenanceCoverageFraction, int paidWorkers,
                           RefineryState refineryState, FarmingState farmingState, OreInventory oreInventory,
                           List<PendingProduction> pendingProduction, Map<String, Double> capturedKg,
                           Map<String, Double> inputStockKg, Map<String, Double> householdRetainedKg) {
        this(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits, wageCostsCredits, salesCredits,
                tariffCredits, generatedKwh, powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits, maintenanceCoverageFraction, paidWorkers, refineryState,
                farmingState, oreInventory, pendingProduction, capturedKg, inputStockKg, householdRetainedKg, 1.0);
    }

    public IndustryAccount(String facilityId, Map<String, Double> unsoldStockKg,
                           Map<String, Double> producedKg, Map<String, Double> soldKg,
                           double inputCostsCredits, double wageCostsCredits, double salesCredits,
                           double tariffCredits, double generatedKwh, double powerCostsCredits,
                           double operatingCashCredits, boolean publicSubsidyEnabled, double subsidyCredits,
                           double maintenanceCostsCredits, double maintenanceCoverageFraction, int paidWorkers,
                           RefineryState refineryState, FarmingState farmingState, OreInventory oreInventory,
                           List<PendingProduction> pendingProduction, Map<String, Double> capturedKg,
                           Map<String, Double> inputStockKg) {
        this(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits, wageCostsCredits,
                salesCredits, tariffCredits, generatedKwh, powerCostsCredits, operatingCashCredits,
                publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits, maintenanceCoverageFraction,
                paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, capturedKg,
                inputStockKg, Map.of());
    }

    public IndustryAccount(String facilityId, Map<String, Double> unsoldStockKg, Map<String, Double> producedKg,
                           Map<String, Double> soldKg, double inputCostsCredits, double wageCostsCredits,
                           double salesCredits, double tariffCredits, double generatedKwh, double powerCostsCredits,
                           double operatingCashCredits, boolean publicSubsidyEnabled, double subsidyCredits,
                           double maintenanceCostsCredits, double maintenanceCoverageFraction, int paidWorkers,
                           RefineryState refineryState, FarmingState farmingState, OreInventory oreInventory,
                           List<PendingProduction> pendingProduction, Map<String, Double> capturedKg) {
        this(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits, wageCostsCredits, salesCredits,
                tariffCredits, generatedKwh, powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits, maintenanceCoverageFraction, paidWorkers, refineryState,
                farmingState, oreInventory, pendingProduction, capturedKg, Map.of());
    }

    public IndustryAccount(String facilityId, Map<String, Double> unsoldStockKg, Map<String, Double> producedKg,
                           Map<String, Double> soldKg, double inputCostsCredits, double wageCostsCredits,
                           double salesCredits, double tariffCredits, double generatedKwh, double powerCostsCredits,
                           double operatingCashCredits, boolean publicSubsidyEnabled, double subsidyCredits,
                           double maintenanceCostsCredits, int paidWorkers, RefineryState refineryState,
                           FarmingState farmingState, OreInventory oreInventory, List<PendingProduction> pendingProduction,
                           Map<String, Double> capturedKg) {
        this(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits, wageCostsCredits, salesCredits,
                tariffCredits, generatedKwh, powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits, 1.0, paidWorkers, refineryState, farmingState,
                oreInventory, pendingProduction, capturedKg);
    }

    public IndustryAccount(String facilityId, Map<String, Double> unsoldStockKg, Map<String, Double> producedKg,
                           Map<String, Double> soldKg, double inputCostsCredits, double wageCostsCredits,
                           double salesCredits, double tariffCredits, double generatedKwh, double powerCostsCredits,
                           double operatingCashCredits, boolean publicSubsidyEnabled, double subsidyCredits,
                           double maintenanceCostsCredits, int paidWorkers, RefineryState refineryState,
                           FarmingState farmingState, OreInventory oreInventory, List<PendingProduction> pendingProduction) {
        this(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits, wageCostsCredits,
                salesCredits, tariffCredits, generatedKwh, powerCostsCredits, operatingCashCredits,
                publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits, paidWorkers,
                refineryState, farmingState, oreInventory, pendingProduction, Map.of());
    }

    public IndustryAccount(String facilityId, Map<String, Double> unsoldStockKg, Map<String, Double> producedKg,
                           Map<String, Double> soldKg, double inputCostsCredits, double wageCostsCredits,
                           double salesCredits, double tariffCredits, double generatedKwh, double powerCostsCredits,
                           double operatingCashCredits, boolean publicSubsidyEnabled, double subsidyCredits,
                           double maintenanceCostsCredits, int paidWorkers, RefineryState refineryState,
                           FarmingState farmingState) {
        this(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits, wageCostsCredits, salesCredits,
                tariffCredits, generatedKwh, powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits, paidWorkers, refineryState, farmingState, null);
    }

    public IndustryAccount(String facilityId, Map<String, Double> unsoldStockKg, Map<String, Double> producedKg,
                           Map<String, Double> soldKg, double inputCostsCredits, double wageCostsCredits,
                           double salesCredits, double tariffCredits, double generatedKwh, double powerCostsCredits,
                           double operatingCashCredits, boolean publicSubsidyEnabled, double subsidyCredits,
                           double maintenanceCostsCredits, int paidWorkers, RefineryState refineryState,
                           FarmingState farmingState, OreInventory oreInventory) {
        this(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits, wageCostsCredits, salesCredits,
                tariffCredits, generatedKwh, powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits, paidWorkers, refineryState, farmingState, oreInventory, List.of());
    }

    public IndustryAccount withPendingProduction(List<PendingProduction> pending) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits,
                wageCostsCredits, salesCredits, tariffCredits, generatedKwh, powerCostsCredits,
                operatingCashCredits, publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits,
                maintenanceCoverageFraction, paidWorkers, refineryState, farmingState, oreInventory, pending, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withOreInventory(OreInventory inventory) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits,
                wageCostsCredits, salesCredits, tariffCredits, generatedKwh, powerCostsCredits,
                operatingCashCredits, publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits,
                maintenanceCoverageFraction, paidWorkers, refineryState, farmingState, inventory, pendingProduction, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withCapturedKg(Map<String, Double> captured) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits,
                wageCostsCredits, salesCredits, tariffCredits, generatedKwh, powerCostsCredits,
                operatingCashCredits, publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits,
                maintenanceCoverageFraction, paidWorkers, refineryState, farmingState, oreInventory,
                pendingProduction, captured, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount(String facilityId, Map<String, Double> unsoldStockKg, Map<String, Double> producedKg,
                           Map<String, Double> soldKg, double inputCostsCredits, double wageCostsCredits,
                           double salesCredits, double tariffCredits, double generatedKwh, double powerCostsCredits,
                           double operatingCashCredits, boolean publicSubsidyEnabled, double subsidyCredits,
                           double maintenanceCostsCredits, int paidWorkers) {
        this(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits, wageCostsCredits, salesCredits,
                tariffCredits, generatedKwh, powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits, paidWorkers, null);
    }

    public IndustryAccount(String facilityId, Map<String, Double> unsoldStockKg,
                           Map<String, Double> producedKg, Map<String, Double> soldKg,
                           double inputCostsCredits, double wageCostsCredits, double salesCredits,
                           double tariffCredits, double generatedKwh, double powerCostsCredits) {
        this(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits, wageCostsCredits,
                salesCredits, tariffCredits, generatedKwh, powerCostsCredits, 0.0, false,
                0.0, 0.0, 0);
    }

    public IndustryAccount(String facilityId, Map<String, Double> unsoldStockKg,
                           Map<String, Double> producedKg, Map<String, Double> soldKg,
                           double inputCostsCredits, double wageCostsCredits, double salesCredits,
                           double tariffCredits, double generatedKwh, double powerCostsCredits,
                           double operatingCashCredits, boolean publicSubsidyEnabled,
                           double subsidyCredits, double maintenanceCostsCredits) {
        this(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits, wageCostsCredits,
                salesCredits, tariffCredits, generatedKwh, powerCostsCredits, operatingCashCredits,
                publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits, 0);
    }

    public IndustryAccount(String facilityId, Map<String, Double> unsoldStockKg, Map<String, Double> producedKg,
                           Map<String, Double> soldKg, double inputCostsCredits, double wageCostsCredits,
                           double salesCredits, double tariffCredits, double generatedKwh, double powerCostsCredits,
                           double operatingCashCredits, boolean publicSubsidyEnabled, double subsidyCredits,
                           double maintenanceCostsCredits, int paidWorkers, RefineryState refineryState) {
        this(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits, wageCostsCredits, salesCredits,
                tariffCredits, generatedKwh, powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits, paidWorkers, refineryState, null);
    }

    public IndustryAccount withFarmingState(FarmingState farming) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits,
                wageCostsCredits, salesCredits, tariffCredits, generatedKwh, powerCostsCredits,
                operatingCashCredits, publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits,
                maintenanceCoverageFraction, paidWorkers, refineryState, farming, oreInventory, pendingProduction, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withInputStockKg(Map<String, Double> stock) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits,
                wageCostsCredits, salesCredits, tariffCredits, generatedKwh, powerCostsCredits,
                operatingCashCredits, publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits,
                maintenanceCoverageFraction, paidWorkers, refineryState, farmingState, oreInventory,
                pendingProduction, capturedKg, stock, inputOreInventory.aligned(stock), householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withInputRestock(Map<String, Double> stock, double paidCredits) {
        return withInputRestock(stock, paidCredits, OreInventory.empty());
    }

    public IndustryAccount withInputRestock(Map<String, Double> stock, double paidCredits,
                                            OreInventory purchasedAssays) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits + paidCredits, wageCostsCredits, salesCredits, tariffCredits,
                generatedKwh, powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits, maintenanceCoverageFraction, paidWorkers,
                refineryState, farmingState, oreInventory, pendingProduction, capturedKg, stock,
                inputOreInventory.plus(purchasedAssays).aligned(stock), householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withInputAssayInventory(OreInventory inventory) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits,
                wageCostsCredits, salesCredits, tariffCredits, generatedKwh, powerCostsCredits,
                operatingCashCredits, publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits,
                maintenanceCoverageFraction, paidWorkers, refineryState, farmingState, oreInventory,
                pendingProduction, capturedKg, inputStockKg, inventory, householdRetainedKg, assetConditionFraction);
    }
    public static IndustryAccount empty(String facilityId) {
        return new IndustryAccount(facilityId, Map.of(), Map.of(), Map.of(),
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    }

    public IndustryAccount withOperatingCash(double credits) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits, tariffCredits,
                generatedKwh, powerCostsCredits, credits, publicSubsidyEnabled, subsidyCredits,
                maintenanceCostsCredits, maintenanceCoverageFraction, paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withPublicSubsidy(boolean enabled) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits, tariffCredits,
                generatedKwh, powerCostsCredits, operatingCashCredits, enabled, subsidyCredits,
                maintenanceCostsCredits, maintenanceCoverageFraction, paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withSubsidy(double credits) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits, tariffCredits,
                generatedKwh, powerCostsCredits, operatingCashCredits + credits, publicSubsidyEnabled,
                credits, maintenanceCostsCredits, maintenanceCoverageFraction, paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withDailyTransactions(IndustryAccount day) {
        return withDailyTransactions(day, operatingCashCredits);
    }

    public IndustryAccount withDailyTransactions(IndustryAccount day, double operatingCashCredits) {
        if (facilityId.equals(day.facilityId)
                && day.operatingCashCredits == operatingCashCredits
                && day.publicSubsidyEnabled == publicSubsidyEnabled
                && day.subsidyCredits == 0.0
                && day.assetConditionFraction == assetConditionFraction) return day;
        return new IndustryAccount(facilityId, day.unsoldStockKg, day.producedKg, day.soldKg,
                day.inputCostsCredits, day.wageCostsCredits, day.salesCredits, day.tariffCredits,
                day.generatedKwh, day.powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                0.0, day.maintenanceCostsCredits, day.maintenanceCoverageFraction, day.paidWorkers, day.refineryState, day.farmingState, day.oreInventory, day.pendingProduction, day.capturedKg, day.inputStockKg, day.inputOreInventory, day.householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withMaintenanceCost(double credits) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits, tariffCredits,
                generatedKwh, powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits + credits, maintenanceCoverageFraction, paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withMaintenanceCoverage(double fraction) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits, tariffCredits, generatedKwh,
                powerCostsCredits, operatingCashCredits, publicSubsidyEnabled, subsidyCredits,
                maintenanceCostsCredits, fraction, paidWorkers, refineryState, farmingState,
                oreInventory, pendingProduction, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public double realizedResultCredits() {
        return salesCredits - inputCostsCredits - wageCostsCredits - tariffCredits
                - powerCostsCredits - maintenanceCostsCredits;
    }

    public IndustryAccount withPowerSale(double credits) {
        return withSalesRevenue(credits);
    }

    public IndustryAccount withSalesRevenue(double credits) {
        if (!Double.isFinite(credits) || credits < 0) throw new IllegalArgumentException("Invalid sales revenue");
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits + credits, tariffCredits,
                generatedKwh, powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits, maintenanceCoverageFraction, paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withServiceSubscriptionRevenue(double credits) {
        return withSalesRevenue(credits);
    }

    public IndustryAccount withPowerCost(double credits) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits, tariffCredits,
                generatedKwh, powerCostsCredits + credits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits, maintenanceCoverageFraction, paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withPaidWorkers(int workers) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits, tariffCredits, generatedKwh,
                powerCostsCredits, operatingCashCredits, publicSubsidyEnabled, subsidyCredits,
                maintenanceCostsCredits, maintenanceCoverageFraction, Math.max(0, workers), refineryState, farmingState, oreInventory, pendingProduction, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withDailyPayroll(int workers, double wages) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits,
                Math.max(0.0, wages), salesCredits, tariffCredits, generatedKwh, powerCostsCredits,
                operatingCashCredits, publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits,
                maintenanceCoverageFraction, Math.max(0, workers), refineryState, farmingState,
                oreInventory, pendingProduction, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withRefineryState(RefineryState refinery) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits,
                wageCostsCredits, salesCredits, tariffCredits, generatedKwh, powerCostsCredits,
                operatingCashCredits, publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits,
                maintenanceCoverageFraction, paidWorkers, refinery, farmingState, oreInventory, pendingProduction, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, assetConditionFraction);
    }

    public IndustryAccount withHouseholdRetainedKg(Map<String, Double> retained) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits,
                wageCostsCredits, salesCredits, tariffCredits, generatedKwh, powerCostsCredits,
                operatingCashCredits, publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits,
                maintenanceCoverageFraction, paidWorkers, refineryState, farmingState, oreInventory,
                pendingProduction, capturedKg, inputStockKg, inputOreInventory, retained, assetConditionFraction);
    }

    public IndustryAccount withAssetConditionFraction(double fraction) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits,
                wageCostsCredits, salesCredits, tariffCredits, generatedKwh, powerCostsCredits,
                operatingCashCredits, publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits,
                maintenanceCoverageFraction, paidWorkers, refineryState, farmingState, oreInventory,
                pendingProduction, capturedKg, inputStockKg, inputOreInventory, householdRetainedKg, fraction);
    }

    public IndustryAccount applyDailyMaintenanceCondition() {
        double nextCondition = ConstructionMaterialMaintenance.conditionAfterDailyCoverage(
                assetConditionFraction, maintenanceCoverageFraction);
        return withAssetConditionFraction(nextCondition);
    }
}
