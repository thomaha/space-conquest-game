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
        int paidWorkers,
        RefineryState refineryState,
        FarmingState farmingState,
        OreInventory oreInventory,
        List<PendingProduction> pendingProduction,
        Map<String, Double> capturedKg
) {
    public IndustryAccount {
        unsoldStockKg = unsoldStockKg == null ? Map.of() : Map.copyOf(unsoldStockKg);
        producedKg = producedKg == null ? Map.of() : Map.copyOf(producedKg);
        soldKg = soldKg == null ? Map.of() : Map.copyOf(soldKg);
        refineryState = refineryState == null ? RefineryState.empty() : refineryState;
        farmingState = farmingState == null ? FarmingState.empty() : farmingState;
        oreInventory = oreInventory == null ? OreInventory.empty() : oreInventory.aligned(unsoldStockKg);
        pendingProduction = pendingProduction == null ? List.of() : List.copyOf(pendingProduction);
        capturedKg = capturedKg == null ? Map.of() : Map.copyOf(capturedKg);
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
                paidWorkers, refineryState, farmingState, oreInventory, pending, capturedKg);
    }

    public IndustryAccount withOreInventory(OreInventory inventory) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits,
                wageCostsCredits, salesCredits, tariffCredits, generatedKwh, powerCostsCredits,
                operatingCashCredits, publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits,
                paidWorkers, refineryState, farmingState, inventory, pendingProduction, capturedKg);
    }

    public IndustryAccount withCapturedKg(Map<String, Double> captured) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits,
                wageCostsCredits, salesCredits, tariffCredits, generatedKwh, powerCostsCredits,
                operatingCashCredits, publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits,
                paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, captured);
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
                paidWorkers, refineryState, farming, oreInventory, pendingProduction, capturedKg);
    }
    public static IndustryAccount empty(String facilityId) {
        return new IndustryAccount(facilityId, Map.of(), Map.of(), Map.of(),
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
    }

    public IndustryAccount withOperatingCash(double credits) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits, tariffCredits,
                generatedKwh, powerCostsCredits, credits, publicSubsidyEnabled, subsidyCredits,
                maintenanceCostsCredits, paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, capturedKg);
    }

    public IndustryAccount withPublicSubsidy(boolean enabled) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits, tariffCredits,
                generatedKwh, powerCostsCredits, operatingCashCredits, enabled, subsidyCredits,
                maintenanceCostsCredits, paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, capturedKg);
    }

    public IndustryAccount withSubsidy(double credits) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits, tariffCredits,
                generatedKwh, powerCostsCredits, operatingCashCredits + credits, publicSubsidyEnabled,
                credits, maintenanceCostsCredits, paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, capturedKg);
    }

    public IndustryAccount withDailyTransactions(IndustryAccount day) {
        return new IndustryAccount(facilityId, day.unsoldStockKg, day.producedKg, day.soldKg,
                day.inputCostsCredits, day.wageCostsCredits, day.salesCredits, day.tariffCredits,
                day.generatedKwh, day.powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                0.0, day.maintenanceCostsCredits, day.paidWorkers, day.refineryState, day.farmingState, day.oreInventory, day.pendingProduction, day.capturedKg);
    }

    public IndustryAccount withMaintenanceCost(double credits) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits, tariffCredits,
                generatedKwh, powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits + credits, paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, capturedKg);
    }

    public double realizedResultCredits() {
        return salesCredits - inputCostsCredits - wageCostsCredits - tariffCredits
                - powerCostsCredits - maintenanceCostsCredits;
    }

    public IndustryAccount withPowerSale(double credits) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits + credits, tariffCredits,
                generatedKwh, powerCostsCredits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits, paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, capturedKg);
    }

    public IndustryAccount withPowerCost(double credits) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits, tariffCredits,
                generatedKwh, powerCostsCredits + credits, operatingCashCredits, publicSubsidyEnabled,
                subsidyCredits, maintenanceCostsCredits, paidWorkers, refineryState, farmingState, oreInventory, pendingProduction, capturedKg);
    }

    public IndustryAccount withPaidWorkers(int workers) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg,
                inputCostsCredits, wageCostsCredits, salesCredits, tariffCredits, generatedKwh,
                powerCostsCredits, operatingCashCredits, publicSubsidyEnabled, subsidyCredits,
                maintenanceCostsCredits, Math.max(0, workers), refineryState, farmingState, oreInventory, pendingProduction, capturedKg);
    }
    public IndustryAccount withRefineryState(RefineryState refinery) {
        return new IndustryAccount(facilityId, unsoldStockKg, producedKg, soldKg, inputCostsCredits,
                wageCostsCredits, salesCredits, tariffCredits, generatedKwh, powerCostsCredits,
                operatingCashCredits, publicSubsidyEnabled, subsidyCredits, maintenanceCostsCredits,
                paidWorkers, refinery, farmingState, oreInventory, pendingProduction, capturedKg);
    }
}
