package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.FactoryServicePurchasePolicy;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.ServiceCategoryPolicy;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.FacilitySupplyPricing;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;

/** One-time scenario endowments; normal ticks never replenish these assets or inventories. */
public final class OpeningIndustrySeeder {
    private OpeningIndustrySeeder() {}

    public static GameState apply(GameState state, GameStartScenario scenario) {
        GameState current = state;
        for (var definition : OpeningIndustryDefinition.load()) {
            if (definition.scenario() != scenario) continue;
            var owner = current.empires().stream().filter(e -> e.id().equals(definition.empireId())).findFirst().orElse(null);
            if (owner == null) continue;
            var body = current.solarSystems().stream().filter(s -> owner.controlledSystemIds().contains(s.id()))
                    .flatMap(s -> s.planets().stream()).filter(p -> !p.populations().isEmpty())
                    .max(Comparator.comparingLong(p -> p.populations().stream().mapToLong(Population::totalCount).sum())).orElseThrow();
            String prefix = "opening:" + owner.id() + ":" + body.id() + ":";
            if (current.industrialFacilities().stream().anyMatch(f -> f.id().startsWith(prefix))) continue;
            current = seed(current, owner, body, definition);
        }
        return current;
    }

    private static GameState seed(GameState state, Empire owner, Planet body, OpeningIndustryDefinition definition) {
        var owners = new HashSet<String>(); owners.add(owner.id());
        state.corporations().stream().filter(c -> owner.id().equals(c.empireId())).forEach(c -> owners.add(c.id()));
        var removed = new HashSet<String>();
        state.industrialFacilities().stream().filter(f -> f.planetId().equals(body.id()) && owners.contains(f.ownerEntityId())
                && definition.replacesExistingFacility(f.applicationId())).forEach(f -> removed.add(f.id()));
        var facilities = new ArrayList<>(state.industrialFacilities().stream().filter(f -> !removed.contains(f.id())).toList());
        var plan = new OpeningIndustryPlan(definition, state, owner, body);
        plan.balancePower();
        var additions = plan.facilities();
        for (var facility : additions) {
            var generation = DevelopmentKnowledge.definition(facility.applicationId()).generation(1);
            if (generation.recipe() != null && (!generation.recipe().infrastructure().permitsSite(state, body.id())
                    || !ProcessInput.environmentAvailable(state, body.id(), generation.recipe().inputSources())))
                throw new IllegalArgumentException("Opening process environment unavailable: " + facility.applicationId());
        }
        facilities.addAll(additions);
        var corporations = state.corporations().stream().map(c -> {
            var retained = c.ownedFacilityIds().stream().filter(id -> !removed.contains(id));
            var added = additions.stream().filter(facility -> c.id().equals(facility.ownerEntityId()))
                    .map(IndustrialFacility::id);
            var owned = java.util.stream.Stream.concat(retained, added).distinct().toList();
            return new Corporation(c.id(), c.name(), c.empireId(), c.headquartersEntityId(),
                    c.marketOrientation(), c.liquidCapitalReserves(), owned, c.ownedShipIds(),
                    c.claimedVeinIds(), c.controlledSystemIds());
        }).toList();
        var hub = state.commercialHubs().stream().filter(h -> h.entityId().equals(body.id())).findFirst().orElseThrow();
        var orders = new HashMap<>(hub.activeOrders());
        plan.dailyInputs.forEach((material, kg) -> {
            var old = orders.get(material);
            int days = plan.residentSources.containsKey(material) ? 0 : Math.max(
                    definition.externalReserveDays().getOrDefault(material, definition.inputReserveDays()),
                    inputReserveDays(state, additions, material, definition.inputReserveDays()));
            double reserveKg = definition.coproductMaterials().contains(material)
                    ? plan.plannedOutputKgPerDay(material) * days : kg * days;
            double supplyKg = (old == null ? 0 : old.supplyKg()) + reserveKg;
            orders.put(material, new MarketOrder(material, supplyKg,
                    (old == null ? 0 : old.demandKg()) + kg,
                    old == null ? MarketProcessor.basePricePerKg(material) : old.pricePerKg(), 0,
                    old == null ? null : old.withSupply(supplyKg).oreInventory()));
        });
        // Give downstream plants their replacement orders before upstream input demand is quoted.
        // The final market refresh recomputes use, so these quantities are never added twice.
        var openingUse = new TreeMap<>(plan.residentOutputDemandKgPerDay);
        plan.dailyMaintenance.forEach((material, kg) -> openingUse.merge(material,
                kg + plan.dailyInputs.getOrDefault(material, 0.0), Math::max));
        openingUse.forEach((material, kg) -> {
            var old = orders.get(material);
            orders.put(material, new MarketOrder(material, old == null ? 0 : old.supplyKg(),
                    Math.max(old == null ? 0 : old.demandKg(), kg),
                    old == null ? MarketProcessor.basePricePerKg(material) : old.pricePerKg(),
                    old == null ? 0 : old.shortcomingScore(), old == null ? null : old.oreInventory()));
        });
        var bufferHub = new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                hub.storageCapacityKg(), hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), orders,
                hub.stockTargets(), hub.stockHistory(), hub.reservedTradeFuel(), hub.transactionProfitMarginRate());
        var initialInputs = reserveOpeningInputBuffers(state, additions, plan, bufferHub);
        orders.clear();
        orders.putAll(initialInputs.remainingHubOrders());
        double stored = orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum();
        var updatedHub = new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                Math.max(hub.storageCapacityKg(), stored * 1.5), stored, hub.logisticsRangeUnits(), orders,
                hub.stockTargets(), hub.stockHistory(), hub.reservedTradeFuel(), hub.transactionProfitMarginRate());
        var builder = state.toBuilder().industrialFacilities(facilities).corporations(corporations)
                .commercialHubs(state.commercialHubs().stream().map(h -> h.id().equals(hub.id()) ? updatedHub : h).toList())
                .geologicalDeposits(deposits(state, plan));
        var prepared = builder.build();
        var known = StartingApplicationKnowledge.forAssets(owner, facilities, corporations);
        prepared = prepared.withEmpires(state.empires().stream().map(e -> e.id().equals(owner.id()) ? known : e).toList());
        return fund(prepared, plan, additions, hub.id(), removed, initialInputs.stockByFacility());
    }

    private record OpeningInputBuffers(Map<String, Map<String, Double>> stockByFacility,
                                       Map<String, MarketOrder> remainingHubOrders) { }

    private static OpeningInputBuffers reserveOpeningInputBuffers(GameState state,
            List<IndustrialFacility> additions, OpeningIndustryPlan plan, CommercialHub hub) {
        var stocks = new HashMap<String, Map<String, Double>>();
        var orders = new HashMap<>(hub.activeOrders());
        for (var facility : additions) {
            var recipe = IndustryRecipeCatalog.forFacility(state, facility);
            if (recipe == null || recipe.inputsKg().isEmpty()) continue;
            double dailyBatches = plan.plannedBatchesPerDay.getOrDefault(facility.applicationId(),
                    plan.baseBatches(facility.applicationId()) * plan.units.get(facility.applicationId()));
            double bufferBatches = IndustryMarketProcessor.inputBufferBatches(
                    facility.applicationId(), dailyBatches);
            var availableHub = new CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                    hub.storageCapacityKg(), hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), orders,
                    hub.stockTargets(), hub.stockHistory(), hub.reservedTradeFuel(), hub.transactionProfitMarginRate());
            var available = MaterialGradePolicy.marketStock(state, facility, availableHub);
            var reservation = MaterialGradePolicy.planMarketInputs(recipe.inputsKg(), bufferBatches,
                    available, MaterialGradePolicy.materialCatalog());
            if (!reservation.purchaseKg().isEmpty()) {
                stocks.put(facility.id(), reservation.purchaseKg());
                reservation.purchaseKg().forEach((material, kg) -> {
                    var old = orders.get(material);
                    if (old != null) orders.put(material, old.withSupply(Math.max(0.0, old.supplyKg() - kg)));
                });
            }
        }
        return new OpeningInputBuffers(Map.copyOf(stocks), Map.copyOf(orders));
    }

    private static int inputReserveDays(GameState state, List<IndustrialFacility> facilities,
                                        String material, int scenarioMinimumDays) {
        int days = Math.max(scenarioMinimumDays, (int) Math.ceil(IndustryInputBufferPolicy.defaultBufferDays()));
        for (var facility : facilities) {
            var recipe = IndustryRecipeCatalog.forFacility(state, facility);
            if (recipe != null && (recipe.inputsKg().containsKey(material)
                    || recipe.inputOptions().stream().anyMatch(option -> option.materialsKg().containsKey(material))))
                days = Math.max(days, (int) Math.ceil(IndustryInputBufferPolicy.bufferDays(facility.applicationId())));
        }
        return days;
    }

    private static List<GeologicalDeposit> deposits(GameState state, OpeningIndustryPlan plan) {
        var result = new ArrayList<>(state.geologicalDeposits());
        for (String app : plan.units.keySet()) {
            var recipe = DevelopmentKnowledge.definition(app).generation(1).recipe();
            if (recipe == null) continue;
            for (var input : recipe.inputSources()) if (input.source() == ProcessInput.Source.DEPOSIT) {
                boolean geologyOwnsReserve = plan.definition.geologyOwnedDepositMaterials().contains(input.materialId())
                        && result.stream().anyMatch(deposit -> deposit.planetId().equals(plan.body.id())
                                && deposit.materialId().equals(input.materialId()) && deposit.isDiscovered()
                                && deposit.remainingVolumeKg() > 0);
                if (geologyOwnsReserve) continue;
                double kg = input.kgPerBatch() * plan.baseBatches(app) * plan.units.get(app) * plan.definition.depositReserveDays();
                String id = "opening:" + plan.owner.id() + ":" + plan.body.id() + ":" + input.materialId();
                if (result.stream().anyMatch(d -> d.id().equals(id))) throw new IllegalArgumentException("Duplicate opening deposit: " + id);
                result.add(new GeologicalDeposit(id, plan.body.id(), input.materialId(), kg, kg, 1, true, plan.owner.id(),
                        com.spaceconquest.engine.industry.OreAssay.standard(input.materialId())));
            }
        }
        return result;
    }

    private static GameState fund(GameState state, OpeningIndustryPlan plan, List<IndustrialFacility> additions,
                                  String hubId, Set<String> removed,
                                  Map<String, Map<String, Double>> initialInputs) {
        var owner = state.empires().stream().filter(e -> e.id().equals(plan.owner.id())).findFirst().orElseThrow();
        var requested = new TreeMap<String, Double>();
        for (var facility : additions) {
            var generation = DevelopmentKnowledge.definition(facility.applicationId()).generation(1);
            double daily = com.spaceconquest.engine.industry.FacilityPayroll.dailyCostCredits(facility,
                    facility.allocatedWorkers());
            if (generation.recipe() != null) {
                double batches = plan.plannedBatchesPerDay.getOrDefault(facility.applicationId(),
                        plan.baseBatches(facility.applicationId()) * plan.units.get(facility.applicationId()));
                daily += generation.recipe().inputsKg().entrySet().stream().mapToDouble(e -> e.getValue() * batches * MarketProcessor.basePricePerKg(e.getKey())).sum();
                daily += generation.recipe().work().energyKwhPerBatch() * batches
                        * com.spaceconquest.engine.industry.ElectricityPricingPolicy.current()
                        .openingReserveEstimateCreditsPerKwh();
            } else if (generation.powerPlant().fuelMaterialId() != null)
                daily += generation.powerPlant().fuelKgPerTierDay() * plan.units.get(facility.applicationId())
                        * MarketProcessor.basePricePerKg(generation.powerPlant().fuelMaterialId());
            daily += recurringFactoryServiceCost(facility);
            daily += recurringMaintenanceCost(state, facility, hubId);
            var policy = OperatingReservePolicy.forFacilityApplication(facility.applicationId());
            double days = policy != null && (policy.infrastructureFundingShare() > 0 || policy.automaticFunding())
                    ? Math.max(plan.definition.operatingReserveDays(), policy.targetDays()) : plan.definition.operatingReserveDays();
            Map<String, Double> inputs = initialInputs.getOrDefault(facility.id(), Map.of());
            double bufferedInputCost = openingInputCost(state, hubId, facility.id(), inputs);
            // The initial stock buffer is inventory, not spendable working capital.
            // Keep the full operating runway in cash as well so replenishment purchases
            // do not consume the only payroll and power reserve immediately after start.
            requested.put(facility.id(), bufferedInputCost + daily * days);
        }
        double market = plan.dailyInputs.entrySet().stream().mapToDouble(e -> e.getValue() * MarketProcessor.basePricePerKg(e.getKey()))
                .sum() * plan.definition.operatingReserveDays();
        double total = market + requested.values().stream().mapToDouble(Double::doubleValue).sum();
        double available = owner.treasuryCredits() * (1 - plan.definition.treasuryReserveFraction());
        double empireFunding = Math.min(total, Math.max(0, available));
        double empireFundingShare = total <= 0 ? 0 : empireFunding / total;
        var accounts = new ArrayList<>(state.industryAccounts().stream().filter(a -> !removed.contains(a.facilityId())).toList());
        var corporations = new HashMap<String, Corporation>();
        state.corporations().forEach(corporation -> corporations.put(corporation.id(), corporation));
        var financialLedger = state.financialDebtLedger();
        var markets = new ArrayList<>(state.marketAccounts());
        var marketAccount = markets.stream().filter(a -> a.hubId().equals(hubId)).findFirst().orElse(null);
        if (marketAccount != null) markets.remove(marketAccount);
        if (marketAccount == null) marketAccount = new MarketAccount(hubId, 0.0);
        for (var entry : requested.entrySet()) {
            String id = entry.getKey();
            double cash = entry.getValue();
            var facility = additions.stream().filter(value -> value.id().equals(id)).findFirst().orElseThrow();
            var policy = OperatingReservePolicy.forFacilityApplication(facility.applicationId());
            Map<String, Double> inputs = initialInputs.getOrDefault(id, Map.of());
            double inputCost = openingInputCost(state, hubId, id, inputs);
            if (inputCost > cash + 1e-6)
                throw new IllegalArgumentException("Opening input buffer exceeds facility operating capital: " + id);
            var account = IndustryAccount.empty(id).withInputRestock(inputs, inputCost)
                    .withPublicSubsidy(policy != null && policy.infrastructureFundingShare() > 0);
            double operatingCapital = cash - inputCost;
            int openingPaidWorkers = openingPaidWorkers(facility, operatingCapital);
            double openingWages = com.spaceconquest.engine.industry.FacilityPayroll.dailyCostCredits(facility,
                    openingPaidWorkers);
            boolean privateFacility = IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType());
            account = account.withOperatingCash(privateFacility ? 0.0 : operatingCapital)
                    .withDailyPayroll(openingPaidWorkers, openingWages);
            if (privateFacility) {
                Corporation corporation = corporations.get(facility.ownerEntityId());
                if (corporation == null) throw new IllegalArgumentException(
                        "Private opening facility has no corporation owner: " + id);
                corporations.put(corporation.id(), withCash(corporation,
                        corporation.liquidCapitalReserves() + operatingCapital));
                financialLedger = recordPrivateOpeningFunding(financialLedger, owner.id(), corporation.id(),
                        hubId, id, operatingCapital, inputCost, empireFundingShare, state.turn());
            } else {
                financialLedger = recordOpeningFunding(financialLedger, owner.id(), id, cash,
                        empireFundingShare, state.turn());
                if (inputCost > 0) financialLedger = financialLedger.recordCashTransfer("INDUSTRY_ACCOUNT", id,
                        "CASH", "MARKET_HUB", hubId, "CASH", inputCost, state.turn(),
                        "OPENING_INDUSTRY_INPUT_BUFFER", id);
            }
            accounts.add(account);
            if (inputCost > 0) marketAccount = marketAccount.receive(inputCost);
        }
        MarketAccount fundedMarket = marketAccount.receive(market);
        markets.add(fundedMarket.withCashAndTarget(fundedMarket.unsettledSalesCredits(),
                fundedMarket.unsettledSalesCredits()));
        var funded = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), owner.treasuryCredits() - empireFunding,
                owner.corporateTaxRate(), owner.controlledSystemIds(), owner.ministries(), owner.systemGovernorAssignments(), owner.unlockedTechIds(), owner.activeShipDesignIds(), owner.corporateInterestExpenseDeductibility());
        if (market * empireFundingShare > 0.0) financialLedger = financialLedger.recordCashTransfer("EMPIRE", owner.id(), "CASH",
                "MARKET_HUB", hubId, "CASH", market * empireFundingShare, state.turn(), "OPENING_INDUSTRY_MARKET_CAPITAL", hubId);
        if (market > 0.0 && empireFundingShare < 1.0) financialLedger = financialLedger.recordCashTransfer(
                "SCENARIO_ENDOWMENT", plan.body.id(), "OPENING_CAPITAL", "MARKET_HUB", hubId,
                "CASH", market * (1.0 - empireFundingShare), state.turn(), "OPENING_INDUSTRY_MARKET_CAPITAL", hubId);
        return state.toBuilder().industryAccounts(accounts).marketAccounts(markets)
                .corporations(state.corporations().stream().map(corporation -> corporations.get(corporation.id())).toList())
                .empires(state.empires().stream().map(e -> e.id().equals(owner.id()) ? funded : e).toList())
                .financialDebtLedger(financialLedger).build();
    }

    private static double recurringFactoryServiceCost(IndustrialFacility facility) {
        return FactoryServicePurchasePolicy.baselineCostCredits(ServiceCategoryPolicy.load(),
                facility.applicationId(), facility.allocatedWorkers());
    }

    private static double recurringMaintenanceCost(GameState state, IndustrialFacility facility, String hubId) {
        var hub = state.commercialHubs().stream().filter(value -> value.id().equals(hubId))
                .findFirst().orElse(null);
        return FacilitySupplyPricing.declaredMaintenance(facility)
                + FacilityMaintenancePolicy.dailyMaterialCostCredits(state, facility, hub);
    }

    private static Corporation withCash(Corporation corporation, double cash) {
        return new Corporation(corporation.id(), corporation.name(), corporation.empireId(),
                corporation.headquartersEntityId(), corporation.marketOrientation(), cash,
                corporation.ownedFacilityIds(), corporation.ownedShipIds(), corporation.claimedVeinIds(),
                corporation.controlledSystemIds());
    }

    private static com.spaceconquest.engine.economy.FinancialDebtLedger recordPrivateOpeningFunding(
            com.spaceconquest.engine.economy.FinancialDebtLedger ledger, String empireId, String corporationId,
            String hubId, String facilityId, double operatingCapital, double inputCost,
            double empireShare, long turn) {
        ledger = recordPrivateDestination(ledger, "CORPORATION", corporationId, "CASH", empireId,
                facilityId, operatingCapital, empireShare, turn, "OPENING_PRIVATE_FACILITY_OPERATING_CAPITAL");
        return recordPrivateDestination(ledger, "MARKET_HUB", hubId, "CASH", empireId,
                facilityId, inputCost, empireShare, turn, "OPENING_PRIVATE_FACILITY_INPUT_BUFFER");
    }

    private static com.spaceconquest.engine.economy.FinancialDebtLedger recordPrivateDestination(
            com.spaceconquest.engine.economy.FinancialDebtLedger ledger, String destinationType,
            String destinationId, String destinationClass, String empireId, String facilityId,
            double amount, double empireShare, long turn, String reason) {
        if (amount <= 0) return ledger;
        double fromEmpire = amount * empireShare;
        double fromEndowment = amount - fromEmpire;
        if (fromEmpire > 0) ledger = ledger.recordCashTransfer("EMPIRE", empireId, "CASH",
                destinationType, destinationId, destinationClass, fromEmpire, turn, reason, facilityId);
        if (fromEndowment > 0) ledger = ledger.recordCashTransfer("SCENARIO_ENDOWMENT", facilityId,
                "OPENING_CAPITAL", destinationType, destinationId, destinationClass, fromEndowment,
                turn, reason, facilityId);
        return ledger;
    }

    private static com.spaceconquest.engine.economy.FinancialDebtLedger recordOpeningFunding(
            com.spaceconquest.engine.economy.FinancialDebtLedger ledger, String empireId,
            String facilityId, double credits, double empireShare, long turn) {
        double empireCredits = credits * empireShare;
        double scenarioCredits = credits - empireCredits;
        if (empireCredits > 0) ledger = ledger.recordCashTransfer("EMPIRE", empireId, "CASH",
                "INDUSTRY_ACCOUNT", facilityId, "OPERATING_CASH", empireCredits, turn,
                "OPENING_INDUSTRY_OPERATING_CAPITAL", facilityId);
        if (scenarioCredits > 0) ledger = ledger.recordCashTransfer("SCENARIO_ENDOWMENT", facilityId,
                "OPENING_CAPITAL", "INDUSTRY_ACCOUNT", facilityId, "OPERATING_CASH", scenarioCredits,
                turn, "OPENING_INDUSTRY_OPERATING_CAPITAL", facilityId);
        return ledger;
    }

    private static int openingPaidWorkers(IndustrialFacility facility, double operatingCapital) {
        return com.spaceconquest.engine.industry.FacilityPayroll.affordableWorkers(facility, operatingCapital);
    }

    private static double openingInputCost(GameState state, String hubId, String facilityId,
                                           Map<String, Double> inputs) {
        if (inputs.isEmpty()) return 0.0;
        var facility = state.industrialFacilities().stream().filter(value -> value.id().equals(facilityId))
                .findFirst().orElseThrow();
        var hub = state.commercialHubs().stream().filter(value -> value.id().equals(hubId)).findFirst().orElseThrow();
        return inputs.entrySet().stream().mapToDouble(entry -> {
            var order = hub.activeOrders().get(entry.getKey());
            if (order == null) throw new IllegalArgumentException("Missing opening input order: " + entry.getKey());
            return entry.getValue() * com.spaceconquest.engine.market.MarketTariffPolicy.quote(state, hub,
                    facility.ownerEntityId(), order.pricePerKg(), IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()))
                    .totalPricePerKg();
        }).sum();
    }
}
