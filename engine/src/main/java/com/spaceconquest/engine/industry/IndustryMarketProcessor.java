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
    private static final double PURCHASE_SETTLEMENT_EPSILON_KG = 1e-6;
    private record LaunchSettlement(double fees, double powerCosts) {
        private LaunchSettlement plus(LaunchSettlement other) {
            return new LaunchSettlement(fees + other.fees(), powerCosts + other.powerCosts());
        }
    }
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
                             Map<String, Double> imperialReceipts, Map<String, Double> imperialExpenses,
                             Map<String, Double> productionEnergyKwh, Map<String, Double> productionPlantSales,
                             com.spaceconquest.engine.economy.BusinessLedger businessLedger) {}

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
        Ledger ledger = new Ledger(state, sharedPurchases);
        Map<String, IndustryAccount> previous = new HashMap<>();
        for (IndustryAccount account : state.industryAccounts()) previous.put(account.facilityId(), account);
        Map<String, LaunchSettlement> launchSettlements = launchSettlementsByProvider(state.launchActivities());
        List<IndustryAccount> accounts = new ArrayList<>();
        for (IndustrialFacility facility : state.industrialFacilities()) {
            IndustryAccount old = previous.get(facility.id());
            IndustryAccount day = processFacility(facility, old,
                    poweredWorkers.getOrDefault(facility.id(), 0),
                    paidWages.getOrDefault(facility.id(), 0.0),
                    actualPaidWorkers.getOrDefault(facility.id(), 0), ledger, workEnergy);
            LaunchSettlement launch = launchSettlements.get(facility.id());
            if (launch != null) day = day.withPowerSale(launch.fees()).withPowerCost(launch.powerCosts());
            accounts.add(day);
        }
        ledger.payProductionGenerators();
        accounts = accounts.stream().map(ledger.cash::withDay).toList();
        return new TurnResult(List.copyOf(ledger.empires.values()), List.copyOf(ledger.corporations.values()),
                List.copyOf(ledger.hubs.values()), List.copyOf(ledger.marketAccounts.values()),
                List.copyOf(ledger.deposits.values()), List.copyOf(accounts),
                Map.copyOf(ledger.imperialReceipts), Map.copyOf(ledger.imperialExpenses),
                Map.copyOf(ledger.productionEnergy), Map.copyOf(ledger.productionPlantSales), state.businessLedger().withContracts(ledger.contracts));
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
                                             Map<String, ProductionWork.EnergyBudget> workEnergy) {
        Map<String, Double> stock = new HashMap<>(previous == null ? Map.of() : previous.unsoldStockKg());
        Map<String, Double> produced = new HashMap<>();
        Map<String, Double> sold = new HashMap<>();
        Map<String, Double> captured = new HashMap<>();
        ledger.ore.put(facility.id(), previous == null ? OreInventory.empty() : previous.oreInventory());
        var pending = releasePending(previous, facility, ledger, stock, produced);
        var refinery = previous == null ? RefineryState.empty() : previous.refineryState();
        var farming = previous == null ? FarmingState.empty() : previous.farmingState();
        var refining = RefineryProcess.plan(ledger.state.withCommercialHubs(List.copyOf(ledger.hubs.values())), facility, refinery);
        IndustryRecipeCatalog.Recipe recipe = refining == null ? DevelopedFactory.recipe(facility) : refining.recipe();
        if (recipe != null && recipe.farming() != null && recipe.farming().establishmentDays() > 0)
            farming = farming.beginEstablishment(recipe.applicationId(), ledger.state.turn());
        if (refining != null && !refining.outputAssaysPerBatch().lots().isEmpty())
            ledger.plannedOre.put(facility.id(), refining.outputAssaysPerBatch());
        Empire technologyOwner = ledger.technologyOwner(facility);
        if (technologyOwner == null) {
            return new IndustryAccount(facility.id(), stock, produced, sold,
                    0.0, wages, 0.0, 0.0, 0.0, 0.0).withPaidWorkers(actualPaidWorkers).withRefineryState(refinery).withFarmingState(farming)
                    .withOreInventory(ledger.ore.get(facility.id())).withPendingProduction(pending);
        }
        CommercialHub hub = ledger.hubOn(facility);
        recipe = IndustryRecipeCatalog.selectAvailableInputOption(recipe, hub);
        var assayed = AssayProcess.plan(recipe, hub);
        if (assayed != null) {
            recipe = assayed.recipe();
            ledger.plannedOre.put(facility.id(), assayed.outputsPerBatch());
        }
        double inputCosts = 0.0;
        double powerCosts = 0.0;
        boolean workBased = ProductionWork.definition(facility.applicationId()) != null;
        ProductionWork.Definition workDefinition = workBased
                ? ProductionWork.definition(ledger.state, facility) : null;
        if (recipe != null && hub != null && (workBased || poweredWorkers > 0 && facility.allocatedWorkers() > 0)
                && com.spaceconquest.engine.economy.BusinessOperatingPlan.allowed(ledger.state, facility)
                && IndustryRecipeCatalog.isUnlocked(ledger.state, facility, technologyOwner)
                && facility.tier() >= recipe.minTier()
                && FacilityManufacturingCapacity.canOperate(ledger.state, facility)
                && AssayProcess.accepts(recipe, hub)
                && ProcessInput.assaysSupported(recipe, facility.planetId(), ledger.depositIndex)) {
            double batches = Math.min(poweredWorkers, facility.allocatedWorkers())
                    * facility.getEffectiveThroughputMultiplier()
                    * ApplicationProduction.modifiersForFacility(ledger.state, facility).effectMultiplier()
                    * recipe.technologyMultiplier(technologyOwner) / recipe.workersPerBatch();
            ProductionWork.EnergyBudget budget = null;
            if (workBased) {
                // Compatibility processor entry points supply settled powered operators but no grid budget.
                int operators = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                        ? facility.allocatedWorkers() : actualPaidWorkers;
                var quote = ProductionWork.quote(ledger.state, facility, operators);
                budget = workEnergy == null
                        ? new ProductionWork.EnergyBudget(ProductionWork.quote(ledger.state, facility, poweredWorkers).energyKwh(), 0)
                        : workEnergy.getOrDefault(facility.id(), new ProductionWork.EnergyBudget(0, 0));
                batches = Math.min(quote.batchesPerDay(), budget.availableKwh()
                        / workDefinition.energyKwhPerBatch());
            }
            if (refining != null) batches = Math.min(batches, refining.maximumBatches());
            if (recipe.work() != null && recipe.work().residenceDays() > 0) batches = Math.min(batches,
                    Math.max(0, facility.productionEquipment().effectiveLines() - pending.stream().mapToDouble(PendingProduction::batches).sum()));
            if (recipe.farming() != null && farming.lastWorkedTurn() >= ledger.state.turn()) batches = 0;
            batches = affordableBatches(recipe, batches, facility, hub, ledger);
            batches = Math.min(batches, FactoryOutputStorage.maximumBatches(ledger.state, facility, recipe));
            if (workBased) batches = Math.min(batches, FactoryStaffing.replenishmentBatches(ledger.state, facility, recipe, hub));
            if (negligibleProduction(recipe, batches)) batches = 0;
            if (workBased && !IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) {
                var inputPlan = planMarketInputs(ledger.state, facility, recipe, batches, hub);
                double materials = inputPlan.batches() <= 0 ? 0 : inputPlan.costCredits() / inputPlan.batches();
                double energy = workDefinition.energyKwhPerBatch() * budget.pricePerKwh();
                if (materials + energy > 0) batches = Math.min(batches, ledger.ownerBalance(facility) / (materials + energy));
            }
            if (batches > 0.0) {
                if (workBased) {
                    double energy = batches * workDefinition.energyKwhPerBatch();
                    ledger.productionEnergy.merge(facility.planetId(), energy, Double::sum);
                    powerCosts = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()) ? 0 : energy * budget.pricePerKwh();
                    ledger.changeOwnerBalance(facility, -powerCosts);
                    ledger.productionCharges.merge(facility.planetId(), powerCosts, Double::sum);
                }
                inputCosts = buyInputs(recipe, batches, facility, hub, ledger);
                farming = deliverProduction(recipe, batches, facility, ledger, stock, produced, farming, pending);
                if (refining != null) refinery = refining.complete(batches, ledger.state.turn());
            }
        }
        if (recipe != null && recipe.farming() != null && farming.mature(ledger.state.turn(), recipe.farming())) {
            produce(recipe, farming.cultivatedBatches(), facility, ledger, stock, produced);
            farming = farming.harvested();
        }
        double sales = sellStock(facility, hub, recipe, stock, sold, captured, ledger);
        double maintenance = OperatingReservePolicy.maintenance(facility);
        maintenance = Math.min(maintenance, ledger.ownerBalance(facility));
        if (maintenance > 0.0) ledger.changeOwnerBalance(facility, -maintenance);
        return new IndustryAccount(facility.id(), stock, produced, sold, inputCosts,
                wages, sales, 0.0, 0.0, powerCosts).withMaintenanceCost(maintenance)
                .withPaidWorkers(actualPaidWorkers).withRefineryState(refinery).withFarmingState(farming)
                .withCapturedKg(captured)
                .withOreInventory(ledger.ore.getOrDefault(facility.id(), OreInventory.empty())).withPendingProduction(pending);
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

    private FarmingState deliverProduction(IndustryRecipeCatalog.Recipe recipe, double batches, IndustrialFacility facility,
            Ledger ledger, Map<String, Double> stock, Map<String, Double> produced, FarmingState farming,
            List<PendingProduction> pending) {
        if (recipe.work() != null && recipe.work().residenceDays() > 0) {
            var quantities = new HashMap<String, Double>();
            recipe.outputsKg().forEach((id, kg) -> quantities.put(id, kg * batches));
            pending.add(new PendingProduction(recipe.applicationId(), ledger.state.turn() + recipe.work().residenceDays(),
                    batches, quantities, outputInventory(recipe, batches, facility, ledger)));
        } else if (recipe.farming() == null) produce(recipe, batches, facility, ledger, stock, produced);
        else {
            farming = farming.cultivate(recipe.applicationId(), ledger.state.turn(), batches);
            if (farming.mature(ledger.state.turn(), recipe.farming())) {
                produce(recipe, farming.cultivatedBatches(), facility, ledger, stock, produced);
                farming = farming.harvested();
            }
        }
        return farming;
    }

    private double affordableBatches(IndustryRecipeCatalog.Recipe recipe, double requested,
                                      IndustrialFacility facility, CommercialHub hub, Ledger ledger) {
        double batches = Math.max(0.0, requested);
        batches = Math.min(batches, ProcessInput.maximumBatches(ledger.state, facility.planetId(),
                recipe.inputSources(), ledger.depositIndex, ledger.deposits));
        var plan = planMarketInputs(ledger.state, facility, recipe, batches, hub);
        batches = Math.min(batches, plan.batches());
        double costPerBatch = plan.batches() <= 0 ? 0 : plan.costCredits() / plan.batches();
        if (costPerBatch > 0.0 && !IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) {
            batches = Math.min(batches, ledger.ownerBalance(facility) / costPerBatch);
        }
        return Math.max(0.0, batches);
    }

    private boolean negligibleProduction(IndustryRecipeCatalog.Recipe recipe, double batches) {
        double outputKg = recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum() * batches;
        return !Double.isFinite(outputKg) || outputKg <= INVENTORY_EPSILON_KG;
    }

    private double buyInputs(IndustryRecipeCatalog.Recipe recipe, double batches,
                             IndustrialFacility facility, CommercialHub initialHub, Ledger ledger) {
        CommercialHub hub = ledger.hubs.get(initialHub.id());
        var plan = planMarketInputs(ledger.state, facility, recipe, batches, hub);
        if (plan.batches() + 1e-7 < batches) throw new IllegalStateException("Market inputs no longer cover the production plan");
        ledger.purchases.reconcileBuyerCredits(ledger.purchaseAccountId(facility),
                IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                        ? Double.MAX_VALUE : Math.max(0.0, ledger.ownerBalance(facility)));
        Map<String, Double> requestedByRequestId = new HashMap<>();
        double hubProceeds = 0.0;
        for (var purchase : plan.purchaseKg().entrySet()) {
            MarketOrder order = hub.activeOrders().get(purchase.getKey());
            double amount = purchase.getValue();
            var quote = com.spaceconquest.engine.market.MarketTariffPolicy.quote(ledger.state, hub,
                    facility.ownerEntityId(), order.pricePerKg(),
                    IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()));
            double buyerPrice = quote.totalPricePerKg();
            ledger.purchases.reconcileStock(hub.id(), purchase.getKey(), order.supplyKg());
            String requestId = facility.id() + ":industry:" + ledger.nextPurchaseRequestId++;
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
        double toleranceKg = Math.max(PURCHASE_SETTLEMENT_EPSILON_KG, Math.abs(requestedKg) * 1e-10);
        return purchasedKg + toleranceKg >= requestedKg;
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
                        (output.getValue() - tracked) * batches,
                        new OreAssay(material.composition(), material.hydrocarbonFamilyVolumePercent(),
                                material.distillationVolumePercentByBoilingPointC(), material.weightPerUnit() > 0
                                ? material.weightPerUnit() : null,
                                material.distillationElementMassPercentByBoilingPointC(),
                                material.distillationFamilyVolumePercentByBoilingPointC())));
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
        double gross = sellContractedStock(facility, initialHub, stock, sold, ledger);
        boolean hive = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType());
        for (String resource : stock.keySet().stream().sorted().toList()) {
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
            var inventory = ledger.ore.getOrDefault(facility.id(), OreInventory.empty());
            double price = com.spaceconquest.engine.market.OrePricing.bidPrice(hub, resource,
                    inventory.assay(resource, stock.get(resource))) * WHOLESALE_SHARE;
            double freeSpace = marketIntakeCapacityKg(ledger.state, hub, order);
            boolean surfaceWater = "purified_water".equals(resource)
                    && com.spaceconquest.engine.market.MarketStoragePolicy.surfaceWaterOnDemand(
                    ledger.state, hub.entityId());
            double wantedKg = surfaceWater ? Math.max(0.0, order.demandKg() - order.supplyKg())
                    : hive || orbitalGasCapture ? freeSpace
                    : Math.max(0.0, FactoryStaffing.replenishmentTargetKg(hub, recipe, resource) - order.supplyKg());
            double amount = Math.min(availableKg, Math.min(freeSpace, wantedKg));
            double cashAllowance = Double.MAX_VALUE;
            if (!hive && !orbitalGasCapture && price > 0) {
                cashAllowance = ledger.hubPurchaseCashCredits(hub.id(), resource);
                double certifiedCredit = ledger.hubPurchaseCreditCredits(hub.id(), resource, price);
                amount = Math.min(amount, (cashAllowance + certifiedCredit) / price);
            }
            if (amount <= 0.0) continue;
            var transferred = inventory.take(resource, amount, stock.get(resource));
            double soldAmount = amount;
            double payment = amount * price;
            if (!hive && orbitalGasCapture) {
                double wantedByBuyers = order == null ? 0.0
                        : Math.max(0.0, order.demandKg() * MarketStockpilePolicy.refillHorizonDays() - order.supplyKg());
                soldAmount = Math.min(amount, wantedByBuyers);
                if (price > 0) soldAmount = Math.min(soldAmount,
                        ledger.hubPurchaseCashCredits(hub.id(), resource) / price);
                payment = soldAmount * price;
                captured.merge(resource, amount - soldAmount, Double::sum);
            }
            if (!hive) {
                double cashPayment = orbitalGasCapture ? payment : Math.min(payment, cashAllowance);
                ledger.recordHubPurchase(hub.id(), resource, cashPayment);
                ledger.payHubSupplier(hub.id(), cashPayment, payment - cashPayment);
                ledger.changeOwnerBalance(facility, payment);
            }
            ledger.replaceOrder(hub, resource, (order == null ? 0.0 : order.supplyKg()) + amount,
                    hub.currentStoredWeightKg() + amount);
            ledger.addOre(hub.id(), resource, transferred);
            ledger.ore.put(facility.id(), inventory.remove(resource, amount, stock.get(resource)));
            ledger.recordGasCapture(facility, resource, amount);
            stock.put(resource, Math.max(0.0, stock.get(resource) - amount));
            if (soldAmount > 0) sold.merge(resource, soldAmount, Double::sum);
            if (!hive) gross += payment;
        }
        stock.entrySet().removeIf(entry -> entry.getValue() <= INVENTORY_EPSILON_KG);
        return gross;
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
        for (int index = 0; index < ledger.contracts.size(); index++) {
            var contract = ledger.contracts.get(index);
            if (!contract.openAt(ledger.state.turn()) || !contract.facilityId().equals(facility.id())
                    || !contract.supplierOwnerId().equals(facility.ownerEntityId()) || !contract.hubId().equals(initialHub.id())) continue;
            var hub = ledger.hubs.get(initialHub.id());
            double captureable = ledger.gasCaptureAvailableKg(facility, contract.materialId(),
                    stock.getOrDefault(contract.materialId(), 0.0));
            double quantity = Math.min(contract.remainingKg(), Math.min(captureable,
                    com.spaceconquest.engine.market.MarketStoragePolicy.availableKg(ledger.state, hub)));
            if (quantity <= 0) continue;
            double payment = quantity * contract.pricePerKg();
            var inventory = ledger.ore.getOrDefault(facility.id(), OreInventory.empty());
            var transferred = inventory.take(contract.materialId(), quantity, stock.get(contract.materialId()));
            ledger.changeOwnerBalance(facility, payment);
            var order = hub.activeOrders().get(contract.materialId());
            ledger.replaceOrder(hub, contract.materialId(), (order == null ? 0 : order.supplyKg()) + quantity, hub.currentStoredWeightKg() + quantity);
            ledger.addOre(hub.id(), contract.materialId(), transferred);
            ledger.ore.put(facility.id(), inventory.remove(contract.materialId(), quantity, stock.get(contract.materialId())));
            ledger.recordGasCapture(facility, contract.materialId(), quantity);
            stock.put(contract.materialId(), Math.max(0, stock.get(contract.materialId()) - quantity));
            sold.merge(contract.materialId(), quantity, Double::sum);
            var delivered = contract.delivered(quantity);
            if (com.spaceconquest.engine.market.SupplyContract.FULFILLED.equals(delivered.status()))
                ledger.changeHubCash(hub.id(), Math.max(0, contract.escrowCredits() - payment));
            ledger.contracts.set(index, delivered);
            receipts += payment;
        }
        return receipts;
    }

    private static final class Ledger {
        private final GameState state;
        private final List<com.spaceconquest.engine.market.SupplyContract> contracts;
        private final Map<String, Empire> empires = new LinkedHashMap<>();
        private final Map<String, Corporation> corporations = new LinkedHashMap<>();
        private final Map<String, CommercialHub> hubs = new LinkedHashMap<>();
        private final Map<String, MarketAccount> marketAccounts = new LinkedHashMap<>();
        private final Map<String, Double> openingHubFunds = new HashMap<>();
        private final Map<String, Double> incomingHubFunds = new HashMap<>();
        private final Map<String, Map<String, Double>> hubPurchaseWeights = new HashMap<>();
        private final Map<String, Double> hubPurchaseWeightTotals = new HashMap<>();
        private final Map<String, Map<String, Double>> hubPurchasesByMaterial = new HashMap<>();
        private final Map<String, GeologicalDeposit> deposits = new LinkedHashMap<>();
        private final ProcessInput.DepositIndex depositIndex;
        private final Map<String, OreInventory> ore = new HashMap<>();
        private final Map<String, OreInventory> plannedOre = new HashMap<>();
        private final IndustryOperatingLedger cash;
        private final MarketPurchaseQueue purchases;
        private long nextPurchaseRequestId;
        private final Map<String, Double> imperialReceipts = new HashMap<>();
        private final Map<String, Double> imperialExpenses = new HashMap<>();
        private final Map<String, Double> productionEnergy = new HashMap<>();
        private final Map<String, Double> productionCharges = new HashMap<>();
        private final Map<String, Double> productionPlantSales = new HashMap<>();
        private final Map<String, Double> remainingIndustrialGasCaptureKg = new HashMap<>();
        private final Map<String, OrbitalStation> stationsById = new HashMap<>();
        private final Map<String, List<IndustrialFacility>> generatorsByBody = new HashMap<>();
        private final Map<String, Double> generatedKwhByGenerator = new HashMap<>();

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
            contracts = new ArrayList<>(state.businessLedger().contracts());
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
                    double targetKg = order.demandKg() * MarketStockpilePolicy.refillHorizonDays();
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

        private Empire technologyOwner(IndustrialFacility facility) {
            if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())
                    || IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) {
                return empires.get(facility.ownerEntityId());
            }
            Corporation owner = corporations.get(facility.ownerEntityId());
            return owner == null ? null : empires.get(owner.empireId());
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
                    owner.ownedShipIds(), owner.claimedVeinIds()));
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
            return MarketCreditPolicy.availableSupplierCredit(hub, account, materialId, wholesalePrice);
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
            marketAccounts.put(hubId, account.adjustCash(delta));
        }

        private void payHubSupplier(String hubId, double cashCredits, double financedCredits) {
            MarketAccount account = marketAccounts.getOrDefault(hubId, new MarketAccount(hubId, 0.0));
            marketAccounts.put(hubId, account.spendCash(cashCredits).borrowForDemand(financedCredits));
        }

        private void creditTariff(String governmentId, double amount) {
            Empire government = empires.get(governmentId);
            if (government == null || amount <= 0.0) return;
            empires.put(governmentId, new Empire(government.id(), government.name(),
                    government.raceId(), government.societyStructure(),
                    government.treasuryCredits() + amount, government.corporateTaxRate(),
                    government.controlledSystemIds(), government.ministries(),
                    government.systemGovernorAssignments(), government.unlockedTechIds(),
                    government.activeShipDesignIds()));
        }

        private void replaceOrder(CommercialHub hub, String resource, double quantity, double storedWeight) {
            MarketOrder prior = hub.activeOrders().get(resource);
            var updated = new MarketOrder(resource, Math.max(0.0, quantity),
                    prior == null ? 0.0 : prior.demandKg(), prior == null ? 2.0 : prior.pricePerKg(),
                    prior == null ? 0.0 : prior.shortcomingScore(),
                    prior == null ? null : prior.withSupply(Math.max(0.0, quantity)).oreInventory());
            hubs.put(hub.id(), hub.withMaterialInventory(state.turn(), Math.max(0.0, storedWeight), resource, updated));
            purchases.reconcileStock(hub.id(), resource, Math.max(0.0, quantity));
        }

        private void addOre(String hubId, String resource, OreInventory incoming) {
            var hub = hubs.get(hubId);
            var order = com.spaceconquest.engine.market.OrePricing.withIncoming(hub.activeOrders().get(resource), incoming, hub);
            hubs.put(hubId, hub.withMaterialInventory(state.turn(), hub.currentStoredWeightKg(), resource, order));
            purchases.reconcileStock(hubId, resource, order.supplyKg());
        }
    }
}
