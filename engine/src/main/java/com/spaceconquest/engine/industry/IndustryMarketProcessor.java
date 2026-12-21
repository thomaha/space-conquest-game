package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.technology.ApplicationProduction;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.MarketStockpilePolicy;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import com.spaceconquest.engine.market.MarketHubPricing;
import com.spaceconquest.engine.market.MarketCreditPolicy;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.ShipyardTechnology;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Clears paid industrial production against physical hub stock and cash or demand-backed hub credit. */
public class IndustryMarketProcessor {
    public static final double WHOLESALE_SHARE = com.spaceconquest.engine.market.MarketCreditPolicy.WHOLESALE_SHARE;
    private static final double INVENTORY_EPSILON_KG = 1e-12;
    private static final double MAX_DAILY_PRODUCTION_SCALE_UP = 1.5;
    private record LaunchSettlement(double fees, double powerCosts) {
        private LaunchSettlement plus(LaunchSettlement other) {
            return new LaunchSettlement(fees + other.fees(), powerCosts + other.powerCosts());
        }
    }
    private record MaintenanceSettlement(double costCredits, double coverageFraction,
                                        Map<String, Double> recoveredKg) {
        private MaintenanceSettlement {
            recoveredKg = recoveredKg == null ? Map.of() : Map.copyOf(recoveredKg);
        }
    }
    private record MaintenanceMaterialPlan(Map<String, Double> purchasesKg,
                                          Map<String, Double> coverageByMaterial) { }
    private record HouseholdFoodReserve(double dailyNeedKg, double storedKg) { }
    public record SupplierPayment(String facilityId, String supplierType, String supplierId,
                                  String supplierCashAccount, String hubId,
                                  double cashPaidCredits, double creditIssuedCredits) { }
    public record ContractPayment(String contractId, String supplierType, String supplierId,
                                  String supplierCashAccount, String hubId, double amountCredits) { }
    public record EscrowRefund(String contractId, String hubId, double amountCredits,
                               double cashReturnedCredits, double debtRepaidCredits) { }
    private static final Map<String, Material> MATERIALS = loadMaterials();
    private static final Map<String, Double> INDUSTRIAL_GAS_CAPTURE_CAPACITY =
            ShipyardTechnology.allStationModuleTemplates().values().stream()
                    .filter(template -> template.industrialGasCaptureCapacityKgPerDay() > 0)
                    .collect(java.util.stream.Collectors.toUnmodifiableMap(
                            template -> template.module().type(),
                            ShipyardTechnology.StationModuleTemplate::industrialGasCaptureCapacityKgPerDay,
                            Double::sum));

    private static Map<String, Material> loadMaterials() {
        try {
            return DataModelLoader.loadMaterials().stream()
                    .collect(java.util.stream.Collectors.toUnmodifiableMap(Material::id, material -> material));
        } catch (java.io.IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }
    public record TurnResult(List<Empire> empires, List<Corporation> corporations,
                             List<CommercialHub> hubs, List<MarketAccount> marketAccounts,
                             List<GeologicalDeposit> deposits, List<IndustryAccount> industryAccounts,
                             List<com.spaceconquest.engine.ecology.WildResourceStock> wildResourceStocks,
                             Map<String, Double> imperialReceipts, Map<String, Double> imperialExpenses,
                             Map<String, Double> productionEnergyKwh, Map<String, Double> productionPlantSales,
                             com.spaceconquest.engine.economy.BusinessLedger businessLedger,
                             List<SupplierPayment> supplierPayments, List<ContractPayment> contractPayments,
                             List<EscrowRefund> escrowRefunds) {}

    public TurnResult process(GameState state, Map<String, Integer> paidWorkers,
                              Map<String, Double> paidWages) {
        return process(state, paidWorkers, paidWages, paidWorkers);
    }

    public TurnResult process(GameState state, Map<String, Integer> poweredWorkers,
                              Map<String, Double> paidWages,
                              Map<String, Integer> actualPaidWorkers) {
        return process(state, poweredWorkers, paidWages, actualPaidWorkers, null);
    }

    public TurnResult process(GameState state, Map<String, Integer> poweredWorkers,
                              Map<String, Double> paidWages, Map<String, Integer> actualPaidWorkers,
                              Map<String, ProductionWork.EnergyBudget> workEnergy) {
        return process(state, poweredWorkers, paidWages, actualPaidWorkers, workEnergy, null);
    }

    public TurnResult process(GameState state, Map<String, Integer> poweredWorkers,
                              Map<String, Double> paidWages, Map<String, Integer> actualPaidWorkers,
                              Map<String, ProductionWork.EnergyBudget> workEnergy,
                              MarketPurchaseQueue sharedPurchases) {
        return process(state, poweredWorkers, paidWages, actualPaidWorkers, workEnergy, Map.of(), sharedPurchases);
    }

    public TurnResult process(GameState state, Map<String, Integer> poweredWorkers,
                              Map<String, Double> paidWages, Map<String, Integer> actualPaidWorkers,
                              Map<String, ProductionWork.EnergyBudget> workEnergy,
                              Map<String, Double> billedPowerCosts,
                              MarketPurchaseQueue sharedPurchases) {
        long prepareStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        Ledger ledger = new Ledger(state, sharedPurchases);
        Map<String, IndustryAccount> previous = new HashMap<>();
        for (IndustryAccount account : state.industryAccounts()) previous.put(account.facilityId(), account);
        Map<String, LaunchSettlement> launchSettlements = launchSettlementsByProvider(state.launchActivities());
        List<IndustryAccount> accounts = new ArrayList<>();
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "industry_production_setup", state.industrialFacilities().size(), prepareStart);
        long orderingStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        var orderedFacilities = FacilityProductionOrder.producersFirst(state.industrialFacilities());
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "industry_facility_ordering", orderedFacilities.size(), orderingStart);
        long facilityLoopStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        for (IndustrialFacility facility : orderedFacilities) {
            IndustryAccount old = previous.get(facility.id());
            IndustryAccount day = processFacility(facility, old,
                    poweredWorkers.getOrDefault(facility.id(), 0),
                    paidWages.getOrDefault(facility.id(), 0.0),
                    actualPaidWorkers.getOrDefault(facility.id(), 0), ledger, workEnergy,
                    billedPowerCosts.getOrDefault(facility.id(), 0.0));
            LaunchSettlement launch = launchSettlements.get(facility.id());
            if (launch != null) day = day.withPowerSale(launch.fees()).withPowerCost(launch.powerCosts());
            accounts.add(day);
        }
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "industry_facility_production_loop", accounts.size(), facilityLoopStart);
        long settlementStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        ledger.payProductionGenerators();
        accounts = accounts.stream().map(ledger.cash::withDay).toList();
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "industry_production_settlement", accounts.size(), settlementStart);
        return new TurnResult(List.copyOf(ledger.empires.values()), List.copyOf(ledger.corporations.values()),
                List.copyOf(ledger.hubs.values()), List.copyOf(ledger.marketAccounts.values()),
                List.copyOf(ledger.deposits.values()), List.copyOf(accounts),
                List.copyOf(ledger.wildResourceStocks.values()),
                Map.copyOf(ledger.imperialReceipts), Map.copyOf(ledger.imperialExpenses),
                Map.copyOf(ledger.productionEnergy), Map.copyOf(ledger.productionPlantSales),
                state.businessLedger().withContracts(ledger.contracts), List.copyOf(ledger.supplierPayments),
                List.copyOf(ledger.contractPayments), List.copyOf(ledger.escrowRefunds));
    }

    /** Replenishes each producer's ramp-limited input buffer for the next tick after household purchases clear. */
    public TurnResult replenishInputs(GameState state, Map<String, Integer> paidWorkers,
                                      MarketPurchaseQueue sharedPurchases) {
        Ledger ledger = new Ledger(state, sharedPurchases);
        Map<String, IndustryAccount> accounts = new LinkedHashMap<>();
        for (IndustryAccount account : state.industryAccounts()) accounts.put(account.facilityId(), account);
        Map<String, IndustryOperatingCashReserve.FacilityPlanContext> plans =
                IndustryOperatingCashReserve.planningContexts(state, accounts);
        IndustryOperatingCashReserve.PurchaseAccountReserves reserves =
                IndustryOperatingCashReserve.reservesByPurchaseAccount(state, paidWorkers, plans);
        Map<String, Double> protectedCash = new HashMap<>(reserves.protectedCash());
        Map<String, Double> minimumCash = reserves.minimumCash();
        for (IndustrialFacility facility : state.industrialFacilities()) {
            IndustryAccount account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            IndustryOperatingCashReserve.FacilityPlanContext context = plans.get(facility.id());
            IndustryRecipeCatalog.FacilityPlan facilityPlan = context.plan();
            IndustryRecipeCatalog.Recipe recipe = facilityPlan.recipe();
            CommercialHub hub = ledger.hubOn(facility);
            CommercialHub reserveHub = context.reserveHub();
            if (recipe == null || recipe.inputsKg().isEmpty() || hub == null) continue;
            var operatingDecision = state.businessLedger().operatingDecisions().get(facility.id());
            boolean restarting = operatingDecision != null && !operatingDecision.operate();
            boolean publicRestartForDemand = restarting
                    && IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType());
            if (restarting && !publicRestartForDemand) continue;
            double demandedBatches = publicRestartForDemand
                    ? FactoryStaffing.replenishmentBatches(state, facility, recipe, hub) : Double.POSITIVE_INFINITY;
            if (publicRestartForDemand && FactoryStaffing.belowMinimumCrewDemandWithSurplus(
                    state, facility, recipe, hub, demandedBatches)) continue;
            int paid = paidWorkers.getOrDefault(facility.id(), 0);
            int plannedWorkers = paid > 0 ? paid
                    : publicRestartForDemand ? facility.allocatedWorkers() : 0;
            double targetBatches = inputBufferBatches(state, facility, recipe, account, plannedWorkers);
            targetBatches = Math.min(targetBatches, demandedBatches);
            if (targetBatches <= 0) continue;
            double reserveBatches = IndustryOperatingCashReserve.plannedBatches(state, facility, facilityPlan,
                    plannedWorkers);
            reserveBatches = Math.min(reserveBatches,
                    FactoryStaffing.replenishmentBatches(state, facility, recipe, reserveHub));
            double reserveDays = OperatingReservePolicy.forFacilityApplication(facility.applicationId()).targetDays();
            Map<String, Double> inputStock = account.inputStockKg();
            Map<String, MaterialGradePolicy.MarketStock> available = MaterialGradePolicy.includeHeldStock(
                    MaterialGradePolicy.marketStock(state, facility, hub), inputStock, (id, kg) -> 0.0);
            Map<String, Double> required = recipe.requiredInputsKg();
            var requiredPlan = MaterialGradePolicy.planMarketInputs(required, targetBatches,
                    available, MATERIALS.values());
            Map<String, Double> requiredPurchases = subtractInventory(requiredPlan.purchaseKg(), inputStock);
            String purchaseAccountId = ledger.purchaseAccountId(facility);
            double reserve = protectedCash.getOrDefault(purchaseAccountId, 0.0);
            Map<String, Double> requestedStock = new HashMap<>(inputStock);
            requiredPurchases.forEach((id, kg) -> requestedStock.merge(id, kg, Double::sum));
            double currentInputCredit = IndustryOperatingCashReserve.inputInventoryReserveValue(
                    state, facility, reserveHub, recipe, reserveBatches, inputStock, reserveDays);
            double requestedInputCredit = IndustryOperatingCashReserve.inputInventoryReserveValue(
                    state, facility, reserveHub, recipe, reserveBatches, requestedStock, reserveDays);
            double reserveReleaseLimit = Math.max(0, requestedInputCredit - currentInputCredit);
            double balance = ledger.ownerBalance(facility);
            double protectedRequiredCash = balance + 1e-6 < reserve
                    ? minimumCash.getOrDefault(purchaseAccountId, 0.0)
                    : Math.max(0, reserve - reserveReleaseLimit);
            var requiredSettlement = purchaseInputBasket(requiredPurchases, facility, hub, ledger,
                    protectedRequiredCash);
            double cost = requiredSettlement.costCredits();
            Map<String, Double> stocked = new HashMap<>(inputStock);
            OreInventory purchasedAssays = requiredSettlement.purchasedAssays();
            requiredSettlement.purchasedKg().forEach((id, kg) -> stocked.merge(id, kg, Double::sum));
            double actualInputCredit = IndustryOperatingCashReserve.inputInventoryReserveValue(
                    state, facility, reserveHub, recipe, reserveBatches, stocked, reserveDays);
            double reserveReleased = Math.max(0, actualInputCredit - currentInputCredit);
            protectedCash.put(purchaseAccountId, Math.max(0, reserve - reserveReleased));
            Map<String, Double> optional = optionalInputs(recipe);
            if (!optional.isEmpty()) {
                Map<String, Double> optionalPurchases = optionalInputPurchases(optional, requiredPlan.batches(),
                        available, stocked);
                var optionalSettlement = purchaseInputBasket(optionalPurchases, facility, hub, ledger,
                        protectedCash.getOrDefault(purchaseAccountId, 0.0));
                optionalSettlement.purchasedKg().forEach((id, kg) -> stocked.merge(id, kg, Double::sum));
                purchasedAssays = purchasedAssays.plus(optionalSettlement.purchasedAssays());
                cost += optionalSettlement.costCredits();
            }
            IndustryAccount updated = account.withInputRestock(stocked, cost, purchasedAssays);
            if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType()))
                updated = updated.withOperatingCash(ledger.cash.balance(facility));
            accounts.put(facility.id(), updated);
        }
        return new TurnResult(List.copyOf(ledger.empires.values()), List.copyOf(ledger.corporations.values()),
                List.copyOf(ledger.hubs.values()), List.copyOf(ledger.marketAccounts.values()),
                List.copyOf(ledger.deposits.values()), List.copyOf(accounts.values()),
                List.copyOf(ledger.wildResourceStocks.values()), Map.copyOf(ledger.imperialReceipts),
                Map.copyOf(ledger.imperialExpenses), Map.of(), Map.of(),
                state.businessLedger().withContracts(ledger.contracts), List.copyOf(ledger.supplierPayments),
                List.of(), List.of());
    }

    private double inputBufferBatches(GameState state, IndustrialFacility facility,
                                      IndustryRecipeCatalog.Recipe recipe, IndustryAccount previous,
                                      int paidWorkers) {
        int operators = Math.min(Math.max(0, paidWorkers), Math.max(0, facility.allocatedWorkers()));
        if (operators == 0) return 0.0;
        double dailyBatches = ProductionWork.definition(facility.applicationId()) == null
                ? operators * facility.getEffectiveThroughputMultiplier()
                    * ApplicationProduction.modifiersForFacility(state, facility).effectMultiplier()
                    * recipe.technologyMultiplier(state, facility.ownerEntityId()) / recipe.workersPerBatch()
                : ProductionWork.quote(state, facility, operators).batchesPerDay();
        double plannedBatches = rampLimitedBatches(state, facility, previous, recipe, dailyBatches);
        return inputBufferBatches(facility.applicationId(), plannedBatches);
    }

    private Map<String, Double> optionalInputs(IndustryRecipeCatalog.Recipe recipe) {
        if (recipe.farming() == null || recipe.farming().yieldInputWeights().isEmpty()) return Map.of();
        var optional = new HashMap<String, Double>();
        recipe.farming().yieldInputWeights().keySet().forEach(id -> {
            Double amount = recipe.inputsKg().get(id);
            if (amount != null && amount > 0) optional.put(id, amount);
        });
        return Map.copyOf(optional);
    }

    private Map<String, Double> optionalInputPurchases(Map<String, Double> optional, double batches,
            Map<String, MaterialGradePolicy.MarketStock> available, Map<String, Double> stocked) {
        var requested = new HashMap<String, Double>();
        var remaining = new HashMap<>(available);
        optional.forEach((id, kgPerBatch) -> {
            var plan = MaterialGradePolicy.planMarketInputs(Map.of(id, kgPerBatch), batches,
                    remaining, MATERIALS.values());
            Map<String, Double> purchases = subtractInventory(plan.purchaseKg(), stocked);
            purchases.forEach((material, kg) -> requested.merge(material, kg, Double::sum));
            plan.purchaseKg().forEach((material, kg) -> remaining.computeIfPresent(material, (key, stock) ->
                    new MaterialGradePolicy.MarketStock(Math.max(0.0, stock.availableKg() - kg),
                            stock.pricePerKg())));
        });
        return Map.copyOf(requested);
    }

    private InputRestockSettlement purchaseInputBasket(Map<String, Double> requested, IndustrialFacility facility,
            CommercialHub hub, Ledger ledger, double protectedCash) {
        if (requested.isEmpty()) return new InputRestockSettlement(Map.of(), 0, OreInventory.empty());
        double cost = buyerCostCredits(requested, facility, hub, ledger);
        double cash = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                ? Double.MAX_VALUE : Math.max(0.0, ledger.ownerBalance(facility) - protectedCash);
        double fraction = cost <= 0 ? 1 : Math.clamp(cash / cost, 0, 1);
        Map<String, Double> purchased = scalePurchases(requested, fraction);
        OreInventory purchasedAssays = purchasedAssays(ledger.hubs.get(hub.id()), purchased);
        double paid = settleMaterialPurchases(purchased, facility, hub, ledger, "input-restock");
        return new InputRestockSettlement(purchased, paid, purchasedAssays);
    }

    private OreInventory purchasedAssays(CommercialHub hub, Map<String, Double> purchasedKg) {
        if (hub == null || purchasedKg.isEmpty()) return OreInventory.empty();
        OreInventory result = OreInventory.empty();
        for (var entry : purchasedKg.entrySet()) {
            var order = hub.activeOrders().get(entry.getKey());
            if (order != null && entry.getValue() > 0)
                result = result.plus(order.oreInventory().take(entry.getKey(), entry.getValue(), order.supplyKg()));
        }
        return result;
    }

    private record InputRestockSettlement(Map<String, Double> purchasedKg, double costCredits,
                                          OreInventory purchasedAssays) {}

    /** Holds the application-specific number of planned production days. */
    public static double inputBufferBatches(double nextDayPlanBatches) {
        return inputBufferBatches(null, nextDayPlanBatches);
    }

    public static double inputBufferBatches(String applicationId, double nextDayPlanBatches) {
        return Math.max(0.0, nextDayPlanBatches * IndustryInputBufferPolicy.bufferDays(applicationId));
    }

    private double rampLimitedBatches(GameState state, IndustrialFacility facility, IndustryAccount previous,
                                     IndustryRecipeCatalog.Recipe recipe, double requested) {
        double nonNegativeRequest = Math.max(0.0, requested);
        double priorBatches = previous == null ? 0.0 : producedBatches(previous, recipe);
        double installedCapacity = ProductionWork.nominalBatches(state, facility, recipe);
        return rampLimitedBatches(state.turn(), priorBatches, nonNegativeRequest, installedCapacity);
    }

    static double rampLimitedBatches(long turn, double previousActualBatches, double requestedBatches) {
        return rampLimitedBatches(turn, previousActualBatches, requestedBatches, 0.0);
    }

    static double rampLimitedBatches(long turn, double previousActualBatches, double requestedBatches,
                                     double installedCapacityBatches) {
        double request = Math.max(0.0, requestedBatches);
        if (turn <= 1) return request;
        double previous = Math.max(0.0, previousActualBatches);
        double interruptionFloor = Math.max(1e-9, Math.max(0.0, installedCapacityBatches) * 0.01);
        if (previous < interruptionFloor) return request;
        if (previous <= 0.0) return request;
        return Math.min(request, previous * MAX_DAILY_PRODUCTION_SCALE_UP);
    }

    private double producedBatches(IndustryAccount account, IndustryRecipeCatalog.Recipe recipe) {
        double outputBatches = Double.POSITIVE_INFINITY;
        for (var output : recipe.outputsKg().entrySet()) {
            if (output.getValue() <= 0.0) continue;
            outputBatches = Math.min(outputBatches,
                    account.producedKg().getOrDefault(output.getKey(), 0.0) / output.getValue());
        }
        double pending = account.pendingProduction().stream()
                .filter(batch -> batch.applicationId().equals(recipe.applicationId()))
                .mapToDouble(PendingProduction::batches).sum();
        if (Double.isInfinite(outputBatches)) outputBatches = 0.0;
        return Math.max(0.0, outputBatches + pending);
    }

    private Map<String, Double> subtractInventory(Map<String, Double> planned,
                                                   Map<String, Double> inventory) {
        Map<String, Double> purchases = new HashMap<>();
        planned.forEach((id, kg) -> {
            double remaining = Math.max(0.0, kg - inventory.getOrDefault(id, 0.0));
            if (remaining > INVENTORY_EPSILON_KG) purchases.put(id, remaining);
        });
        return Map.copyOf(purchases);
    }

    private Map<String, LaunchSettlement> launchSettlementsByProvider(
            List<com.spaceconquest.engine.logistics.LaunchServiceActivity> activities) {
        Map<String, LaunchSettlement> indexed = new HashMap<>();
        for (var activity : activities)
            indexed.merge(activity.providerId(), new LaunchSettlement(activity.feeCredits(), activity.powerCostCredits()),
                    LaunchSettlement::plus);
        return indexed;
    }

    private IndustryAccount processFacility(IndustrialFacility facility, IndustryAccount previous,
                                             int poweredWorkers, double wages,
                                             int actualPaidWorkers, Ledger ledger,
                                             Map<String, ProductionWork.EnergyBudget> workEnergy,
                                             double billedPowerCosts) {
        long recipeStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        Map<String, Double> stock = new HashMap<>(previous == null ? Map.of() : previous.unsoldStockKg());
        Map<String, Double> inputStock = new HashMap<>(previous == null ? Map.of() : previous.inputStockKg());
        OreInventory inputOreInventory = previous == null ? OreInventory.empty() : previous.inputOreInventory();
        Map<String, Double> produced = new HashMap<>();
        Map<String, Double> sold = new HashMap<>();
        Map<String, Double> captured = new HashMap<>();
        ledger.ore.put(facility.id(), previous == null ? OreInventory.empty() : previous.oreInventory());
        var pending = releasePending(previous, facility, ledger, stock, produced);
        double maintainedCapacity = previous == null ? 1.0 : previous.assetConditionFraction();
        var refinery = previous == null ? RefineryState.empty() : previous.refineryState();
        var farming = previous == null ? FarmingState.empty() : previous.farmingState();
        CommercialHub hub = ledger.hubOn(facility);
        boolean workBased = ProductionWork.definition(facility.applicationId()) != null;
        boolean operationAllowed = com.spaceconquest.engine.economy.BusinessOperatingPlan.allowed(
                ledger.state, facility);
        boolean staffedWork = poweredWorkers > 0 && facility.allocatedWorkers() > 0;
        boolean autonomousWork = workBased && facility.productionEquipment() != null
                && facility.productionEquipment().autonomousFraction() > 0;
        boolean canWork = hub != null && operationAllowed && facility.tier() > 0
                && !facility.isUndergoingExpansion()
                && (staffedWork || autonomousWork);
        boolean hasStoredOutput = hasStoredOutput(stock);
        boolean needsDynamicRecipe = canWork || hub != null && hasStoredOutput;
        var refining = needsDynamicRecipe
                ? RefineryProcess.plan(ledger.state, facility, refinery, inputStock, inputOreInventory, hub) : null;
        IndustryRecipeCatalog.Recipe recipe = refining == null ? DevelopedFactory.recipe(facility) : refining.recipe();
        if (recipe != null && recipe.farming() != null && recipe.farming().establishmentDays() > 0)
            farming = farming.beginEstablishment(recipe.applicationId(), ledger.state.turn());
        if (refining != null && !refining.outputAssaysPerBatch().lots().isEmpty())
            ledger.plannedOre.put(facility.id(), refining.outputAssaysPerBatch());
        if (needsDynamicRecipe) {
            recipe = IndustryRecipeCatalog.selectAvailableInputOption(recipe, hub, inputStock);
            var assayed = AssayProcess.plan(recipe, hub, inputOreInventory, inputStock);
            if (assayed != null) {
                recipe = assayed.recipe();
                ledger.plannedOre.put(facility.id(), assayed.outputsPerBatch());
            }
        }
        var facilityPlan = new IndustryRecipeCatalog.FacilityPlan(recipe, refining);
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "industry_facility_recipe_resolution", 1, recipeStart);
        long workStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        double inputCosts = 0.0;
        double powerCosts = workBased ? 0.0 : Math.max(0.0, billedPowerCosts);
        ProductionWork.Definition workDefinition = workBased ? ProductionWork.definition(facilityPlan) : null;
        if (recipe != null && hub != null && (workBased || poweredWorkers > 0 && facility.allocatedWorkers() > 0)
                && operationAllowed
                && IndustryRecipeCatalog.isUnlocked(ledger.state, facility)
                && facility.tier() >= recipe.minTier()
                && FacilityManufacturingCapacity.canOperate(ledger.state, facility)
                && AssayProcess.accepts(recipe, hub)
                && ProcessInput.assaysSupported(recipe, facility.planetId(), ledger.depositIndex)) {
            int workingOperators = Math.min(poweredWorkers, facility.allocatedWorkers());
            double batches = workBased ? 0 : ProductionWork.legacyBatchesPerDay(
                    ledger.state, facility, recipe, workingOperators);
            ProductionWork.EnergyBudget budget = null;
            if (workBased) {
                // Compatibility processor entry points supply settled powered operators but no grid budget.
                int operators = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                        ? facility.allocatedWorkers() : actualPaidWorkers;
                var quote = ProductionWork.quote(ledger.state, facility, operators, facilityPlan);
                budget = workEnergy == null
                        ? new ProductionWork.EnergyBudget(ProductionWork.quote(ledger.state, facility, poweredWorkers,
                        facilityPlan).energyKwh(), 0)
                        : workEnergy.getOrDefault(facility.id(), new ProductionWork.EnergyBudget(0, 0));
                batches = Math.min(quote.batchesPerDay(), budget.availableKwh()
                        / workDefinition.energyKwhPerBatch());
            }
            batches *= maintainedCapacity;
            if (refining != null) batches = Math.min(batches, refining.maximumBatches());
            if (recipe.work() != null && recipe.work().residenceDays() > 0) batches = Math.min(batches,
                    Math.max(0, facility.productionEquipment().effectiveLines() - pending.stream().mapToDouble(PendingProduction::batches).sum()));
            if (recipe.farming() != null && farming.lastWorkedTurn() >= ledger.state.turn()) batches = 0;
            batches = rampLimitedBatches(ledger.state, facility, previous, recipe, batches);
            batches = affordableBatches(recipe, batches, facility, inputStock, ledger);
            batches = Math.min(batches, FactoryOutputStorage.maximumBatches(ledger.state, facility, recipe));
            batches = Math.min(batches, FactoryStaffing.replenishmentBatches(ledger.state, facility, recipe, hub));
            if (negligibleProduction(recipe, batches)) batches = 0;
            if (workBased && !IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) {
                double energy = workDefinition.energyKwhPerBatch() * budget.pricePerKwh();
                if (energy > 0) batches = Math.min(batches, ledger.ownerBalance(facility) / energy);
            }
            if (batches > 0.0) {
                if (workBased) {
                    double energy = batches * workDefinition.energyKwhPerBatch();
                    ledger.productionEnergy.merge(facility.planetId(), energy, Double::sum);
                    powerCosts = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()) ? 0 : energy * budget.pricePerKwh();
                    ledger.changeOwnerBalance(facility, -powerCosts);
                    ledger.productionCharges.merge(facility.planetId(), powerCosts, Double::sum);
                }
                Map<String, Double> inputStockBeforeProduction = new HashMap<>(inputStock);
                double cropYield = consumeInputs(recipe, batches, inputStock);
                inputOreInventory = inputOreInventory.adjusted(inputStockBeforeProduction, inputStock);
                farming = deliverProduction(recipe, batches, cropYield, facility, ledger, stock, produced, farming, pending);
                if (refining != null) refinery = refining.complete(batches, ledger.state.turn());
            }
        }
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "industry_facility_work_and_production", 1, workStart);
        long closingStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        if (recipe != null && recipe.farming() != null && farming.mature(ledger.state.turn(), recipe.farming())) {
            produce(recipe, farming.harvestableOutputBatches(ledger.state.turn()), facility, ledger, stock, produced);
            farming = farming.harvested(ledger.state.turn(), recipe.farming());
        }
        long retentionStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        Map<String, Double> retained = retainHouseholdOutputs(workDefinition, facility, produced, stock, ledger);
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "industry_household_retention", 1, retentionStart);
        long maintenanceStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        MaintenanceSettlement materialMaintenance = buyMaintenanceMaterials(facility, hub, ledger);
        addMaintenanceRecovery(facility, materialMaintenance.recoveredKg(), stock, ledger);
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "industry_material_maintenance", 1, maintenanceStart);
        long saleStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        double sales = sellStock(facility, hub, recipe, stock, sold, captured, ledger);
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "industry_stock_sale", 1, saleStart);
        double requiredFixedMaintenance = OperatingReservePolicy.maintenance(facility);
        double fixedMaintenance = Math.min(requiredFixedMaintenance,
                ledger.ownerBalance(facility));
        if (fixedMaintenance > 0.0) ledger.changeOwnerBalance(facility, -fixedMaintenance);
        double maintenance = materialMaintenance.costCredits() + fixedMaintenance;
        var result = new IndustryAccount(facility.id(), stock, produced, sold, inputCosts,
                wages, sales, 0.0, 0.0, powerCosts, ledger.cash.currentBalanceCredits(facility.id()),
                previous != null && previous.publicSubsidyEnabled(), 0.0, maintenance,
                materialMaintenance.coverageFraction(), actualPaidWorkers, refinery, farming,
                ledger.ore.getOrDefault(facility.id(), OreInventory.empty()), pending, captured,
                inputStock, inputOreInventory, retained, maintainedCapacity);
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "industry_facility_closing", 1, closingStart);
        return result;
    }

    private boolean hasStoredOutput(Map<String, Double> stock) {
        for (double amount : stock.values()) if (amount > INVENTORY_EPSILON_KG) return true;
        return false;
    }

    private Map<String, Double> retainHouseholdOutputs(ProductionWork.Definition work,
            IndustrialFacility facility, Map<String, Double> produced, Map<String, Double> stock, Ledger ledger) {
        if (work == null || work.householdRetentionShareByOutput().isEmpty()) return Map.of();
        Map<String, Double> retained = new HashMap<>();
        var artisanGoods = com.spaceconquest.engine.economy.ArtisanConsumerGoodsPolicy.load();
        for (var entry : work.householdRetentionShareByOutput().entrySet()) {
            if (entry.getValue() <= 0) continue;
            double made = Math.max(0, produced.getOrDefault(entry.getKey(), 0.0));
            double retainable = householdFoodMaterial(entry.getKey())
                    ? foodRetentionTarget(ledger, facility, entry.getKey(), made, entry.getValue(),
                            work.equipment().operatorProfession())
                    : artisanInputRetentionTarget(ledger, facility, entry.getKey(), made,
                            entry.getValue(), work.equipment().operatorProfession(), artisanGoods);
            double amount = Math.min(stock.getOrDefault(entry.getKey(), 0.0),
                    retainable);
            if (amount <= 0) continue;
            stock.computeIfPresent(entry.getKey(), (id, available) -> Math.max(0, available - amount));
            ledger.ore.compute(facility.id(), (id, inventory) -> removeRetainedAssay(
                    inventory == null ? OreInventory.empty() : inventory, entry.getKey(), amount));
            retained.put(entry.getKey(), amount);
            var reserves = householdFoodMaterial(entry.getKey())
                    ? ledger.householdFoodReservedKg : ledger.householdArtisanInputReservedKg;
            reserves.merge(facility.planetId() + "/" + work.equipment().operatorProfession()
                    + "/" + entry.getKey(), amount, Double::sum);
        }
        return Map.copyOf(retained);
    }

    private double foodRetentionTarget(Ledger ledger, IndustrialFacility facility, String material,
            double producedKg, double maximumShare, String profession) {
        var reserve = householdAnnualFoodReserve(ledger, facility, material, profession);
        return com.spaceconquest.engine.economy.ArtisanFoodReservePolicy.load().householdRetentionKg(
                producedKg, reserve.dailyNeedKg(), reserve.storedKg(), maximumShare);
    }

    private double artisanInputRetentionTarget(Ledger ledger, IndustrialFacility facility, String material,
            double producedKg, double maximumShare, String operatorProfession,
            com.spaceconquest.engine.economy.ArtisanConsumerGoodsPolicy policy) {
        if (policy.fallbackInputRatio(material) <= 0) return 0;
        var householdTotals = ledger.householdReserves.forGroup(facility.planetId(), operatorProfession);
        long artisans = householdTotals.artisanWorkers();
        double target = policy.householdInputReserveKg(material, artisans);
        double stored = householdTotals.artisanInputsKg().getOrDefault(material, 0.0);
        stored += ledger.householdArtisanInputReservedKg.getOrDefault(
                facility.planetId() + "/" + operatorProfession + "/" + material, 0.0);
        return Math.min(producedKg * maximumShare, Math.max(0, target - stored));
    }

    private boolean householdFoodMaterial(String materialId) {
        var policy = com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load();
        return policy.subsistenceFood().materialId().equals(materialId)
                || policy.basicFood().materialId().equals(materialId)
                || policy.luxuryFood().materialId().equals(materialId)
                || policy.animalSourceFood().materialId().equals(materialId);
    }

    private HouseholdFoodReserve householdAnnualFoodReserve(Ledger ledger, IndustrialFacility facility,
            String materialId, String profession) {
        var policy = com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load();
        var totals = ledger.householdReserves.forGroup(facility.planetId(), profession);
        Map<String, Double> physiology = Map.of(policy.qualityFoodEligibilityMaterial(), 1.0);
        double dailyNeed = dailyFoodNeed(policy, materialId, profession, totals.residents(), physiology);
        double stored = totals.foodKg().getOrDefault(materialId, 0.0);
        String groupKey = facility.planetId() + "/" + profession + "/" + materialId;
        stored += ledger.householdFoodReservedKg.getOrDefault(groupKey, 0.0);
        return new HouseholdFoodReserve(dailyNeed, stored);
    }

    private double dailyFoodNeed(com.spaceconquest.engine.economy.HouseholdNeedsPolicy policy,
            String materialId, String profession, long residents, Map<String, Double> physiology) {
        if (policy.subsistenceFood().materialId().equals(materialId))
            return policy.subsistenceFood().requiredKg(residents);
        if (policy.basicFood().materialId().equals(materialId))
            return policy.foodKg(false, profession, residents, physiology);
        if (policy.luxuryFood().materialId().equals(materialId))
            return policy.foodKg(true, profession, residents, physiology);
        if (policy.animalSourceFood().materialId().equals(materialId))
            return policy.animalSourceKg(profession, residents, physiology);
        return 0.0;
    }

    private OreInventory removeRetainedAssay(OreInventory inventory, String materialId, double amount) {
        double tracked = inventory.massKg(materialId);
        return tracked <= 0 ? inventory : inventory.remove(materialId, Math.min(amount, tracked), tracked);
    }

    private ArrayList<PendingProduction> releasePending(IndustryAccount previous, IndustrialFacility facility,
            Ledger ledger, Map<String, Double> stock, Map<String, Double> produced) {
        var pending = new ArrayList<PendingProduction>();
        if (previous == null) return pending;
        for (var batch : previous.pendingProduction()) {
            if (!batch.ready(ledger.state.turn())) { pending.add(batch); continue; }
            batch.outputsKg().forEach((id, kg) -> { stock.merge(id, kg, Double::sum); produced.merge(id, kg, Double::sum); });
            ledger.ore.put(facility.id(), ledger.ore.get(facility.id()).plus(batch.oreInventory()));
        }
        return pending;
    }

    private FarmingState deliverProduction(IndustryRecipeCatalog.Recipe recipe, double batches, double cropYield,
            IndustrialFacility facility,
            Ledger ledger, Map<String, Double> stock, Map<String, Double> produced, FarmingState farming,
            List<PendingProduction> pending) {
        if (recipe.work() != null && recipe.work().residenceDays() > 0) {
            var quantities = new HashMap<String, Double>();
            recipe.outputsKg().forEach((id, kg) -> quantities.put(id, kg * batches));
            pending.add(new PendingProduction(recipe.applicationId(), ledger.state.turn() + recipe.work().residenceDays(),
                    batches, quantities, outputInventory(recipe, batches, facility, ledger)));
        } else if (recipe.farming() == null) produce(recipe, batches, facility, ledger, stock, produced);
        else farming = farming.cultivate(recipe.applicationId(), ledger.state.turn(), batches,
                    recipe.farming().growingDays(), cropYield);
        return farming;
    }

    private double affordableBatches(IndustryRecipeCatalog.Recipe recipe, double requested,
                                     IndustrialFacility facility, Map<String, Double> inputStock,
                                     Ledger ledger) {
        double batches = Math.min(Math.max(0.0, requested), ProcessInput.maximumBatches(ledger.state,
                facility.planetId(), recipe.inputSources(), ledger.depositIndex, ledger.deposits,
                ledger.wildResourceStocks));
        var available = new HashMap<String, MaterialGradePolicy.MarketStock>();
        inputStock.forEach((id, kg) -> available.put(id, new MaterialGradePolicy.MarketStock(kg, 0.0)));
        return Math.min(batches, MaterialGradePolicy.planMarketInputs(recipe.requiredInputsKg(), batches,
                available, MATERIALS.values()).batches());
    }

    private boolean negligibleProduction(IndustryRecipeCatalog.Recipe recipe, double batches) {
        double outputKg = recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum() * batches;
        return !Double.isFinite(outputKg) || outputKg <= INVENTORY_EPSILON_KG;
    }

    private double consumeInputs(IndustryRecipeCatalog.Recipe recipe, double batches,
                               Map<String, Double> inputStock) {
        if (recipe.inputsKg().isEmpty()) return 1.0;
        var available = new HashMap<String, MaterialGradePolicy.MarketStock>();
        inputStock.forEach((id, kg) -> available.put(id, new MaterialGradePolicy.MarketStock(kg, 0.0)));
        var plan = MaterialGradePolicy.planMarketInputs(recipe.requiredInputsKg(), batches, available, MATERIALS.values());
        if (plan.batches() + 1e-7 < batches)
            throw new IllegalStateException("Facility input stock no longer covers the production plan");
        plan.purchaseKg().forEach((id, kg) -> inputStock.compute(id,
                (key, current) -> Math.max(0.0, (current == null ? 0.0 : current) - kg)));
        double yield = 1.0;
        if (recipe.farming() != null && !recipe.farming().yieldInputWeights().isEmpty()) {
            var used = new HashMap<String, Double>();
            recipe.farming().yieldInputWeights().forEach((id, weight) -> {
                double required = recipe.inputsKg().getOrDefault(id, 0.0) * batches;
                double amount = Math.min(required, inputStock.getOrDefault(id, 0.0));
                if (amount > 0) inputStock.compute(id, (key, current) -> Math.max(0, current - amount));
                used.put(id, amount);
            });
            yield = recipe.farming().yieldMultiplier(recipe.inputsKg(), used, batches);
        }
        inputStock.entrySet().removeIf(entry -> entry.getValue() <= INVENTORY_EPSILON_KG);
        return yield;
    }

    private MaintenanceSettlement buyMaintenanceMaterials(IndustrialFacility facility, CommercialHub hub, Ledger ledger) {
        var needs = FacilityMaintenancePolicy.dailyMaterialRequirements(ledger.state, facility);
        if (needs.isEmpty()) return new MaintenanceSettlement(0, 1, Map.of());
        if (hub == null) return new MaintenanceSettlement(0, 0, Map.of());
        CommercialHub currentHub = ledger.hubs.get(hub.id());
        var plan = planMaintenanceMaterials(needs, currentHub);
        if (plan.purchasesKg().isEmpty()) return new MaintenanceSettlement(0,
                maintenanceMaterialFraction(plan.coverageByMaterial()), Map.of());
        double buyerCost = buyerCostCredits(plan.purchasesKg(), facility, currentHub, ledger);
        double cash = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                ? Double.MAX_VALUE : Math.max(0, ledger.ownerBalance(facility));
        double cashFraction = buyerCost <= 0 ? 1 : Math.clamp(cash / buyerCost, 0, 1);
        double cost = settleMaterialPurchases(scalePurchases(plan.purchasesKg(), cashFraction),
                facility, hub, ledger, "maintenance");
        double materialFraction = maintenanceMaterialFraction(plan.coverageByMaterial());
        var installation = DevelopedFactory.installation(facility);
        var recovered = FacilityMaintenanceRecovery.recoveredKg(installation, needs,
                plan.coverageByMaterial(), cashFraction);
        return new MaintenanceSettlement(cost, Math.clamp(materialFraction * cashFraction, 0, 1), recovered);
    }

    private void addMaintenanceRecovery(IndustrialFacility facility, Map<String, Double> recoveredKg,
                                       Map<String, Double> stock, Ledger ledger) {
        if (recoveredKg.isEmpty()) return;
        var lots = new ArrayList<OreLot>();
        recoveredKg.forEach((material, kg) -> {
            if (kg < 1) return;
            stock.merge(material, kg, Double::sum);
            lots.add(new OreLot(material, "maintenance-recovery:" + facility.id(), kg,
                    OreAssay.standard(material)));
        });
        if (!lots.isEmpty()) ledger.ore.put(facility.id(),
                ledger.ore.getOrDefault(facility.id(), OreInventory.empty()).plus(new OreInventory(lots)));
    }

    private MaintenanceMaterialPlan planMaintenanceMaterials(Map<String, Double> needs, CommercialHub hub) {
        var remaining = new HashMap<String, Double>();
        var purchases = new HashMap<String, Double>();
        var coverage = new HashMap<String, Double>();
        var requirements = needs.entrySet().stream().sorted(
                java.util.Comparator.<Map.Entry<String, Double>>comparingInt(
                        entry -> MaterialGradePolicy.minimumGrade(entry.getKey(), MATERIALS.values())).reversed()
                        .thenComparing(Map.Entry::getKey)).toList();
        for (var requirement : requirements) {
            double requiredKg = requirement.getValue();
            var candidates = MaterialGradePolicy.qualifyingMaterialIds(requirement.getKey(), MATERIALS.values());
            double availableKg = 0.0;
            for (String candidate : candidates)
                availableKg += remaining.computeIfAbsent(candidate, id -> {
                    var order = hub.activeOrders().get(id);
                    return order == null ? 0.0 : Math.max(0.0, order.supplyKg());
                });
            double fraction = requiredKg <= 0.0 ? 1.0 : Math.clamp(availableKg / requiredKg, 0.0, 1.0);
            if (fraction <= 1e-9) fraction = 0.0;
            coverage.put(requirement.getKey(), fraction);
            double toPurchase = requiredKg * fraction;
            for (String candidate : candidates) {
                double available = remaining.getOrDefault(candidate, 0.0);
                double amount = Math.min(toPurchase, available);
                if (amount > 0.0) {
                    purchases.merge(candidate, amount, Double::sum);
                    remaining.put(candidate, available - amount);
                    toPurchase -= amount;
                }
                if (toPurchase <= Math.ulp(Math.abs(requiredKg)) * 8.0) break;
            }
        }
        return new MaintenanceMaterialPlan(Map.copyOf(purchases), Map.copyOf(coverage));
    }

    static double maintenanceMaterialFraction(Map<String, Double> coverageByMaterial) {
        if (coverageByMaterial == null || coverageByMaterial.isEmpty()) return 1.0;
        return Math.clamp(coverageByMaterial.values().stream().mapToDouble(value ->
                Double.isFinite(value) ? Math.clamp(value, 0.0, 1.0) : 0.0).average().orElse(1.0), 0, 1);
    }

    private Map<String, Double> scalePurchases(Map<String, Double> purchases, double fraction) {
        if (!Double.isFinite(fraction) || fraction <= 0) return Map.of();
        Map<String, Double> scaled = new HashMap<>();
        purchases.forEach((material, kg) -> {
            double amount = Math.floor(kg * Math.min(1.0, fraction));
            if (amount > 0) scaled.put(material, amount);
        });
        return Map.copyOf(scaled);
    }

    private double buyerCostCredits(Map<String, Double> purchases, IndustrialFacility facility,
                                    CommercialHub hub, Ledger ledger) {
        double total = 0;
        for (var purchase : purchases.entrySet().stream()
                .sorted(Map.Entry.comparingByKey()).toList()) {
            MarketOrder order = hub.activeOrders().get(purchase.getKey());
            if (order == null) return Double.POSITIVE_INFINITY;
            var quote = com.spaceconquest.engine.market.MarketTariffPolicy.quote(ledger.state, hub,
                    facility.ownerEntityId(), order.pricePerKg(),
                    IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()));
            total += purchase.getValue() * quote.totalPricePerKg();
        }
        return total;
    }

    private double settleMaterialPurchases(Map<String, Double> requestedMaterials,
                                           IndustrialFacility facility, CommercialHub initialHub,
                                           Ledger ledger, String requestType) {
        if (requestedMaterials.isEmpty()) return 0;
        CommercialHub hub = ledger.hubs.get(initialHub.id());
        ledger.purchases.reconcileBuyerCredits(ledger.purchaseAccountId(facility),
                IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                        ? Double.MAX_VALUE : Math.max(0.0, ledger.ownerBalance(facility)));
        double queuedBudget = ledger.purchases.availableBuyerCredits(ledger.purchaseAccountId(facility));
        double quotedRequestCost = buyerCostCredits(requestedMaterials, facility, hub, ledger);
        Map<String, Double> requestedByRequestId = new HashMap<>();
        double hubProceeds = 0.0;
        for (var purchase : requestedMaterials.entrySet().stream()
                .sorted(Map.Entry.comparingByKey()).toList()) {
            MarketOrder order = hub.activeOrders().get(purchase.getKey());
            if (order == null) throw new IllegalStateException("Market order disappeared for " + purchase.getKey());
            double amount = purchase.getValue();
            var quote = com.spaceconquest.engine.market.MarketTariffPolicy.quote(ledger.state, hub,
                    facility.ownerEntityId(), order.pricePerKg(),
                    IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()));
            double buyerPrice = quote.totalPricePerKg();
            ledger.purchases.reconcileStock(hub.id(), purchase.getKey(), order.supplyKg());
            String requestId = facility.id() + ":" + requestType + ":" + ledger.nextPurchaseRequestId++;
            ledger.purchases.submit(requestId, ledger.purchaseAccountId(facility), hub.id(),
                    purchase.getKey(), amount, buyerPrice, buyerPrice, quote.hubPricePerKg(),
                    quote.governmentId());
            requestedByRequestId.put(requestId, amount);
        }
        var receipts = ledger.purchases.settlePending();
        double cost = 0.0;
        for (var receipt : receipts) {
            double requested = requestedByRequestId.getOrDefault(receipt.requestId(), 0.0);
            if (!purchaseSettlementCoversRequest(requested, receipt.purchasedKg()))
                throw new IllegalStateException("Market purchase queue no longer covers the production plan: facility="
                        + facility.id() + ", resource=" + receipt.resourceId() + ", requestedKg=" + requested
                        + ", purchasedKg=" + receipt.purchasedKg() + ", paymentCredits=" + receipt.paymentCredits()
                        + ", remainingBuyerCredits=" + ledger.purchases.availableBuyerCredits(receipt.buyerId())
                        + ", buyerCreditsBeforeSettlement=" + queuedBudget
                        + ", quotedRequestCost=" + quotedRequestCost
                        + ", requestedMaterials=" + requestedMaterials
                        + ", remainingHubStockKg=" + ledger.purchases.availableStockKg(receipt.hubId(), receipt.resourceId()));
            cost += receipt.paymentCredits();
            hubProceeds += receipt.hubProceedsCredits();
            ledger.creditTariff(receipt.tariffRecipientId(), receipt.tariffCredits());
            hub = ledger.hubs.get(initialHub.id());
            MarketOrder order = hub.activeOrders().get(receipt.resourceId());
            double remaining = Math.max(0.0, order.supplyKg() - receipt.purchasedKg());
            ledger.replaceOrder(hub, receipt.resourceId(), remaining,
                    hub.currentStoredWeightKg() - receipt.purchasedKg());
        }
        if (IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) return 0.0;
        ledger.changeOwnerBalance(facility, -cost);
        ledger.changeHubCash(initialHub.id(), hubProceeds);
        return cost;
    }

    static boolean purchaseSettlementCoversRequest(double requestedKg, double purchasedKg) {
        return roundedKilograms(Math.max(0.0, requestedKg - purchasedKg)) == 0;
    }

    private static long roundedKilograms(double quantityKg) {
        double nonNegative = Math.max(0.0, quantityKg);
        return Math.round(nonNegative + 4.0 * Math.ulp(nonNegative));
    }

    private MaterialGradePolicy.InputPlan planMarketInputs(GameState state, IndustrialFacility facility,
                                                            IndustryRecipeCatalog.Recipe recipe, double batches,
                                                            CommercialHub hub) {
        return MaterialGradePolicy.planMarketInputs(recipe.inputsKg(), batches,
                MaterialGradePolicy.marketStock(state, facility, hub), MaterialGradePolicy.catalog());
    }

    private void produce(IndustryRecipeCatalog.Recipe recipe, double batches,
                         IndustrialFacility facility, Ledger ledger,
                         Map<String, Double> stock, Map<String, Double> produced) {
        ledger.ore.put(facility.id(), ledger.ore.getOrDefault(facility.id(), OreInventory.empty())
                .plus(outputInventory(recipe, batches, facility, ledger)));
        for (var output : recipe.outputsKg().entrySet()) {
            double amount = output.getValue() * batches;
            stock.merge(output.getKey(), amount, Double::sum);
            produced.merge(output.getKey(), amount, Double::sum);
        }
    }

    private OreInventory outputInventory(IndustryRecipeCatalog.Recipe recipe, double batches,
                                         IndustrialFacility facility, Ledger ledger) {
        var extracted = ProcessInput.extractDeposits(ledger.depositIndex, ledger.deposits,
                facility.planetId(), recipe.inputSources(), batches);
        ProcessInput.extractWildResources(ledger.wildResourceStocks, facility.planetId(),
                recipe.inputSources(), batches);
        var made = ledger.plannedOre.getOrDefault(facility.id(), OreInventory.empty());
        var lots = new ArrayList<OreLot>();
        var extractedMaterials = extracted.lots().stream().map(OreLot::materialId).collect(java.util.stream.Collectors.toSet());
        for (var lot : made.lots()) if (!extractedMaterials.contains(lot.materialId())) lots.add(lot.scale(batches));
        recipe.outputAssays().forEach((id, assay) -> {
            double outputKg = recipe.outputsKg().getOrDefault(id, 0.0);
            if (outputKg > 0 && made.massKg(id) <= 0 && !extractedMaterials.contains(id))
                lots.add(new OreLot(id, "process:" + recipe.applicationId(), outputKg * batches, assay));
        });
        for (var output : recipe.outputsKg().entrySet()) {
            var material = MATERIALS.get(output.getKey());
            if (material == null || material.hydrocarbonFamilyVolumePercent().isEmpty()
                    && material.distillationVolumePercentByBoilingPointC().isEmpty()
                    || recipe.outputAssays().containsKey(output.getKey())) continue;
            if (extractedMaterials.contains(output.getKey())) continue;
            double tracked = made.massKg(output.getKey());
            if (output.getValue() > tracked)
                lots.add(new OreLot(output.getKey(), "process:" + recipe.applicationId(),
                        (output.getValue() - tracked) * batches, OreAssay.standard(output.getKey())));
        }
        // A direct extraction preserves the deposit assay rather than duplicating planned or reference stock.
        for (var lot : extracted.lots()) if (recipe.outputsKg().containsKey(lot.materialId())) lots.add(lot);
        return new OreInventory(lots);
    }

    private double sellStock(IndustrialFacility facility, CommercialHub initialHub,
                               IndustryRecipeCatalog.Recipe recipe,
                               Map<String, Double> stock, Map<String, Double> sold,
                               Map<String, Double> captured, Ledger ledger) {
        if (initialHub == null) return 0.0;
        long normalizeStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        boolean hasPhysicalStock = false;
        for (double amount : stock.values()) {
            if (amount > INVENTORY_EPSILON_KG) {
                hasPhysicalStock = true;
                break;
            }
        }
        if (!hasPhysicalStock) {
            stock.clear();
            OreInventory inventory = ledger.ore.get(facility.id());
            if (inventory != null && !inventory.lots().isEmpty())
                ledger.ore.put(facility.id(), inventory.aligned(stock));
            com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                    "industry_stock_normalization", 1, normalizeStart);
            return 0.0;
        }
        var stockEntries = stock.entrySet().iterator();
        while (stockEntries.hasNext()) {
            var entry = stockEntries.next();
            double kg = entry.getValue();
            double roundedKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(kg);
            if (roundedKg <= INVENTORY_EPSILON_KG) stockEntries.remove();
            else if (roundedKg != kg) entry.setValue(roundedKg);
        }
        ledger.ore.put(facility.id(), ledger.ore.getOrDefault(facility.id(), OreInventory.empty()).aligned(stock));
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "industry_stock_normalization", stock.size(), normalizeStart);
        long contractSaleStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        double gross = sellContractedStock(facility, initialHub, stock, sold, ledger);
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "industry_stock_contract_sales", stock.size(), contractSaleStart);
        boolean hive = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType());
        Iterable<String> resources = stock.size() <= 1 ? stock.keySet()
                : stock.keySet().stream().sorted().toList();
        long marketSaleStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        for (String resource : resources) {
            double availableKg = stock.getOrDefault(resource, 0.0);
            if (availableKg <= INVENTORY_EPSILON_KG) {
                stock.remove(resource);
                var inventory = ledger.ore.getOrDefault(facility.id(), OreInventory.empty());
                double trackedKg = inventory.massKg(resource);
                if (trackedKg > 0) ledger.ore.put(facility.id(), inventory.remove(resource, trackedKg, trackedKg));
                continue;
            }
            CommercialHub hub = ledger.hubs.get(initialHub.id());
            availableKg = ledger.gasCaptureAvailableKg(facility, resource, availableKg);
            if (availableKg <= INVENTORY_EPSILON_KG) continue;
            MarketOrder order = hub.activeOrders().get(resource);
            boolean orbitalGasCapture = ledger.orbitalGasCaptureEnabled(facility, resource);
            if (!hive && !orbitalGasCapture && (order == null || order.demandKg() <= 0.0)) continue;
            double freeSpace = ledger.marketIntakeCapacityKg(hub, order);
            if (freeSpace <= 0) continue;
            boolean surfaceWater = "purified_water".equals(resource)
                    && order != null && ledger.surfaceWaterOnDemand(hub);
            double demandResponsiveKg = order == null ? 0 : FactoryStaffing.demandResponsiveOutputKg(
                    order.demandKg(), FactoryStaffing.replenishmentTargetKg(hub, recipe, resource), order.supplyKg());
            double wantedKg = surfaceWater ? Math.max(0.0, order.demandKg() - order.supplyKg())
                    : hive || orbitalGasCapture ? freeSpace : demandResponsiveKg;
            double amount = Math.min(availableKg, Math.min(freeSpace, wantedKg));
            if (amount <= 0) continue;
            var inventory = ledger.ore.getOrDefault(facility.id(), OreInventory.empty());
            double price = hive ? 0.0 : wholesaleBidPerKg(hub, order, inventory, resource,
                    stock.get(resource)) * WHOLESALE_SHARE;
            double cashAllowance = Double.MAX_VALUE;
            if (!hive && !orbitalGasCapture && price > 0) {
                cashAllowance = ledger.hubPurchaseCashCredits(hub.id(), resource);
                double certifiedCredit = ledger.hubPurchaseCreditCredits(hub.id(), resource, price);
                amount = Math.min(amount, (cashAllowance + certifiedCredit) / price);
            }
            amount = Math.floor(amount);
            if (amount <= 0.0) continue;
            var inventoryTransfer = inventory.transfer(resource, amount, stock.get(resource));
            var transferred = inventoryTransfer.transferred();
            double soldAmount = amount;
            double payment = amount * price;
            if (!hive && orbitalGasCapture) {
                double wantedByBuyers = order == null ? 0.0
                        : Math.max(0.0, MarketStockpilePolicy.targetStockKg(order) - order.supplyKg());
                soldAmount = Math.floor(Math.min(amount, wantedByBuyers));
                if (price > 0) soldAmount = Math.min(soldAmount,
                        ledger.hubPurchaseCashCredits(hub.id(), resource) / price);
                payment = soldAmount * price;
                captured.merge(resource, amount - soldAmount, Double::sum);
            }
            if (!hive) {
                double cashPayment = orbitalGasCapture ? payment : Math.min(payment, cashAllowance);
                ledger.recordHubPurchase(hub.id(), resource, cashPayment);
                ledger.payHubSupplier(facility, hub.id(), cashPayment, payment - cashPayment);
                ledger.changeOwnerBalance(facility, payment);
            }
            ledger.recordStockSale(hub, resource, amount, transferred);
            ledger.ore.put(facility.id(), inventoryTransfer.remaining());
            ledger.recordGasCapture(facility, resource, amount);
            stock.put(resource, Math.max(0.0, stock.get(resource) - amount));
            if (soldAmount > 0) sold.merge(resource, soldAmount, Double::sum);
            if (!hive) gross += payment;
        }
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "industry_stock_market_sales", stock.size(), marketSaleStart);
        stock.entrySet().removeIf(entry -> entry.getValue() <= INVENTORY_EPSILON_KG);
        return gross;
    }

    private double wholesaleBidPerKg(CommercialHub hub, MarketOrder order, OreInventory inventory,
                                     String resource, double stockKg) {
        if (order != null && inventory.lots().isEmpty() && order.oreInventory().lots().isEmpty())
            return order.pricePerKg();
        return com.spaceconquest.engine.market.OrePricing.bidPrice(hub, resource,
                inventory.assay(resource, stockKg));
    }

    static double marketIntakeCapacityKg(CommercialHub hub, MarketOrder order) {
        double physicalSpace = Math.max(0.0, hub.storageCapacityKg() - hub.currentStoredWeightKg());
        if (order == null) return physicalSpace;
        double crossDockSpace = Math.max(0.0, order.demandKg() - order.supplyKg());
        return physicalSpace + crossDockSpace;
    }

    static double marketIntakeCapacityKg(GameState state, CommercialHub hub, MarketOrder order) {
        double physicalSpace = com.spaceconquest.engine.market.MarketStoragePolicy.availableKg(state, hub);
        if (order == null) return physicalSpace;
        return physicalSpace + Math.max(0.0, order.demandKg() - order.supplyKg());
    }

    private double sellContractedStock(IndustrialFacility facility, CommercialHub initialHub, Map<String, Double> stock,
                                       Map<String, Double> sold, Ledger ledger) {
        double receipts = 0;
        for (int index : ledger.contractIndexesByFacility.getOrDefault(facility.id(), List.of())) {
            var contract = ledger.contracts.get(index);
            if (!contract.openAt(ledger.state.turn()) || !contract.facilityId().equals(facility.id())
                    || !contract.supplierOwnerId().equals(facility.ownerEntityId()) || !contract.hubId().equals(initialHub.id())) continue;
            var hub = ledger.hubs.get(initialHub.id());
            double captureable = ledger.gasCaptureAvailableKg(facility, contract.materialId(),
                    stock.getOrDefault(contract.materialId(), 0.0));
            double quantity = Math.min(contract.remainingKg(), Math.min(captureable,
                    ledger.availableMarketStorageKg(hub)));
            quantity = Math.floor(quantity);
            if (quantity <= 0) continue;
            double payment = quantity * contract.pricePerKg();
            var inventory = ledger.ore.getOrDefault(facility.id(), OreInventory.empty());
            var inventoryTransfer = inventory.transfer(contract.materialId(), quantity,
                    stock.get(contract.materialId()));
            var transferred = inventoryTransfer.transferred();
            ledger.changeOwnerBalance(facility, payment);
            ledger.contractPayments.add(ledger.contractPayment(facility, contract, payment));
            var order = hub.activeOrders().get(contract.materialId());
            ledger.replaceOrder(hub, contract.materialId(), (order == null ? 0 : order.supplyKg()) + quantity,
                    hub.currentStoredWeightKg() + quantity);
            ledger.addOre(hub.id(), contract.materialId(), transferred);
            ledger.ore.put(facility.id(), inventoryTransfer.remaining());
            ledger.recordGasCapture(facility, contract.materialId(), quantity);
            stock.put(contract.materialId(), Math.max(0, stock.get(contract.materialId()) - quantity));
            sold.merge(contract.materialId(), quantity, Double::sum);
            var delivered = contract.delivered(quantity);
            if (com.spaceconquest.engine.market.SupplyContract.FULFILLED.equals(delivered.status()))
                ledger.refundUnusedContractEscrow(hub.id(), contract.id(),
                        Math.max(0, contract.escrowCredits() - payment));
            ledger.contracts.set(index, delivered);
            receipts += payment;
        }
        return receipts;
    }

    private static final class Ledger {
        private final GameState state;
        private final List<com.spaceconquest.engine.market.SupplyContract> contracts;
        private final Map<String, List<Integer>> contractIndexesByFacility;
        private final Map<String, Empire> empires = new LinkedHashMap<>();
        private final Map<String, Corporation> corporations = new LinkedHashMap<>();
        private final Map<String, CommercialHub> hubs = new LinkedHashMap<>();
        private final Map<String, MarketAccount> marketAccounts = new LinkedHashMap<>();
        private final Map<String, Double> openingHubFunds = new HashMap<>();
        private final Map<String, Double> incomingHubFunds = new HashMap<>();
        private final Map<String, Map<String, Double>> hubPurchaseWeights = new HashMap<>();
        private final Map<String, Double> hubPurchaseWeightTotals = new HashMap<>();
        private final Map<String, Map<String, Double>> hubPurchasesByMaterial = new HashMap<>();
        private final Map<String, Double> demandBasketCredits = new HashMap<>();
        private final Map<String, GeologicalDeposit> deposits = new LinkedHashMap<>();
        private final Map<String, com.spaceconquest.engine.ecology.WildResourceStock> wildResourceStocks = new LinkedHashMap<>();
        private final ProcessInput.DepositIndex depositIndex;
        private final Map<String, OreInventory> ore = new HashMap<>();
        private final Map<String, OreInventory> plannedOre = new HashMap<>();
        private final IndustryOperatingLedger cash;
        private final MarketPurchaseQueue purchases;
        private final List<SupplierPayment> supplierPayments = new ArrayList<>();
        private final List<ContractPayment> contractPayments = new ArrayList<>();
        private final List<EscrowRefund> escrowRefunds = new ArrayList<>();
        private long nextPurchaseRequestId;
        private final Map<String, Double> imperialReceipts = new HashMap<>();
        private final Map<String, Double> imperialExpenses = new HashMap<>();
        private final Map<String, Double> productionEnergy = new HashMap<>();
        private final Map<String, Double> productionCharges = new HashMap<>();
        private final Map<String, Double> householdFoodReservedKg = new HashMap<>();
        private final Map<String, Double> householdArtisanInputReservedKg = new HashMap<>();
        private final IndustryHouseholdReserveIndex householdReserves;
        private final Map<String, Double> productionPlantSales = new HashMap<>();
        private final Map<String, Double> remainingIndustrialGasCaptureKg = new HashMap<>();
        private final Map<String, OrbitalStation> stationsById = new HashMap<>();
        private final Map<String, List<IndustrialFacility>> generatorsByBody = new HashMap<>();
        private final Map<String, Double> generatedKwhByGenerator = new HashMap<>();
        private final Map<String, Boolean> storageLimitedByEntity = new HashMap<>();
        private final Map<String, Boolean> surfaceWaterByEntity = new HashMap<>();

        private double availableMarketStorageKg(CommercialHub hub) {
            boolean limited = storageLimitedByEntity.computeIfAbsent(hub.entityId(), entityId ->
                    com.spaceconquest.engine.market.MarketStoragePolicy.capacityLimited(state, entityId));
            return limited ? Math.max(0.0, hub.storageCapacityKg() - hub.currentStoredWeightKg()) : Double.MAX_VALUE;
        }

        private double marketIntakeCapacityKg(CommercialHub hub, MarketOrder order) {
            double physicalSpace = availableMarketStorageKg(hub);
            return order == null ? physicalSpace : physicalSpace + Math.max(0.0, order.demandKg() - order.supplyKg());
        }

        private boolean surfaceWaterOnDemand(CommercialHub hub) {
            return surfaceWaterByEntity.computeIfAbsent(hub.entityId(), entityId ->
                    com.spaceconquest.engine.market.MarketStoragePolicy.surfaceWaterOnDemand(state, entityId));
        }

        private void payProductionGenerators() {
            if (productionCharges.isEmpty()) return;
            indexProductionGenerators(state);
            for (var charge : productionCharges.entrySet()) {
                var generators = generatorsByBody.getOrDefault(charge.getKey(), List.of());
                double generated = generators.stream().mapToDouble(generator ->
                        generatedKwhByGenerator.getOrDefault(generator.id(), 0.0)).sum();
                if (generated <= 0) continue;
                for (var generator : generators) {
                    double energy = generatedKwhByGenerator.getOrDefault(generator.id(), 0.0);
                    double payment = charge.getValue() * energy / generated;
                    changeOwnerBalance(generator, payment);
                    productionPlantSales.merge(generator.id(), payment, Double::sum);
                }
            }
        }

        private Ledger(GameState state, MarketPurchaseQueue sharedPurchases) {
            this.state = state;
            depositIndex = ProcessInput.indexForState(state);
            householdReserves = IndustryHouseholdReserveIndex.from(state.householdAccounts());
            contracts = new ArrayList<>(state.businessLedger().contracts());
            var contractIndexes = new HashMap<String, List<Integer>>();
            for (int index = 0; index < contracts.size(); index++)
                contractIndexes.computeIfAbsent(contracts.get(index).facilityId(), ignored -> new ArrayList<>())
                        .add(index);
            contractIndexes.replaceAll((facilityId, indexes) -> List.copyOf(indexes));
            contractIndexesByFacility = Map.copyOf(contractIndexes);
            cash = new IndustryOperatingLedger(state.industryAccounts());
            for (Empire item : state.empires()) empires.put(item.id(), item);
            for (Corporation item : state.corporations()) corporations.put(item.id(), item);
            for (CommercialHub item : state.commercialHubs()) hubs.put(item.id(), item);
            for (MarketAccount item : state.marketAccounts()) {
                marketAccounts.put(item.hubId(), item);
                openingHubFunds.put(item.hubId(), item.unsettledSalesCredits());
            }
            for (OrbitalStation station : state.orbitalStations()) stationsById.putIfAbsent(station.id(), station);
            for (GeologicalDeposit item : state.geologicalDeposits()) deposits.put(item.id(), item);
            for (var item : state.wildResourceStocks()) wildResourceStocks.put(item.id(), item);
            initializeHubPurchaseWeights(state);
            purchases = sharedPurchases == null ? purchaseQueue(state) : sharedPurchases;
        }

        private void indexProductionGenerators(GameState state) {
            Set<String> generatorIds = new HashSet<>();
            for (IndustrialFacility facility : state.industrialFacilities())
                if (PowerPlantCatalog.find(facility.applicationId()) != null) {
                    generatorsByBody.computeIfAbsent(facility.planetId(), ignored -> new ArrayList<>()).add(facility);
                    generatorIds.add(facility.id());
                }
            for (IndustryAccount account : state.industryAccounts())
                if (generatorIds.contains(account.facilityId()))
                    generatedKwhByGenerator.merge(account.facilityId(), account.generatedKwh(), Double::sum);
        }

        private void initializeHubPurchaseWeights(GameState state) {
            Map<String, Set<String>> offeredByHub = new HashMap<>();
            for (IndustrialFacility facility : state.industrialFacilities()) {
                CommercialHub hub = hubOn(facility);
                if (hub == null) continue;
                Set<String> materials = offeredByHub.computeIfAbsent(hub.id(), ignored -> new java.util.HashSet<>());
                IndustryAccount account = cash.account(facility.id());
                if (account != null) account.unsoldStockKg().forEach((materialId, kg) -> {
                    if (kg > INVENTORY_EPSILON_KG) materials.add(materialId);
                });
            }
            for (var hubEntry : offeredByHub.entrySet()) {
                CommercialHub hub = hubs.get(hubEntry.getKey());
                Map<String, Double> weights = new HashMap<>();
                for (String materialId : hubEntry.getValue()) {
                    MarketOrder order = hub.activeOrders().get(materialId);
                    if (order == null) continue;
                    double targetKg = MarketStockpilePolicy.targetStockKg(order);
                    double gapKg = Math.max(0, targetKg - order.supplyKg());
                    double coverageDeficit = targetKg <= 0 ? 0 : gapKg / targetKg;
                    double weight = coverageDeficit * (1.0 + Math.max(0, order.shortcomingScore()));
                    if (Double.isFinite(weight) && weight > 0) weights.put(materialId, weight);
                }
                hubPurchaseWeights.put(hubEntry.getKey(), Map.copyOf(weights));
                hubPurchaseWeightTotals.put(hubEntry.getKey(), weights.values().stream().mapToDouble(Double::doubleValue).sum());
            }
        }

        private MarketPurchaseQueue purchaseQueue(GameState state) {
            Map<MarketPurchaseQueue.StockKey, Double> stock = new HashMap<>();
            for (var hub : state.commercialHubs()) for (var order : hub.activeOrders().values())
                stock.put(new MarketPurchaseQueue.StockKey(hub.id(), order.resourceId()), order.supplyKg());
            Map<String, Double> credits = new HashMap<>();
            for (var facility : state.industrialFacilities()) credits.put(purchaseAccountId(facility),
                    IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()) ? Double.MAX_VALUE : ownerBalance(facility));
            return new MarketPurchaseQueue(stock, credits);
        }

        private String purchaseAccountId(IndustrialFacility facility) {
            return MarketPurchaseQueue.purchaseAccountId(facility);
        }

        private double gasCaptureAvailableKg(IndustrialFacility facility, String materialId, double availableKg) {
            Material material = MATERIALS.get(materialId);
            if (material == null || !material.isGas()) return availableKg;
            var station = stationsById.get(facility.planetId());
            if (station == null) return availableKg;
            double capacity = remainingIndustrialGasCaptureKg.computeIfAbsent(station.id(), ignored ->
                    station.modules().stream().filter(StationModule::isOnline)
                            .mapToDouble(this::staffedGasCaptureCapacity).sum());
            return Math.min(availableKg, Math.max(0, capacity));
        }

        private boolean orbitalGasCaptureEnabled(IndustrialFacility facility, String materialId) {
            Material material = MATERIALS.get(materialId);
            if (material == null || !material.isGas()) return false;
            var station = stationsById.get(facility.planetId());
            return station != null && station.modules().stream().filter(StationModule::isOnline)
                    .anyMatch(module -> staffedGasCaptureCapacity(module) > 0);
        }

        private double staffedGasCaptureCapacity(StationModule module) {
            double base = INDUSTRIAL_GAS_CAPTURE_CAPACITY.getOrDefault(module.type(), 0.0);
            if (base <= 0.0) return 0.0;
            if (module.requiredWorkers() <= 0) return base;
            return base * Math.clamp((double) module.paidWorkers() / module.requiredWorkers(), 0, 1);
        }

        private void recordGasCapture(IndustrialFacility facility, String materialId, double capturedKg) {
            Material material = MATERIALS.get(materialId);
            if (capturedKg <= 0 || material == null || !material.isGas()) return;
            var station = stationsById.get(facility.planetId());
            if (station != null) remainingIndustrialGasCaptureKg.computeIfPresent(station.id(),
                    (id, remaining) -> Math.max(0, remaining - capturedKg));
        }

        private CommercialHub hubOn(IndustrialFacility facility) {
            String hubId = state.facilityMarketHubIds().get(facility.id());
            CommercialHub hub = hubId == null || hubId.isBlank() ? null : hubs.get(hubId);
            return hub != null && facility.planetId().equals(hub.entityId()) ? hub : null;
        }


        private double ownerBalance(IndustrialFacility facility) {
            if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) {
                return cash.balance(facility);
            }
            if (!IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) return 0.0;
            Corporation owner = corporations.get(facility.ownerEntityId());
            return owner == null ? 0.0 : owner.liquidCapitalReserves();
        }

        private void changeOwnerBalance(IndustrialFacility facility, double delta) {
            if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) {
                cash.change(facility, delta);
                purchases.reconcileBuyerCredits(purchaseAccountId(facility), Math.max(0.0, ownerBalance(facility)));
                return;
            }
            if (!IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) return;
            Corporation owner = corporations.get(facility.ownerEntityId());
            if (owner == null) return;
            corporations.put(owner.id(), new Corporation(owner.id(), owner.name(), owner.empireId(),
                    owner.headquartersEntityId(), owner.marketOrientation(),
                    Math.max(0.0, owner.liquidCapitalReserves() + delta), owner.ownedFacilityIds(),
                    owner.ownedShipIds(), owner.claimedVeinIds(), owner.controlledSystemIds()));
            purchases.reconcileBuyerCredits(purchaseAccountId(facility), Math.max(0.0, ownerBalance(facility)));
        }

        private double hubCash(String hubId) {
            MarketAccount account = marketAccounts.get(hubId);
            return account == null ? 0.0 : account.unsettledSalesCredits();
        }

        private double hubPurchaseCashCredits(String hubId, String materialId) {
            double totalWeight = hubPurchaseWeightTotals.getOrDefault(hubId, 0.0);
            if (totalWeight <= 0) return hubCash(hubId);
            double materialWeight = hubPurchaseWeights.getOrDefault(hubId, Map.of())
                    .getOrDefault(materialId, 0.0);
            double funds = openingHubFunds.getOrDefault(hubId, 0.0)
                    + incomingHubFunds.getOrDefault(hubId, 0.0);
            if (materialWeight <= 0) return unallocatedHubPurchaseCredits(hubId, funds, totalWeight);
            double allocation = funds * materialWeight / totalWeight;
            double spent = hubPurchasesByMaterial.getOrDefault(hubId, Map.of())
                    .getOrDefault(materialId, 0.0);
            return Math.min(hubCash(hubId), Math.max(0.0, allocation - spent));
        }

        private double hubPurchaseCreditCredits(String hubId, String materialId, double wholesalePrice) {
            CommercialHub hub = hubs.get(hubId);
            MarketAccount account = marketAccounts.get(hubId);
            double basket = demandBasketCredits.computeIfAbsent(hubId,
                    ignored -> MarketCreditPolicy.availableDemandBasketCredit(hub, account));
            return MarketCreditPolicy.availableSupplierCredit(hub, account, materialId, wholesalePrice, basket);
        }

        private void updateDemandBasket(String hubId, MarketOrder prior, MarketOrder updated) {
            Double current = demandBasketCredits.get(hubId);
            if (current == null) return;
            double next = current - MarketCreditPolicy.demandBasketContribution(prior)
                    + MarketCreditPolicy.demandBasketContribution(updated);
            demandBasketCredits.put(hubId, Math.max(0.0, next));
        }

        private double unallocatedHubPurchaseCredits(String hubId, double funds, double totalWeight) {
            double reserved = 0.0;
            var weights = hubPurchaseWeights.getOrDefault(hubId, Map.of());
            var spent = hubPurchasesByMaterial.getOrDefault(hubId, Map.of());
            for (var entry : weights.entrySet()) {
                double allocation = funds * entry.getValue() / totalWeight;
                reserved += Math.max(0.0, allocation - spent.getOrDefault(entry.getKey(), 0.0));
            }
            return Math.max(0.0, hubCash(hubId) - reserved);
        }

        private void recordHubPurchase(String hubId, String materialId, double credits) {
            hubPurchasesByMaterial.computeIfAbsent(hubId, ignored -> new HashMap<>())
                    .merge(materialId, Math.max(0.0, credits), Double::sum);
        }

        private void changeHubCash(String hubId, double delta) {
            MarketAccount account = marketAccounts.getOrDefault(hubId, new MarketAccount(hubId, 0.0));
            if (delta > 0) incomingHubFunds.merge(hubId, delta, Double::sum);
            marketAccounts.put(hubId, delta > 0.0 ? account.receive(delta) : account.adjustCash(delta));
        }

        private void payHubSupplier(IndustrialFacility facility, String hubId,
                                    double cashCredits, double financedCredits) {
            MarketAccount account = marketAccounts.getOrDefault(hubId, new MarketAccount(hubId, 0.0));
            marketAccounts.put(hubId, account.spendCash(cashCredits).borrowForDemand(financedCredits));
            if (cashCredits + financedCredits <= 0.0) return;
            boolean publicFacility = IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType());
            supplierPayments.add(new SupplierPayment(facility.id(),
                    publicFacility ? "PUBLIC_FACILITY" : "CORPORATION",
                    publicFacility ? facility.id() : facility.ownerEntityId(),
                    publicFacility ? "OPERATING_CASH" : "CASH", hubId,
                    cashCredits, financedCredits));
        }

        private ContractPayment contractPayment(IndustrialFacility facility,
                com.spaceconquest.engine.market.SupplyContract contract, double amount) {
            boolean publicFacility = IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType());
            return new ContractPayment(contract.id(), publicFacility ? "PUBLIC_FACILITY" : "CORPORATION",
                    publicFacility ? facility.id() : facility.ownerEntityId(),
                    publicFacility ? "OPERATING_CASH" : "CASH", contract.hubId(), amount);
        }

        private void refundUnusedContractEscrow(String hubId, String contractId, double amount) {
            if (amount <= 0.0) return;
            MarketAccount before = marketAccounts.getOrDefault(hubId, new MarketAccount(hubId, 0.0));
            changeHubCash(hubId, amount);
            MarketAccount after = marketAccounts.getOrDefault(hubId, before);
            escrowRefunds.add(new EscrowRefund(contractId, hubId, amount,
                    Math.max(0.0, after.unsettledSalesCredits() - before.unsettledSalesCredits()),
                    Math.max(0.0, before.demandBackedCreditDebtCredits()
                            - after.demandBackedCreditDebtCredits())));
        }

        private void creditTariff(String governmentId, double amount) {
            Empire government = empires.get(governmentId);
            if (government == null || amount <= 0.0) return;
            empires.put(governmentId, new Empire(government.id(), government.name(),
                    government.raceId(), government.societyStructure(),
                    government.treasuryCredits() + amount, government.corporateTaxRate(),
                    government.controlledSystemIds(), government.ministries(),
                    government.systemGovernorAssignments(), government.unlockedTechIds(),
                    government.activeShipDesignIds(), government.corporateInterestExpenseDeductibility()));
        }

        private void replaceOrder(CommercialHub hub, String resource, double quantity, double storedWeight) {
            MarketOrder prior = hub.activeOrders().get(resource);
            var updated = new MarketOrder(resource, Math.max(0.0, quantity),
                    prior == null ? 0.0 : prior.demandKg(), prior == null ? 2.0 : prior.pricePerKg(),
                    prior == null ? 0.0 : prior.shortcomingScore(),
                    prior == null ? null : prior.withSupply(Math.max(0.0, quantity)).oreInventory());
            updateDemandBasket(hub.id(), prior, updated);
            hubs.put(hub.id(), hub.withMaterialInventory(state.turn(), Math.max(0.0, storedWeight), resource, updated));
            purchases.reconcileStock(hub.id(), resource, Math.max(0.0, quantity));
        }

        private void addOre(String hubId, String resource, OreInventory incoming) {
            var hub = hubs.get(hubId);
            MarketOrder prior = hub.activeOrders().get(resource);
            var order = com.spaceconquest.engine.market.OrePricing.withIncoming(hub.activeOrders().get(resource), incoming, hub);
            updateDemandBasket(hub.id(), prior, order);
            hubs.put(hubId, hub.withMaterialInventory(state.turn(), hub.currentStoredWeightKg(), resource, order));
            purchases.reconcileStock(hubId, resource, order.supplyKg());
        }

        private void recordStockSale(CommercialHub hub, String resource, double quantity, OreInventory incoming) {
            MarketOrder prior = hub.activeOrders().get(resource);
            double updatedSupply = Math.max(0.0, (prior == null ? 0.0 : prior.supplyKg()) + quantity);
            MarketOrder supplied = new MarketOrder(resource, updatedSupply,
                    prior == null ? 0.0 : prior.demandKg(), prior == null ? 2.0 : prior.pricePerKg(),
                    prior == null ? 0.0 : prior.shortcomingScore(),
                    prior == null ? null : prior.withSupply(updatedSupply).oreInventory());
            if (prior == null && !incoming.assay(resource, quantity)
                    .sameComposition(com.spaceconquest.engine.industry.OreAssay.standard(resource))) {
                replaceOrder(hub, resource, updatedSupply, hub.currentStoredWeightKg() + quantity);
                addOre(hub.id(), resource, incoming);
                return;
            }
            MarketOrder updated = saleOrderWithIncoming(supplied, incoming, hub);
            updateDemandBasket(hub.id(), prior, updated);
            hubs.put(hub.id(), hub.withMaterialInventory(state.turn(),
                    hub.currentStoredWeightKg() + quantity, resource, updated));
            purchases.reconcileStock(hub.id(), resource, updated.supplyKg());
        }

        private MarketOrder saleOrderWithIncoming(MarketOrder supplied, OreInventory incoming,
                                                  CommercialHub hub) {
            String resource = supplied.resourceId();
            if (hasStandardAssay(resource, supplied.oreInventory())
                    && hasStandardAssay(resource, incoming))
                return new MarketOrder(resource, supplied.supplyKg(), supplied.demandKg(),
                        supplied.pricePerKg(), supplied.shortcomingScore(),
                        supplied.oreInventory().plus(incoming));
            return com.spaceconquest.engine.market.OrePricing.withIncoming(supplied, incoming, hub);
        }

        private boolean hasStandardAssay(String resource, OreInventory inventory) {
            OreAssay standard = OreAssay.standard(resource);
            for (OreLot lot : inventory.lots())
                if (!resource.equals(lot.materialId()) || !standard.sameComposition(lot.assay())) return false;
            return true;
        }
    }
}
