package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.FactoryServicePurchasePolicy;
import com.spaceconquest.engine.economy.FactoryFreightPolicy;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.economy.ServiceCategoryPolicy;
import com.spaceconquest.engine.market.MarketStockpilePolicy;
import com.spaceconquest.engine.technology.ApplicationProduction;
import java.util.*;

/** Snapshot-only viability and cash recovery quote. It buys no goods and hires no workers. */
public record FacilityOperatingReadiness(String facilityId, Status status, int potentialWorkers,
                                        double dailyCostCredits, double targetCashCredits, double transferCredits) {
    public enum Status { NO_POLICY, NOT_PUBLIC, NO_CONTROL, NOT_OPERATIONAL, NO_RESEARCH, NO_CAPACITY,
        NO_WORKERS, NO_HUB, NO_INPUTS, NO_ENVIRONMENT, NO_DEPOSIT, NO_POWER, NO_DEMAND,
        RESERVE_TOO_SMALL, TREASURY_LOW, FUNDED, CASH_LOW }
    private record Operation(Status blocker, double cost, double inputCost) {
        private Operation(Status blocker, double cost) { this(blocker, cost, 0); }
    }
    private static FacilityOperatingReadiness blocked(String id, Status status) {
        return new FacilityOperatingReadiness(id, status, 0, 0, 0, 0);
    }
    public static Snapshot snapshot(GameState state) { return new Snapshot(state); }

    /** Reuses state indexes when several readiness quotes are required for one immutable snapshot. */
    public static final class Snapshot {
        private final GameState state;
        private final Map<String, IndustrialFacility> facilities = new HashMap<>();
        private final Map<String, Empire> empires = new HashMap<>();
        private final Map<String, IndustryAccount> accounts = new HashMap<>();
        private final Map<String, MarketAccount> marketAccounts = new HashMap<>();
        private final Map<String, PowerGridState> grids = new HashMap<>();
        private final Map<String, List<Population>> populations = new HashMap<>();
        private final Map<String, String> systemByBody = new HashMap<>();
        private final Map<String, Long> unemployed = new HashMap<>();
        private final Map<String, Long> adults = new HashMap<>();
        private final Set<String> expandingFacilities = new HashSet<>();
        private final Map<String, Double> generationByBody = new HashMap<>();
        private final Map<String, Double> freightRatesByBody;

        private Snapshot(GameState state) {
            this.state = state;
            this.freightRatesByBody = FactoryFreightPolicy.ratesByBody(state);
            state.industrialFacilities().forEach(facility -> facilities.putIfAbsent(facility.id(), facility));
            state.empires().forEach(empire -> empires.putIfAbsent(empire.id(), empire));
            state.industryAccounts().forEach(account -> accounts.putIfAbsent(account.facilityId(), account));
            state.marketAccounts().forEach(account -> marketAccounts.putIfAbsent(account.hubId(), account));
            state.powerGrids().forEach(grid -> grids.putIfAbsent(grid.entityId(), grid));
            state.expansionProjects().forEach(project -> expandingFacilities.add(project.facilityId()));
            for (var system : state.solarSystems()) for (var planet : system.planets()) {
                indexBody(planet.id(), planet.populations(), system.id());
                for (var moon : planet.moons()) indexBody(moon.id(), moon.populations(), system.id());
            }
            for (var household : state.householdAccounts()) {
                String key = workerKey(household.bodyId(), household.empireId(), household.professionId());
                unemployed.merge(key, household.employment().unemployedWorkers(), Long::sum);
            }
        }

        public FacilityOperatingReadiness inspectWithElectricityTariff(String empireId, String facilityId,
                OperatingReservePolicy policy, double tariffCreditsPerKwh) {
            return inspect(empireId, facilityId, policy, Math.max(0, tariffCreditsPerKwh));
        }

        public FacilityOperatingReadiness inspect(String empireId, String facilityId,
                OperatingReservePolicy policy) {
            return inspect(empireId, facilityId, policy, null);
        }

        private void indexBody(String bodyId, List<Population> people, String systemId) {
            populations.putIfAbsent(bodyId, people);
            systemByBody.putIfAbsent(bodyId, systemId);
            long workingAge = 0;
            for (var population : people) for (var age : population.ageGroups().entrySet())
                if (age.getKey() >= 18 && age.getKey() < 65) workingAge += age.getValue();
            adults.putIfAbsent(bodyId, workingAge);
        }

        private FacilityOperatingReadiness inspect(String empireId, String facilityId,
                OperatingReservePolicy policy, Double tariffCreditsPerKwh) {
            var facility = facilities.get(facilityId);
            if (facility == null || !empireId.equals(facility.ownerEntityId())
                    || !IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType()))
                return blocked(facilityId, Status.NOT_PUBLIC);
            var empire = empires.get(empireId);
            List<Population> people = populations.get(facility.planetId());
            if (empire == null || !empire.controlledSystemIds().contains(systemByBody.get(facility.planetId()))
                    || people == null || (empire.societyStructure() != null
                    && empire.societyStructure().toLowerCase(Locale.ROOT).contains("hive")))
                return blocked(facilityId, Status.NO_CONTROL);
            if (policy == null) return blocked(facilityId, Status.NO_POLICY);
            if (facility.tier() <= 0 || facility.isUndergoingExpansion() || expandingFacilities.contains(facilityId))
                return blocked(facilityId, Status.NOT_OPERATIONAL);
            return inspectOperationalFacility(empire, facility, people, policy, tariffCreditsPerKwh);
        }

        private FacilityOperatingReadiness inspectOperationalFacility(Empire empire, IndustrialFacility facility,
                List<Population> people, OperatingReservePolicy policy, Double tariffCreditsPerKwh) {
            var plant = PowerPlantCatalog.forFacility(facility);
            var facilityPlan = IndustryRecipeCatalog.planForFacility(state, facility);
            var recipe = facilityPlan.recipe();
            var service = com.spaceconquest.engine.logistics.InfrastructureService.find(facility.applicationId());
            if ((plant == null && recipe == null && service == null)
                    || !ApplicationProduction.isAvailable(empire,
                    ApplicationProduction.capabilityApplication(facility.applicationId()))
                    || (recipe != null && !IndustryRecipeCatalog.isUnlocked(recipe, empire))
                    || (plant != null && (!empire.unlockedTechIds().contains("electricity")
                    || !empire.unlockedTechIds().contains(plant.requiredTechnology()))))
                return blocked(facility.id(), Status.NO_RESEARCH);
            if (!FacilityManufacturingCapacity.canOperate(state, facility))
                return blocked(facility.id(), Status.NO_CAPACITY);
            var account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            long trained = unemployed.getOrDefault(workerKey(facility.planetId(), empire.id(),
                    facility.workerProfessionId()), 0L) + account.paidWorkers();
            int workers = (int) Math.min(Math.min(Math.max(0, facility.allocatedWorkers()),
                    Math.min(trained, adults.getOrDefault(facility.planetId(), 0L))),
                    plant == null ? service == null ? Integer.MAX_VALUE
                            : facility.productionEquipment().referenceCrew() : GenerationCapacity.workers(facility, plant));
            if (workers <= 0 && (facility.productionEquipment() == null
                    || facility.productionEquipment().autonomousFraction() <= 0))
                return blocked(facility.id(), Status.NO_WORKERS);
            var hub = FacilityMarketAccess.hub(state, facility);
            if (hub == null && (plant == null || plant.fuelMaterialId() != null))
                return blocked(facility.id(), Status.NO_HUB);
            var operating = facility;
            if (plant == null && recipe != null && recipe.work() != null) {
                var trainedFacility = withWorkers(facility, workers);
                var work = ProductionWork.quote(state, trainedFacility, workers, facilityPlan);
                operating = FactoryStaffing.forAvailableWork(state, trainedFacility, work.energyKwh(), null, facilityPlan);
                workers = operating.allocatedWorkers();
                if (workers == 0 && facility.productionEquipment().autonomousFraction() == 0)
                    return blocked(facility.id(), FactoryStaffing.replenishmentBatches(state, facility, recipe, hub) <= 0
                            ? Status.NO_DEMAND : Status.NO_INPUTS);
            }
            double reserveUnits = OperatingReservePolicy.capacityUnits(facility);
            var operation = service != null ? new Operation(null, 0)
                    : plant == null ? factory(empire, operating, facilityPlan, recipe, hub, workers,
                    policy.maximumCashCredits() * reserveUnits, tariffCreditsPerKwh, account)
                    : generation(facility, plant, hub, workers, account);
            if (operation.blocker() != null) return blocked(facility.id(), operation.blocker());
            double units = plant == null ? 1 : GenerationCapacity.capacityUnits(facility);
            double factoryServices = FactoryServicePurchasePolicy.baselineCostCredits(ServiceCategoryPolicy.load(),
                    facility.applicationId(), workers);
            double freight = operation.inputCost() * freightRatesByBody.getOrDefault(facility.planetId(), 0.0);
            double daily = operation.cost() + freight + factoryServices
                    + FacilityPayroll.dailyCostCredits(facility, workers)
                    + policy.maintenanceCreditsPerTier() * facility.tier() * units;
            double target = Math.min(policy.maximumCashCredits() * reserveUnits, daily * policy.targetDays());
            if (!Double.isFinite(daily) || daily <= 0 || plant != null && target < daily)
                return blocked(facility.id(), Status.RESERVE_TOO_SMALL);
            if (account.operatingCashCredits() >= Math.min(target, daily * policy.refillBelowDays()))
                return new FacilityOperatingReadiness(facility.id(), Status.FUNDED, workers, daily, target, 0);
            double transfer = target - account.operatingCashCredits();
            var status = empire.treasuryCredits() - transfer >= policy.treasuryReserveCredits()
                    ? Status.CASH_LOW : Status.TREASURY_LOW;
            return new FacilityOperatingReadiness(facility.id(), status, workers, daily, target,
                    status == Status.CASH_LOW ? transfer : 0);
        }

        private double availableGenerationKw(String bodyId) {
            return generationByBody.computeIfAbsent(bodyId,
                    body -> FacilityOperatingReadiness.availableGenerationKw(state, body));
        }

        private Operation generation(IndustrialFacility facility, PowerPlantCatalog.Plant plant,
                CommercialHub hub, int workers, IndustryAccount account) {
            double environment = PowerGenerationProcessor.environmentFactor(state.solarSystems(), facility);
            if (environment <= 0) return new Operation(Status.NO_ENVIRONMENT, 0);
            double scale = GenerationCapacity.scale(facility, plant, workers) * account.assetConditionFraction();
            double output = PowerPlantCatalog.effectiveKwPerTier(plant, facility) * scale * environment
                    * ApplicationProduction.modifiersForFacility(state, facility).effectMultiplier();
            var grid = grids.get(facility.planetId());
            double ownKw = account.generatedKwh() / 24;
            if (output <= 0 || grid == null || !(grid.isDeficitBrownoutActive()
                    || grid.totalDemandKw() > Math.max(0, grid.totalGenerationKw() - ownKw)))
                return new Operation(Status.NO_DEMAND, 0);
            return plant.fuelMaterialId() == null ? new Operation(null, 0)
                    : inputs(facility, hub, Map.of(plant.fuelMaterialId(), plant.fuelKgPerTierDay() * scale), account);
        }

        private Operation factory(Empire empire, IndustrialFacility facility,
                IndustryRecipeCatalog.FacilityPlan facilityPlan, IndustryRecipeCatalog.Recipe recipe,
                CommercialHub hub, int workers, double workingCash, Double tariffOverride,
                IndustryAccount account) {
            if (!AssayProcess.accepts(recipe, hub)) return new Operation(Status.NO_INPUTS, 0);
            if (!ProcessInput.environmentAvailable(state, facility.planetId(), recipe.inputSources()))
                return new Operation(Status.NO_ENVIRONMENT, 0);
            double legacyBatches = ProductionWork.legacyBatchesPerDay(state, facility, recipe, workers);
            var applicationDefinition = ProductionWork.definition(facility.applicationId());
            var workDefinition = ProductionWork.definition(facilityPlan);
            var work = applicationDefinition == null ? null
                    : ProductionWork.quote(state, facility, workers, facilityPlan);
            if (work != null && !work.blocker().isEmpty()) return new Operation(Status.NO_CAPACITY, 0);
            double batches = Math.min(work == null ? legacyBatches : work.batchesPerDay(),
                    FactoryStaffing.replenishmentBatches(state, facility, recipe, hub));
            if (batches <= 0) return new Operation(Status.NO_DEMAND, 0);
            if (facility.tier() < recipe.minTier()) return new Operation(Status.NO_CAPACITY, 0);
            var required = new HashMap<String, Double>();
            recipe.inputsKg().forEach((id, kg) -> required.put(id, kg * batches));
            var input = inputs(facility, hub, required, account);
            if (input.blocker() != null) return input;
            if (ProcessInput.maximumBatches(state, facility.planetId(), recipe.inputSources(),
                    state.geologicalDeposits()) + 1e-8 < batches) return new Operation(Status.NO_DEPOSIT, 0);
            double kw = work == null ? PowerProcessor.requestedIndustryKw(facility, workers)
                    : batches * workDefinition.energyKwhPerBatch() / 24;
            var grid = grids.get(facility.planetId());
            double tariff = tariffOverride == null
                    ? GridSupplyPricing.priceWithOperatingCash(state, facility, workingCash) : tariffOverride;
            double previousLoad = Math.min(PowerProcessor.requestedIndustryKw(facility, account.paidWorkers()),
                    account.powerCostsCredits() / (24 * tariff));
            if (kw > 0 && (grid == null || availableGenerationKw(facility.planetId()) + grid.currentStoredKwh() / 24
                    - Math.max(0, grid.totalDemandKw() - previousLoad) < kw))
                return new Operation(Status.NO_POWER, 0);
            boolean wanted = hasWantedOutput(recipe, hub);
            double hubCash = marketAccounts.getOrDefault(hub.id(),
                    new MarketAccount(hub.id(), 0)).unsettledSalesCredits();
            double inputMass = required.values().stream().mapToDouble(Double::doubleValue).sum();
            if (!wanted || com.spaceconquest.engine.market.MarketStoragePolicy.availableKg(state, hub) + inputMass <= 0
                    || hubCash + input.cost() <= 0) return new Operation(Status.NO_DEMAND, 0);
            return new Operation(null, input.cost() + kw * 24 * tariff, input.cost());
        }

        private boolean hasWantedOutput(IndustryRecipeCatalog.Recipe recipe, CommercialHub hub) {
            for (String id : recipe.outputsKg().keySet()) {
                var order = hub.activeOrders().get(id);
                if (order != null && order.demandKg() > 0 && order.supplyKg() < MarketStockpilePolicy.targetStockKg(order))
                    return true;
            }
            return false;
        }

        private Operation inputs(IndustrialFacility facility, CommercialHub hub,
                Map<String, Double> requirements, IndustryAccount account) {
            var market = MaterialGradePolicy.marketStock(state, facility, hub);
            var accessible = new HashMap<>(market);
            account.inputStockKg().forEach((id, kg) -> {
                var existing = accessible.get(id);
                accessible.put(id, new MaterialGradePolicy.MarketStock(kg
                        + (existing == null ? 0.0 : existing.availableKg()),
                        existing == null ? 0.0 : existing.pricePerKg()));
            });
            var availablePlan = MaterialGradePolicy.planMarketInputs(requirements, 1,
                    accessible, MaterialGradePolicy.catalog());
            if (availablePlan.batches() + 1e-8 < 1) return new Operation(Status.NO_INPUTS, 0);
            var cashRequirements = MaterialGradePolicy.requirementsAfterStock(requirements,
                    account.inputStockKg(), MaterialGradePolicy.catalog());
            var marketPlan = MaterialGradePolicy.planMarketInputs(cashRequirements, 1,
                    market, MaterialGradePolicy.catalog());
            return new Operation(null, marketPlan.costCredits(), marketPlan.costCredits());
        }

        private IndustrialFacility withWorkers(IndustrialFacility facility, int workers) {
            return new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(),
                    facility.ownerEntityId(), facility.ownershipType(), facility.tier(), workers,
                    facility.workerProfessionId(), facility.isUndergoingExpansion(), facility.expansionProgress(),
                    facility.productionEquipment());
        }
    }

    private static String workerKey(String body, String empire, String profession) {
        return body + "\u0000" + empire + "\u0000" + profession;
    }

    public static FacilityOperatingReadiness inspect(GameState state, String empireId, String facilityId) {
        var facility = state.industrialFacilities().stream().filter(value -> value.id().equals(facilityId)).findFirst().orElse(null);
        return inspect(state, empireId, facilityId, facility == null ? null : OperatingReservePolicy.forFacilityApplication(facility.applicationId()));
    }
    public static FacilityOperatingReadiness inspect(GameState state, String empireId, String facilityId, OperatingReservePolicy policy) {
        return inspect(state, empireId, facilityId, policy, null);
    }
    /** Uses a caller-provided current tariff to avoid a full grid forecast in bulk funding passes. */
    public static FacilityOperatingReadiness inspectWithElectricityTariff(GameState state, String empireId,
                                                                           String facilityId,
                                                                           OperatingReservePolicy policy,
                                                                           double tariffCreditsPerKwh) {
        return inspect(state, empireId, facilityId, policy, Math.max(0, tariffCreditsPerKwh));
    }
    private static FacilityOperatingReadiness inspect(GameState state, String empireId, String facilityId,
                                                       OperatingReservePolicy policy,
                                                       Double tariffCreditsPerKwh) {
        return new Snapshot(state).inspect(empireId, facilityId, policy, tariffCreditsPerKwh);
    }
    private static Operation generation(GameState state, Empire empire, IndustrialFacility facility, PowerPlantCatalog.Plant plant,
                                        CommercialHub hub, int workers) {
        double environment = PowerGenerationProcessor.environmentFactor(state.solarSystems(), facility);
        if (environment <= 0) return new Operation(Status.NO_ENVIRONMENT, 0);
        double scale = GenerationCapacity.scale(facility, plant, workers)
                * maintenanceCoverage(state, facility);
        double output = PowerPlantCatalog.effectiveKwPerTier(plant, facility) * scale * environment
                * ApplicationProduction.modifiersForFacility(state, facility).effectMultiplier();
        double ownKw = state.industryAccounts().stream().filter(account -> facility.id().equals(account.facilityId()))
                .mapToDouble(account -> account.generatedKwh() / 24).findFirst().orElse(0);
        if (output <= 0 || state.powerGrids().stream().noneMatch(grid -> facility.planetId().equals(grid.entityId())
                && (grid.isDeficitBrownoutActive() || grid.totalDemandKw() > Math.max(0, grid.totalGenerationKw() - ownKw))))
            return new Operation(Status.NO_DEMAND, 0);
        return plant.fuelMaterialId() == null ? new Operation(null, 0)
                : inputs(state, facility, hub, Map.of(plant.fuelMaterialId(), plant.fuelKgPerTierDay() * scale));
    }
    private static Operation factory(GameState state, Empire empire, IndustrialFacility facility,
                                     IndustryRecipeCatalog.FacilityPlan facilityPlan,
                                     IndustryRecipeCatalog.Recipe recipe, CommercialHub hub, int workers,
                                     double workingCash, Double tariffOverride) {
        if (!AssayProcess.accepts(recipe, hub)) return new Operation(Status.NO_INPUTS, 0);
        if (!ProcessInput.environmentAvailable(state, facility.planetId(), recipe.inputSources())) return new Operation(Status.NO_ENVIRONMENT, 0);
        double legacyBatches = ProductionWork.legacyBatchesPerDay(state, facility, recipe, workers);
        var work = ProductionWork.definition(facility.applicationId()) == null ? null
                : ProductionWork.quote(state, facility, workers, facilityPlan);
        if (work != null && !work.blocker().isEmpty()) return new Operation(Status.NO_CAPACITY, 0);
        double batches = work == null ? legacyBatches : work.batchesPerDay();
        batches = Math.min(batches, FactoryStaffing.replenishmentBatches(state, facility, recipe, hub));
        if (batches <= 0) return new Operation(Status.NO_DEMAND, 0);
        if (facility.tier() < recipe.minTier()) return new Operation(Status.NO_CAPACITY, 0);
        double requiredBatches = batches;
        var required = new HashMap<String, Double>(); recipe.inputsKg().forEach((id, kg) -> required.put(id, kg * requiredBatches));
        var input = inputs(state, facility, hub, required); if (input.blocker() != null) return input;
        if (ProcessInput.maximumBatches(state, facility.planetId(), recipe.inputSources(), state.geologicalDeposits()) + 1e-8 < batches)
            return new Operation(Status.NO_DEPOSIT, 0);
        double kw = work == null ? PowerProcessor.requestedIndustryKw(facility, workers)
                : batches * ProductionWork.definition(facilityPlan).energyKwhPerBatch() / 24;
        var grid = state.powerGrids().stream().filter(value -> facility.planetId().equals(value.entityId())).findFirst().orElse(null);
        var account = state.industryAccounts().stream().filter(value -> facility.id().equals(value.facilityId())).findFirst().orElse(IndustryAccount.empty(facility.id()));
        double tariff = tariffOverride == null
                ? GridSupplyPricing.priceWithOperatingCash(state, facility, workingCash) : tariffOverride;
        double previousLoad = Math.min(PowerProcessor.requestedIndustryKw(facility, account.paidWorkers()),
                account.powerCostsCredits() / (24 * tariff));
        if (kw > 0 && (grid == null || availableGenerationKw(state, facility.planetId()) + grid.currentStoredKwh() / 24
                - Math.max(0, grid.totalDemandKw() - previousLoad) < kw)) return new Operation(Status.NO_POWER, 0);
        boolean wanted = recipe.outputsKg().keySet().stream().anyMatch(id -> {
            var order = hub.activeOrders().get(id);
            return order != null && order.demandKg() > 0 && order.supplyKg()
                    < MarketStockpilePolicy.targetStockKg(order);
        });
        double hubCash = state.marketAccounts().stream().filter(accountValue -> hub.id().equals(accountValue.hubId()))
                .mapToDouble(accountValue -> accountValue.unsettledSalesCredits()).findFirst().orElse(0);
        if (!wanted || com.spaceconquest.engine.market.MarketStoragePolicy.availableKg(state, hub)
                + required.values().stream().mapToDouble(Double::doubleValue).sum() <= 0
                || hubCash + input.cost() <= 0) return new Operation(Status.NO_DEMAND, 0);
        return new Operation(null, input.cost() + kw * 24 * tariff, input.cost());
    }
    private static Operation inputs(GameState state, IndustrialFacility facility, CommercialHub hub,
                                    Map<String, Double> requirements) {
        var market = MaterialGradePolicy.marketStock(state, facility, hub);
        var accessible = new HashMap<>(market);
        state.industryAccounts().stream().filter(account -> facility.id().equals(account.facilityId()))
                .findFirst().ifPresent(account -> account.inputStockKg().forEach((id, kg) -> {
                    var existing = accessible.get(id);
                    accessible.put(id, new MaterialGradePolicy.MarketStock(kg
                            + (existing == null ? 0.0 : existing.availableKg()),
                            existing == null ? 0.0 : existing.pricePerKg()));
                }));
        var availablePlan = MaterialGradePolicy.planMarketInputs(requirements, 1,
                accessible, MaterialGradePolicy.catalog());
        if (availablePlan.batches() + 1e-8 < 1) return new Operation(Status.NO_INPUTS, 0);
        var held = state.industryAccounts().stream().filter(account -> facility.id().equals(account.facilityId()))
                .findFirst().map(IndustryAccount::inputStockKg).orElse(Map.of());
        var cashRequirements = MaterialGradePolicy.requirementsAfterStock(requirements, held,
                MaterialGradePolicy.catalog());
        var marketPlan = MaterialGradePolicy.planMarketInputs(cashRequirements, 1,
                market, MaterialGradePolicy.catalog());
        return new Operation(null, marketPlan.costCredits(), marketPlan.costCredits());
    }
    /** Spare dispatch is available only from actual paid crews, current fuel stock and supplier cash. */
    private static double availableGenerationKw(GameState state, String body) {
        var workers = new HashMap<String, Integer>();
        var paid = new HashMap<String, Integer>(); state.industryAccounts().forEach(a -> paid.put(a.facilityId(), a.paidWorkers()));
        var cash = new IndustryOperatingLedger(state.industryAccounts());
        var companies = new HashMap<String, Corporation>(); state.corporations().forEach(c -> companies.put(c.id(), c));
        var generators = state.industrialFacilities().stream().filter(f -> body.equals(f.planetId()) && PowerPlantCatalog.find(f.applicationId()) != null).toList();
        for (var generator : generators) {
            if (IndustrialFacility.HIVE_GRID.equals(generator.ownershipType())) continue;
            var company = companies.get(generator.ownerEntityId());
            boolean corporate = IndustrialFacility.PRIVATE_CORPORATE.equals(generator.ownershipType());
            double balance = corporate ? company == null ? 0 : company.liquidCapitalReserves() : cash.balance(generator);
            int crew = Math.min(Math.max(0, generator.allocatedWorkers()), paid.getOrDefault(generator.id(), 0));
            crew = Math.min(crew, FacilityPayroll.affordableWorkers(generator, balance));
            workers.put(generator.id(), crew);
            double payroll = FacilityPayroll.dailyCostCredits(generator, crew);
            if (!corporate) cash.change(generator, -payroll);
            else if (company != null) companies.put(company.id(), new Corporation(company.id(), company.name(), company.empireId(), company.headquartersEntityId(),
                    company.marketOrientation(), company.liquidCapitalReserves() - payroll, company.ownedFacilityIds(), company.ownedShipIds(), company.claimedVeinIds(), company.controlledSystemIds()));
        }
        var local = state.toBuilder().industrialFacilities(generators).industryAccounts(cash.snapshot()).corporations(List.copyOf(companies.values())).build();
        return new PowerGenerationProcessor().process(local, workers, Map.of(), false).generationKw().getOrDefault(body, 0.0);
    }
    private static double maintenanceCoverage(GameState state, IndustrialFacility facility) {
        return state.industryAccounts().stream().filter(account -> facility.id().equals(account.facilityId()))
                .mapToDouble(IndustryAccount::assetConditionFraction).findFirst().orElse(1.0);
    }
    private static List<Population> populations(GameState state, Empire empire, String body) {
        if (empire == null) return null;
        for (var system : state.solarSystems()) if (empire.controlledSystemIds().contains(system.id())) for (var planet : system.planets()) {
            if (planet.id().equals(body)) return planet.populations();
            for (var moon : planet.moons()) if (moon.id().equals(body)) return moon.populations();
        }
        return null;
    }
}
