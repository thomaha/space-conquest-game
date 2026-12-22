package com.spaceconquest.engine.market;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.FactoryServicePurchasePolicy;
import com.spaceconquest.engine.economy.ServiceCategoryPolicy;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.ApplicationProduction;
import java.util.*;

/** Prices actual installed application-defined capacity without selling imaginary coproducts. */
public final class FacilitySupplyPricing {
    private enum QuotePurpose { EXECUTABLE, PRICE_SIGNAL }
    private record LocalSupply(Map<String, Double> committedDemandKgPerDay,
                               Map<String, Double> contractedKgByMaterial,
                               IndustryAccount account) {}
    record QuoteIndexes(Map<String, Empire> empiresById, Map<String, String> empireByOwnerId,
                        Map<String, Double> taxRatesByOwner, Map<String, Double> cashByFacility,
                        Map<String, IndustryAccount> accountsByFacility,
                        Map<String, List<SupplyContract>> openContractsByFacility,
                        Map<String, Double> freightRateByBody) {}

    private FacilitySupplyPricing() {}
    public static List<SupplyOffer> offers(GameState state, CommercialHub hub, double electricityPrice) {
        return offers(state, hub, electricityPrice, GridSupplyPricing.forecast(state).productionEnergyKwh());
    }
    public static List<SupplyOffer> offers(GameState state, CommercialHub hub, double electricityPrice, Map<String, Double> energyBudgets) {
        return offers(state, hub, electricityPrice, energyBudgets, null);
    }
    public static List<SupplyOffer> offers(GameState state, CommercialHub hub, double electricityPrice,
                                           Map<String, Double> energyBudgets, String onlyFacilityId) {
        return offers(state, hub, electricityPrice, energyBudgets, onlyFacilityId, null);
    }
    public static List<SupplyOffer> offers(GameState state, CommercialHub hub, double electricityPrice,
                                           Map<String, Double> energyBudgets, String onlyFacilityId, String requestedMaterial) {
        return offers(state, hub, electricityPrice, energyBudgets, onlyFacilityId, requestedMaterial,
                quoteIndexes(state));
    }

    /** Quotes one facility with a temporary staffing ceiling while retaining its installed cost basis. */
    public static List<SupplyOffer> offersAtWorkerLimit(GameState state, CommercialHub hub,
            double electricityPrice, Map<String, Double> energyBudgets, String facilityId, int workerLimit) {
        if (workerLimit < 0) throw new IllegalArgumentException("Worker limit must be nonnegative");
        var assigned = state.industrialFacilities().stream()
                .filter(facility -> facility.id().equals(facilityId)).findFirst().orElse(null);
        if (assigned == null || workerLimit >= assigned.allocatedWorkers())
            return offers(state, hub, electricityPrice, energyBudgets, facilityId);
        var facilities = state.industrialFacilities().stream()
                .filter(facility -> facility.id().equals(facilityId)
                        && hub.id().equals(state.facilityMarketHubIds().get(facility.id()))
                        && hub.entityId().equals(facility.planetId())).toList();
        return quote(state, hub, electricityPrice, energyBudgets, facilities, null,
                quoteIndexes(state), QuotePurpose.EXECUTABLE, Map.of(facilityId, workerLimit));
    }

    static List<SupplyOffer> offers(GameState state, CommercialHub hub, double electricityPrice,
                                    Map<String, Double> energyBudgets, String onlyFacilityId,
                                    String requestedMaterial, QuoteIndexes indexes) {
        var assignedFacilities = state.industrialFacilities().stream()
                .filter(f -> onlyFacilityId == null || onlyFacilityId.equals(f.id()))
                .filter(f -> hub.id().equals(state.facilityMarketHubIds().get(f.id()))
                        && hub.entityId().equals(f.planetId()) && f.tier() > 0 && !f.isUndergoingExpansion()
                        && !IndustrialFacility.HIVE_GRID.equals(f.ownershipType())).toList();
        return offers(state, hub, electricityPrice, energyBudgets, assignedFacilities, requestedMaterial, indexes);
    }

    static List<SupplyOffer> offers(GameState state, CommercialHub hub, double electricityPrice,
                                    Map<String, Double> energyBudgets, List<IndustrialFacility> hubFacilities,
                                    String requestedMaterial) {
        return offers(state, hub, electricityPrice, energyBudgets, hubFacilities, requestedMaterial,
                quoteIndexes(state));
    }

    static QuoteIndexes quoteIndexes(GameState state) {
        Map<String, Empire> empiresById = new HashMap<>();
        state.empires().forEach(empire -> empiresById.putIfAbsent(empire.id(), empire));
        Map<String, String> empireByOwnerId = new HashMap<>();
        empiresById.keySet().forEach(empireId -> empireByOwnerId.put(empireId, empireId));
        state.corporations().forEach(corporation -> empireByOwnerId.putIfAbsent(
                corporation.id(), corporation.empireId()));
        Map<String, IndustryAccount> accountsByFacility = new HashMap<>();
        state.industryAccounts().forEach(account -> accountsByFacility.putIfAbsent(account.facilityId(), account));
        Map<String, List<SupplyContract>> openContractsByFacility = new HashMap<>();
        for (SupplyContract contract : state.businessLedger().contracts())
            if (contract.openAt(state.turn())) openContractsByFacility
                    .computeIfAbsent(contract.facilityId(), ignored -> new ArrayList<>()).add(contract);
        return new QuoteIndexes(Map.copyOf(empiresById), Map.copyOf(empireByOwnerId),
                SupplyPricingPolicy.taxRatesByOwner(state), cashByFacility(state),
                Map.copyOf(accountsByFacility), freezeLists(openContractsByFacility),
                com.spaceconquest.engine.economy.FactoryFreightPolicy.ratesByBody(state));
    }

    static List<SupplyOffer> offers(GameState state, CommercialHub hub, double electricityPrice,
                                    Map<String, Double> energyBudgets, List<IndustrialFacility> hubFacilities,
                                    String requestedMaterial, QuoteIndexes indexes) {
        return quote(state, hub, electricityPrice, energyBudgets, hubFacilities, requestedMaterial,
                indexes, QuotePurpose.EXECUTABLE);
    }

    /** Cost-based capacity signal for market pricing; unlike executable offers this ignores working cash. */
    static List<SupplyOffer> priceSignalOffers(GameState state, CommercialHub hub, double electricityPrice,
                                                Map<String, Double> energyBudgets,
                                                List<IndustrialFacility> hubFacilities,
                                                QuoteIndexes indexes) {
        return quote(state, hub, electricityPrice, energyBudgets, hubFacilities, null,
                indexes, QuotePurpose.PRICE_SIGNAL);
    }

    private static List<SupplyOffer> quote(GameState state, CommercialHub hub, double electricityPrice,
                                           Map<String, Double> energyBudgets,
                                           List<IndustrialFacility> hubFacilities, String requestedMaterial,
                                           QuoteIndexes indexes, QuotePurpose purpose) {
        return quote(state, hub, electricityPrice, energyBudgets, hubFacilities, requestedMaterial,
                indexes, purpose, Map.of());
    }

    private static List<SupplyOffer> quote(GameState state, CommercialHub hub, double electricityPrice,
                                           Map<String, Double> energyBudgets,
                                           List<IndustrialFacility> hubFacilities, String requestedMaterial,
                                           QuoteIndexes indexes, QuotePurpose purpose,
                                           Map<String, Integer> workerLimits) {
        var assignedFacilities = hubFacilities.stream().filter(f -> f.tier() > 0 && !f.isUndergoingExpansion()
                && !IndustrialFacility.HIVE_GRID.equals(f.ownershipType())).toList();
        long timingStart = MarketPerformanceDiagnostics.start();
        var offers = MarketWorkPool.invoke(() -> {
            var work = assignedFacilities.size() >= 2
                    ? assignedFacilities.parallelStream() : assignedFacilities.stream();
            return work.flatMap(facility -> quoteFacility(state, hub, electricityPrice, energyBudgets,
                    facility, requestedMaterial, indexes, purpose,
                    workerLimits.get(facility.id())).stream()).toList();
        });
        MarketPerformanceDiagnostics.finish("facility_supply_quotes", assignedFacilities.size(), timingStart);
        return offers;
    }

    private static List<SupplyOffer> quoteFacility(GameState state, CommercialHub hub, double electricityPrice,
                                                   Map<String, Double> energyBudgets, IndustrialFacility assigned,
                                                   String requestedMaterial, QuoteIndexes indexes,
                                                   QuotePurpose purpose, Integer workerLimit) {
        var localSupply = localSupply(state, hub, assigned, indexes);
        var initialPlan = IndustryRecipeCatalog.planForFacility(state, assigned);
        var staffingBasis = workerLimit == null || workerLimit >= assigned.allocatedWorkers() ? assigned
                : new IndustrialFacility(assigned.id(), assigned.planetId(), assigned.applicationId(),
                        assigned.ownerEntityId(), assigned.ownershipType(), assigned.tier(), workerLimit,
                        assigned.workerProfessionId(), assigned.isUndergoingExpansion(),
                        assigned.expansionProgress(), assigned.productionEquipment());
        var facility = FactoryStaffing.forAvailableWork(state, staffingBasis,
                energyBudgets.getOrDefault(assigned.id(), 0.0), requestedMaterial, initialPlan);
        // Staffing changes only the worker count, so the recipe and assay plan remain valid.
        var facilityPlan = initialPlan;
        var recipe = facilityPlan.recipe();
        if (recipe == null || !FacilityManufacturingCapacity.canOperate(state, facility)) return List.of();
        var ownerId = indexes.empireByOwnerId().getOrDefault(facility.ownerEntityId(), facility.ownerEntityId());
        var owner = indexes.empiresById().get(ownerId);
        if (!IndustryRecipeCatalog.isUnlocked(state, facility, owner) || facility.tier() < recipe.minTier()) return List.of();
        boolean typed = ProductionWork.definition(facility.applicationId()) != null;
        double rated = ratedBatches(state, facility, facilityPlan, recipe, typed);
        if (rated <= 0) return List.of();
        double installedRated = ratedBatches(state, assigned, initialPlan, recipe, typed);
        double energyPerBatch = typed ? ProductionWork.definition(facilityPlan).energyKwhPerBatch()
                : PowerProcessor.requestedIndustryKw(facility, facility.allocatedWorkers()) * 24 / rated;
        double batches = capacityBatches(state, facility, recipe, hub, requestedMaterial, energyBudgets,
                energyPerBatch, rated);
        var marketStock = MaterialGradePolicy.marketStock(state, facility, hub);
        var heldStock = localSupply.account() == null ? Map.<String, Double>of()
                : localSupply.account().inputStockKg();
        boolean hive = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType());
        var availableInputs = MaterialGradePolicy.includeHeldStock(marketStock, heldStock,
                (id, quantity) -> MarketTariffPolicy.quote(state, hub, facility.ownerEntityId(),
                        MarketProcessor.basePricePerKg(id), hive).totalPricePerKg());
        var inputs = MaterialGradePolicy.planMarketInputs(recipe.inputsKg(), batches,
                availableInputs, MaterialGradePolicy.catalog());
        batches = Math.min(batches, inputs.batches());
        if (batches <= 0) return List.of();
        double materials = inputs.costCredits() / inputs.batches();
        double payroll = FacilityPayroll.dailyCostCredits(facility, facility.allocatedWorkers());
        double factoryServices = FactoryServicePurchasePolicy.baselineCostCredits(ServiceCategoryPolicy.load(),
                facility.applicationId(), facility.allocatedWorkers());
        double maintenance = declaredMaintenance(facility)
                + FacilityMaintenancePolicy.dailyMaterialCostCredits(state, facility, hub);
        double fixedOperating = payroll + factoryServices + maintenance;
        double freightRate = indexes.freightRateByBody().getOrDefault(facility.planetId(), 0.0);
        double variable = materials * (1 + freightRate) + energyPerBatch * electricityPrice;
        double funds = indexes.cashByFacility().getOrDefault(facility.id(), 0.0);
        if (purpose == QuotePurpose.EXECUTABLE) {
            if (variable > 0) batches = Math.min(batches, Math.max(0, funds - fixedOperating) / variable);
            if (batches <= rated * 1e-9 || funds < fixedOperating) return List.of();
        } else if (batches <= rated * 1e-9) {
            return List.of();
        }
        double fixedCostShare = fixedCostShare(batches, installedRated);
        double allocatedMaintenance = maintenance * fixedCostShare;
        double capital = capital(state, hub, facility) / SupplyPricingPolicy.current().capitalRecoveryDays()
                * fixedCostShare;
        var offers = new ArrayList<SupplyOffer>();
        addOffers(state, hub, facility, recipe, batches,
                payroll + factoryServices + allocatedMaintenance + batches * variable, capital, offers,
                requestedMaterial, localSupply,
                indexes.taxRatesByOwner().getOrDefault(facility.ownerEntityId(), 0.0));
        return offers;
    }

    static double fixedCostShare(double quotedBatches, double installedRatedBatches) {
        if (!Double.isFinite(quotedBatches) || !Double.isFinite(installedRatedBatches)
                || quotedBatches <= 0 || installedRatedBatches <= 0) return 0;
        return Math.clamp(quotedBatches / installedRatedBatches, 0, 1);
    }

    static double ratedBatches(GameState state, IndustrialFacility facility,
                               IndustryRecipeCatalog.FacilityPlan facilityPlan,
                               IndustryRecipeCatalog.Recipe recipe, boolean typed) {
        if (typed) return ProductionWork.quote(state, facility, facility.allocatedWorkers(), facilityPlan).batchesPerDay();
        return ProductionWork.legacyBatchesPerDay(state, facility, recipe, facility.allocatedWorkers());
    }

    private static double capacityBatches(GameState state, IndustrialFacility facility,
                                          IndustryRecipeCatalog.Recipe recipe, CommercialHub hub,
                                          String requestedMaterial, Map<String, Double> energyBudgets,
                                          double energyPerBatch, double rated) {
        double batches = Math.min(rated, ProcessInput.maximumBatches(state, facility.planetId(),
                recipe.inputSources(), state.geologicalDeposits()));
        batches = Math.min(batches, FactoryOutputStorage.maximumBatches(state, facility, recipe));
        batches = Math.min(batches, FactoryStaffing.replenishmentBatches(state, facility, recipe, hub, requestedMaterial));
        return energyPerBatch > 0 ? Math.min(batches,
                energyBudgets.getOrDefault(facility.id(), 0.0) / energyPerBatch) : batches;
    }
    private static void addOffers(GameState state, CommercialHub hub, IndustrialFacility facility,
                                  IndustryRecipeCatalog.Recipe recipe, double batches, double costs, double capital,
                                  List<SupplyOffer> offers, String requestedMaterial, LocalSupply local, double tax) {
        double receipts = SupplyPricingPolicy.current().costCoveringReceipts(costs, capital, tax);
        if (!Double.isFinite(receipts)) return;
        Map<String, Double> quantities = new LinkedHashMap<>();
        for (var output : recipe.outputsKg().entrySet()) {
            String material = output.getKey();
            boolean primary = recipe.infrastructure() == null
                    || !recipe.infrastructure().byproductMaterialIds().contains(material)
                    || material.equals(requestedMaterial)
                    || local.committedDemandKgPerDay().getOrDefault(material, 0.0) > 0;
            if (!primary) continue;
            double replenishment = FactoryStaffing.replenishmentKg(state, facility, recipe, hub,
                    material, requestedMaterial, local.account(),
                    local.contractedKgByMaterial().getOrDefault(material, 0.0));
            double quantity = Math.min(output.getValue() * batches, replenishment);
            if (quantity > 0) quantities.put(material, quantity);
        }
        Set<String> byproducts = recipe.infrastructure() == null ? Set.of()
                : Set.copyOf(recipe.infrastructure().byproductMaterialIds());
        double primaryWeight = quantities.entrySet().stream()
                .filter(output -> !byproducts.contains(output.getKey()))
                .mapToDouble(output -> output.getValue() * MarketProcessor.basePricePerKg(output.getKey())).sum();
        var growth = local.account() == null ? FarmingState.empty() : local.account().farmingState();
        double delay = recipe.farming() == null ? recipe.work() == null ? 1
                : Math.max(1, recipe.work().minimumProcessingDays())
                : growth.nextHarvestLeadDays(state.turn(), recipe.farming().growingDays());
        // Byproducts carry their own reference value but do not inherit the producer's primary process costs.
        for (var output : quantities.entrySet()) {
            double quantity = output.getValue();
            if (byproducts.contains(output.getKey())) {
                double value = MarketProcessor.basePricePerKg(output.getKey());
                if (value > 0) offers.add(new SupplyOffer(facility.id(), output.getKey(), quantity,
                        value / IndustryMarketProcessor.WHOLESALE_SHARE, delay, 0, 0, 0));
                continue;
            }
            if (primaryWeight <= 0) continue;
            double allocation = quantity * MarketProcessor.basePricePerKg(output.getKey()) / primaryWeight;
            double price = receipts * allocation / quantity / IndustryMarketProcessor.WHOLESALE_SHARE;
            if (Double.isFinite(price) && price > 0) offers.add(new SupplyOffer(facility.id(), output.getKey(), quantity, price, delay, costs * allocation, capital * allocation, tax));
        }
    }

    private static LocalSupply localSupply(GameState state, CommercialHub hub, IndustrialFacility facility,
            QuoteIndexes indexes) {
        var account = indexes.accountsByFacility().get(facility.id());
        Map<String, Double> committed = new HashMap<>();
        Map<String, Double> contracted = new HashMap<>();
        for (var contract : indexes.openContractsByFacility().getOrDefault(facility.id(), List.of())) {
            if (!contract.supplierOwnerId().equals(facility.ownerEntityId())) continue;
            String material = contract.materialId();
            committed.merge(material, contract.remainingKg()
                    / Math.max(1, contract.deadlineTurn() - state.turn() + 1), Double::sum);
            if (hub.id().equals(contract.hubId()))
                contracted.merge(material, contract.remainingKg(), Double::sum);
        }
        return new LocalSupply(Map.copyOf(committed), Map.copyOf(contracted), account);
    }

    private static Map<String, List<SupplyContract>> freezeLists(Map<String, List<SupplyContract>> source) {
        var result = new HashMap<String, List<SupplyContract>>(source.size());
        source.forEach((facilityId, contracts) -> result.put(facilityId, List.copyOf(contracts)));
        return Map.copyOf(result);
    }
    public static double cash(GameState state, IndustrialFacility facility) {
        if (IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) return state.corporations().stream()
                .filter(c -> c.id().equals(facility.ownerEntityId())).mapToDouble(Corporation::liquidCapitalReserves).findFirst().orElse(0);
        return state.industryAccounts().stream().filter(a -> a.facilityId().equals(facility.id()))
                .mapToDouble(IndustryAccount::operatingCashCredits).findFirst().orElse(0);
    }

    public static Map<String, Double> cashByFacility(GameState state) {
        var accountCash = new HashMap<String, Double>();
        state.industryAccounts().forEach(account -> accountCash.putIfAbsent(account.facilityId(),
                account.operatingCashCredits()));
        var corporateCash = new HashMap<String, Double>();
        state.corporations().forEach(corporation -> corporateCash.putIfAbsent(corporation.id(),
                corporation.liquidCapitalReserves()));
        var balances = new HashMap<String, Double>();
        for (var facility : state.industrialFacilities()) {
            double balance = IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())
                    ? corporateCash.getOrDefault(facility.ownerEntityId(), 0.0)
                    : accountCash.getOrDefault(facility.id(), 0.0);
            balances.put(facility.id(), balance);
        }
        return Map.copyOf(balances);
    }
    public static double declaredMaintenance(IndustrialFacility facility) {
        var policy = OperatingReservePolicy.forFacilityApplication(facility.applicationId());
        return policy == null ? OperatingReservePolicy.maintenance(facility) : policy.maintenanceCreditsPerTier() * facility.tier()
                * (PowerPlantCatalog.forFacility(facility) == null ? 1 : GenerationCapacity.capacityUnits(facility));
    }
    /** Stable engineering replacement basis, not today's purchase quote or a revaluation of paid inputs. */
    public static double capital(GameState state, CommercialHub hub, IndustrialFacility facility) {
        return capital(state, facility);
    }

    public static double capital(GameState state, IndustrialFacility facility) {
        var installed = DevelopedFactory.installation(facility);
        if (installed != null) {
            var size = com.spaceconquest.engine.technology.DevelopmentKnowledge.definition(facility.applicationId())
                    .generation(installed.sophistication()).size(installed.size());
            double pools = DevelopedFactory.equipmentPools(facility);
            double cost = 0;
            for (var entry : size.materialsKg().entrySet())
                cost += entry.getValue() * pools * MarketProcessor.basePricePerKg(entry.getKey());
            for (var machine : installed.machinery())
                cost += machine.kg() * MarketProcessor.basePricePerKg(machine.materialId());
            return cost;
        }
        var definition = FactoryDefinition.find(facility.applicationId());
        var service = com.spaceconquest.engine.logistics.InfrastructureService.find(facility.applicationId());
        if (definition == null && service != null) definition = service.capability().infrastructure();
        var plant = PowerPlantCatalog.forFacility(facility);
        var materials = definition == null ? plant == null ? ConstructionMaterialCatalog.facility(facility.applicationId(), 1) : plant.constructionMaterialsKg() : definition.constructionMaterialsKg();
        double cost = 0;
        for (var entry : materials.entrySet())
            cost += entry.getValue() * MarketProcessor.basePricePerKg(entry.getKey());
        double lines = facility.productionEquipment() == null ? 1 : facility.productionEquipment().effectiveLines();
        return (cost + (definition == null ? 0 : definition.investmentCredits())) * facility.tier() * lines;
    }
}
