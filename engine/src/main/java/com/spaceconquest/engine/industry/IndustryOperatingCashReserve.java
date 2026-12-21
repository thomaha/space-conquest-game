package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.Profession;
import com.spaceconquest.engine.economy.FactoryServicePurchasePolicy;
import com.spaceconquest.engine.economy.FactoryFreightPolicy;
import com.spaceconquest.engine.economy.ServiceCategoryPolicy;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.market.MarketTariffPolicy;

import java.util.HashMap;
import java.util.Map;

/** Estimates protected operating cash for input purchases made during the restock phase. */
final class IndustryOperatingCashReserve {
    record PurchaseAccountReserves(Map<String, Double> protectedCash,
                                   Map<String, Double> minimumCash) { }

    record FacilityPlanContext(IndustryRecipeCatalog.FacilityPlan plan, CommercialHub reserveHub) { }

    private record ReserveAmounts(double cashTarget, double inputTarget, double stockedInputValue) {
        double protectedCash() {
            return Math.max(0, cashTarget - Math.min(inputTarget, stockedInputValue));
        }

        double minimumCashFloor() {
            return Math.max(0, cashTarget - inputTarget);
        }
    }

    private IndustryOperatingCashReserve() { }

    static Map<String, Double> byPurchaseAccount(GameState state, Map<String, Integer> paidWorkers) {
        return reservesByPurchaseAccount(state, paidWorkers, planningContexts(state)).protectedCash();
    }

    static Map<String, Double> minimumCashByPurchaseAccount(GameState state, Map<String, Integer> paidWorkers) {
        return reservesByPurchaseAccount(state, paidWorkers, planningContexts(state)).minimumCash();
    }

    static PurchaseAccountReserves reservesByPurchaseAccount(GameState state,
            Map<String, Integer> paidWorkers, Map<String, FacilityPlanContext> plans) {
        var accounts = new HashMap<String, IndustryAccount>();
        state.industryAccounts().forEach(account -> accounts.put(account.facilityId(), account));
        var powerPrices = new HashMap<String, Double>();
        state.powerGrids().forEach(grid -> powerPrices.putIfAbsent(grid.entityId(),
                grid.electricityTariffCreditsPerKwh()));
        var freightRates = FactoryFreightPolicy.ratesByBody(state);
        var protectedCash = new HashMap<String, Double>();
        var minimumCash = new HashMap<String, Double>();
        for (var facility : state.industrialFacilities()) {
            if (!IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())
                    && !IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) continue;
            var account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            int workers = Math.min(facility.allocatedWorkers(), Math.max(0,
                    paidWorkers.getOrDefault(facility.id(), account.paidWorkers())));
            FacilityPlanContext context = plans.get(facility.id());
            ReserveAmounts amounts = reserveAmounts(state, facility, account, workers,
                    powerPrices.getOrDefault(facility.planetId(), 0.0),
                    freightRates.getOrDefault(facility.planetId(), 0.0), context);
            String purchaseAccount = com.spaceconquest.engine.market.MarketPurchaseQueue.purchaseAccountId(facility);
            if (amounts.protectedCash() > 0)
                protectedCash.merge(purchaseAccount, amounts.protectedCash(), Double::sum);
            if (amounts.minimumCashFloor() > 0)
                minimumCash.merge(purchaseAccount, amounts.minimumCashFloor(), Double::sum);
        }
        return new PurchaseAccountReserves(Map.copyOf(protectedCash), Map.copyOf(minimumCash));
    }

    private static ReserveAmounts reserveAmounts(GameState state, IndustrialFacility facility,
            IndustryAccount account, int workers, double postedPowerPrice, double freightRate,
            FacilityPlanContext context) {
        var policy = OperatingReservePolicy.forFacilityApplication(facility.applicationId());
        if (policy == null || context == null) return new ReserveAmounts(0, 0, 0);
        var plan = context.plan();
        var recipe = plan.recipe();
        var hub = context.reserveHub();
        double batches = plannedBatches(state, facility, plan, workers);
        if (recipe != null && hub != null && batches > 0)
            batches = Math.min(batches, FactoryStaffing.replenishmentBatches(state, facility, recipe, hub));
        var work = ProductionWork.definition(plan);
        double inputCost = recipe == null || hub == null ? 0
                : dailyInputCost(state, facility, hub, recipe, batches);
        double freightCost = inputCost * freightRate;
        double powerCost = work == null ? account.powerCostsCredits()
                : batches * work.energyKwhPerBatch() * Math.max(postedPowerPrice,
                ElectricityPricingPolicy.current().openingReserveEstimateCreditsPerKwh());
        double wageCost = Math.max(account.wageCostsCredits(), FacilityPayroll.dailyCostCredits(facility, workers));
        double serviceCost = FactoryServicePurchasePolicy.baselineCostCredits(ServiceCategoryPolicy.load(),
                facility.applicationId(), workers);
        double maintenance = Math.max(account.maintenanceCostsCredits(),
                OperatingReservePolicy.maintenance(facility)
                        + FacilityMaintenancePolicy.dailyMaterialCostCredits(state, facility, hub));
        double dailyCost = inputCost + freightCost + powerCost + wageCost + account.tariffCredits()
                + serviceCost + maintenance;
        if (!Double.isFinite(dailyCost) || dailyCost <= 0) return new ReserveAmounts(0, 0, 0);
        double cap = policy.maximumCashCredits() * OperatingReservePolicy.capacityUnits(facility);
        double reserveTarget = Math.min(cap, dailyCost * policy.targetDays());
        double inputReserve = Math.min(reserveTarget, (inputCost + freightCost) * policy.targetDays());
        double stockedInputs = inputInventoryReserveValue(state, facility, hub, recipe, batches,
                account.inputStockKg(), policy.targetDays()) * (1 + freightRate);
        return new ReserveAmounts(reserveTarget, inputReserve, stockedInputs);
    }

    static Map<String, FacilityPlanContext> planningContexts(GameState state,
            Map<String, IndustryAccount> accounts) {
        var contexts = new HashMap<String, FacilityPlanContext>();
        var stateAccounts = new HashMap<String, IndustryAccount>();
        state.industryAccounts().forEach(account -> stateAccounts.put(account.facilityId(), account));
        for (var facility : state.industrialFacilities()) {
            IndustryAccount account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            var plan = account == stateAccounts.get(facility.id())
                    ? IndustryRecipeCatalog.planForFacility(state, facility)
                    : IndustryRecipeCatalog.planForFacility(state, facility, account.inputStockKg(),
                            account.inputOreInventory());
            contexts.put(facility.id(), new FacilityPlanContext(plan, FacilityMarketAccess.hub(state, facility)));
        }
        return Map.copyOf(contexts);
    }

    private static Map<String, FacilityPlanContext> planningContexts(GameState state) {
        var accounts = new HashMap<String, IndustryAccount>();
        state.industryAccounts().forEach(account -> accounts.put(account.facilityId(), account));
        return planningContexts(state, accounts);
    }

    static double inputInventoryReserveValue(GameState state, IndustrialFacility facility, CommercialHub hub,
            IndustryRecipeCatalog.Recipe recipe, double dailyBatches, Map<String, Double> stockKg,
            double reserveDays) {
        if (hub == null || dailyBatches <= 0) return 0;
        double value = 0;
        for (var input : recipe.requiredInputsKg().entrySet()) {
            double targetKg = input.getValue() * dailyBatches * reserveDays;
            double coveredKg = Math.min(targetKg, Math.max(0, stockKg.getOrDefault(input.getKey(), 0.0)));
            if (coveredKg <= 0) continue;
            MarketOrder order = hub.activeOrders().get(input.getKey());
            double listedPrice = order == null ? MarketProcessor.basePricePerKg(input.getKey())
                    : order.pricePerKg();
            double buyerPrice = MarketTariffPolicy.quote(state, hub, facility.ownerEntityId(), listedPrice,
                    IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())).totalPricePerKg();
            value += coveredKg * buyerPrice;
        }
        return value;
    }

    static double plannedBatches(GameState state, IndustrialFacility facility,
                                 IndustryRecipeCatalog.FacilityPlan plan, int workers) {
        if (plan.recipe() == null || workers <= 0) return 0;
        var work = ProductionWork.definition(plan);
        return work == null ? ProductionWork.legacyBatchesPerDay(state, facility, plan.recipe(), workers)
                : ProductionWork.quote(state, facility, workers, plan).batchesPerDay();
    }

    private static double dailyInputCost(GameState state, IndustrialFacility facility, CommercialHub hub,
                                         IndustryRecipeCatalog.Recipe recipe, double batches) {
        double cost = 0;
        for (var input : recipe.requiredInputsKg().entrySet()) {
            MarketOrder order = hub.activeOrders().get(input.getKey());
            double listedPrice = order == null ? MarketProcessor.basePricePerKg(input.getKey())
                    : order.pricePerKg();
            double buyerPrice = MarketTariffPolicy.quote(state, hub, facility.ownerEntityId(), listedPrice,
                    IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())).totalPricePerKg();
            cost += input.getValue() * batches * buyerPrice;
        }
        return cost;
    }

}
