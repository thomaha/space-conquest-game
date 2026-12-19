package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.technology.ApplicationProduction;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Pure shared quotes for typed task work, installed machinery, staffing and process electricity. */
public final class ProductionWork {
    public record Definition(String applicationId, String processType, double workPerBatch,
                             double energyKwhPerBatch, double minimumProcessingDays,
                             ProductionEquipment equipment, int residenceDays, String compensationMode,
                             Map<String, Double> householdRetentionShareByOutput) {
        public static final String SALARY = "SALARY";
        public static final String OUTPUT_SHARE = "OUTPUT_SHARE";
        public boolean populationInitiated() { return OUTPUT_SHARE.equals(compensationMode); }
        public Definition(String applicationId, String processType, double workPerBatch,
                          double energyKwhPerBatch, double minimumProcessingDays,
                          ProductionEquipment equipment, int residenceDays) {
            this(applicationId, processType, workPerBatch, energyKwhPerBatch,
                    minimumProcessingDays, equipment, residenceDays, SALARY, Map.of());
        }
        public Definition(String applicationId, String processType, double workPerBatch,
                          double energyKwhPerBatch, double minimumProcessingDays, ProductionEquipment equipment) {
            this(applicationId, processType, workPerBatch, energyKwhPerBatch,
                    minimumProcessingDays, equipment, 0, SALARY, Map.of());
        }
        public Definition(String applicationId, String processType, double workPerBatch,
                          double energyKwhPerBatch, double minimumProcessingDays,
                          ProductionEquipment equipment, int residenceDays, String compensationMode) {
            this(applicationId, processType, workPerBatch, energyKwhPerBatch, minimumProcessingDays,
                    equipment, residenceDays, compensationMode, Map.of());
        }
        public Definition {
            compensationMode = compensationMode == null || compensationMode.isBlank() ? SALARY : compensationMode;
            householdRetentionShareByOutput = householdRetentionShareByOutput == null
                    ? Map.of() : Map.copyOf(householdRetentionShareByOutput);
            if (applicationId == null || applicationId.isBlank() || processType == null || processType.isBlank()
                    || !Double.isFinite(workPerBatch) || workPerBatch <= 0
                    || !Double.isFinite(energyKwhPerBatch) || energyKwhPerBatch <= 0
                    || !Double.isFinite(minimumProcessingDays) || minimumProcessingDays < 0
                    || residenceDays < 0 || equipment == null || !processType.equals(equipment.processType())
                    || !(SALARY.equals(compensationMode) || OUTPUT_SHARE.equals(compensationMode))
                    || householdRetentionShareByOutput.entrySet().stream().anyMatch(entry -> entry.getKey() == null
                    || entry.getKey().isBlank() || entry.getValue() == null || !Double.isFinite(entry.getValue())
                    || entry.getValue() < 0 || entry.getValue() > 1))
                throw new IllegalArgumentException("Invalid production work definition");
        }
    }
    public record Quote(String processType, double requiredWorkPerBatch, double workUnitsPerDay,
                        double batchesPerDay, double energyKwh, String blocker) {}
    private record WorkPlan(Quote quote, IndustryRecipeCatalog.Recipe recipe,
                           RefineryProcess.Plan refining, Definition definition) {}
    private static final ReferenceQueue<GameState> EXPIRED_STATES = new ReferenceQueue<>();
    private static final Map<StateReference, IdentityHashMap<IndustrialFacility,
            IdentityHashMap<IndustryRecipeCatalog.FacilityPlan, Map<Integer, WorkPlan>>>> PLANS = new HashMap<>();
    public record EnergyBudget(double availableKwh, double pricedKwh, double tariffPerKwh) {
        public EnergyBudget(double availableKwh, double pricedKwh) { this(availableKwh, pricedKwh, 0.0); }
        public EnergyBudget {
            if (!Double.isFinite(availableKwh) || availableKwh < 0 || !Double.isFinite(pricedKwh)
                    || pricedKwh < 0 || pricedKwh > availableKwh || !Double.isFinite(tariffPerKwh) || tariffPerKwh < 0)
                throw new IllegalArgumentException("Invalid production energy budget");
        }
        public double pricePerKwh() {
            return availableKwh <= 0 ? 0 : pricedKwh / availableKwh * tariffPerKwh;
        }
    }

    private ProductionWork() {}
    public static Definition definition(String applicationId) {
        var recipe = IndustryRecipeCatalog.find(applicationId);
        if (recipe == null) return null;
        return recipe.work() != null ? recipe.work()
                : recipe.refineryProcess() == null ? null : recipe.refineryProcess().profiles().getFirst().work();
    }
    public static ProductionEquipment initialEquipment(String applicationId) {
        var definition = definition(applicationId);
        if (definition != null) return definition.equipment();
        var service = com.spaceconquest.engine.logistics.InfrastructureService.find(applicationId);
        return service == null ? null : service.capability().work().equipment();
    }
    public static Definition definition(GameState state, IndustrialFacility facility) {
        var recipe = DevelopedFactory.recipe(facility);
        return recipe == null ? null : recipe.refineryProcess() == null ? recipe.work()
                : recipe.refineryProcess().profile(state, facility.ownerEntityId()).work();
    }

    public static Definition definition(IndustryRecipeCatalog.FacilityPlan facilityPlan) {
        if (facilityPlan == null || facilityPlan.recipe() == null) return null;
        return facilityPlan.refining() == null ? facilityPlan.recipe().work()
                : facilityPlan.refining().profile().work();
    }
    public static boolean supports(IndustrialFacility facility, String target) {
        var definition = definition(target);
        if (definition == null) return facility.productionEquipment() == null;
        var equipment = facility.productionEquipment();
        return equipment != null && definition.processType().equals(equipment.processType())
                && equipment.operatorProfession().equals(facility.workerProfessionId());
    }
    public static Quote quote(GameState state, IndustrialFacility facility, int paidOperators) {
        return plan(state, facility, paidOperators).quote();
    }

    public static Quote quote(GameState state, IndustrialFacility facility, int paidOperators,
                              IndustryRecipeCatalog.FacilityPlan facilityPlan) {
        return plan(state, facility, paidOperators, facilityPlan).quote();
    }

    /** Installed process capacity before market, research and power eligibility gates are settled. */
    public static double nominalBatches(GameState state, IndustrialFacility facility,
                                        IndustryRecipeCatalog.Recipe recipe) {
        if (facility == null || recipe == null || facility.tier() <= 0) return 0;
        Definition definition = recipe.work();
        if (definition == null && recipe.refineryProcess() != null
                && !recipe.refineryProcess().profiles().isEmpty())
            definition = recipe.refineryProcess().profiles().getFirst().work();
        var equipment = facility.productionEquipment();
        double scale = facility.getEffectiveThroughputMultiplier();
        if (definition == null || equipment == null)
            return Math.max(0, facility.allocatedWorkers()) * scale / recipe.workersPerBatch();
        if (!definition.processType().equals(equipment.processType())) return 0;
        double serviceEfficiency = serviceEfficiencyMultiplier(state, facility, recipe.applicationId());
        double effect = ApplicationProduction.modifiersForFacility(state, facility).effectMultiplier()
                * recipe.technologyMultiplier(state, facility.ownerEntityId())
                * serviceEfficiency;
        double requiredWork = definition.workPerBatch() / Math.max(0.000001, effect);
        double workPerDay = equipment.ratedWorkPerDay() * scale
                * equipment.staffedFraction(Math.max(0, facility.allocatedWorkers()));
        double batches = workPerDay / requiredWork;
        if (definition.minimumProcessingDays() > 0)
            batches = Math.min(batches, scale * equipment.effectiveLines() * serviceEfficiency
                    / definition.minimumProcessingDays());
        if (recipe.farming() != null)
            batches = Math.min(batches, scale * equipment.effectiveLines() / recipe.farming().growingDays());
        return Math.max(0, batches);
    }

    private static WorkPlan plan(GameState state, IndustrialFacility facility, int paidOperators) {
        return plan(state, facility, paidOperators, IndustryRecipeCatalog.planForFacility(state, facility));
    }

    private static WorkPlan plan(GameState state, IndustrialFacility facility, int paidOperators,
                                 IndustryRecipeCatalog.FacilityPlan facilityPlan) {
        var selectedPlan = facilityPlan == null ? IndustryRecipeCatalog.planForFacility(state, facility) : facilityPlan;
        WorkPlan cached = cachedPlan(state, facility, selectedPlan, paidOperators);
        if (cached != null) return cached;
        return cachePlan(state, facility, selectedPlan, paidOperators,
                calculatePlan(state, facility, paidOperators, selectedPlan));
    }

    private static WorkPlan calculatePlan(GameState state, IndustrialFacility facility, int paidOperators,
            IndustryRecipeCatalog.FacilityPlan facilityPlan) {
        var recipe = facilityPlan.recipe();
        var refining = facilityPlan.refining();
        var definition = definition(facilityPlan);
        var equipment = facility.productionEquipment();
        if (definition == null) return new WorkPlan(
                new Quote("", 0, 0, 0, 0, "Legacy production model"), recipe, refining, null);
        if (!supports(facility, facility.applicationId())) return blockedPlan(recipe, refining, definition,
                "Incompatible installed equipment or profession");
        var hub = FacilityMarketAccess.hub(state, facility);
        if (hub != null && !AssayProcess.accepts(recipe, hub)
                || !ProcessInput.assaysSupported(recipe, facility.planetId(), ProcessInput.indexForState(state)))
            return blockedPlan(recipe, refining, definition,
                    "Input composition requires a compatible application recovery process");
        if (recipe.farming() != null && facility.isUndergoingExpansion())
            return blockedPlan(recipe, refining, definition, "Cultivation waits for construction or expansion");
        if (recipe.farming() != null && !recipe.farming().permits(state, facility))
            return blockedPlan(recipe, refining, definition, "Cultivation site or land unavailable");
        if (recipe.farming() != null && recipe.farming().establishmentDays() > 0) {
            var farmState = state.industryAccounts().stream().filter(account -> account.facilityId().equals(facility.id()))
                    .map(IndustryAccount::farmingState).findFirst().orElse(FarmingState.empty());
            if (!farmState.established(state.turn(), recipe.farming()))
                return blockedPlan(recipe, refining, definition, "Perennial crop has not reached harvest age");
        }
        if (recipe.infrastructure() != null && !recipe.infrastructure().permitsSite(state, facility.planetId()))
            return blockedPlan(recipe, refining, definition, "Process environment unavailable");
        if (!ProcessInput.environmentAvailable(state, facility.planetId(), recipe.inputSources()))
            return blockedPlan(recipe, refining, definition, "Process input source unavailable");
        if (refining != null && !refining.blocker().isEmpty())
            return blockedPlan(recipe, refining, definition, refining.blocker());
        if (facility.tier() < recipe.minTier() || !IndustryRecipeCatalog.isUnlocked(state, facility)
                || !FacilityManufacturingCapacity.canOperate(state, facility))
            return blockedPlan(recipe, refining, definition, "Research or manufacturing capacity unavailable");
        double serviceEfficiency = serviceEfficiencyMultiplier(state, facility, recipe.applicationId());
        double effect = ApplicationProduction.modifiersForFacility(state, facility).effectMultiplier()
                * recipe.technologyMultiplier(state, facility.ownerEntityId())
                * serviceEfficiency;
        double required = definition.workPerBatch() / Math.max(0.000001, effect);
        int operators = Math.min(Math.max(0, paidOperators), Math.max(0, facility.allocatedWorkers()));
        double scale = facility.getEffectiveThroughputMultiplier();
        double work = equipment.ratedWorkPerDay() * scale * equipment.staffedFraction(operators);
        double batches = work / required;
        if (definition.minimumProcessingDays() > 0) batches = Math.min(batches,
                scale * equipment.effectiveLines() * serviceEfficiency / definition.minimumProcessingDays());
        if (recipe.farming() != null) batches = Math.min(batches, scale * equipment.effectiveLines() / recipe.farming().growingDays());
        if (refining != null) batches = Math.min(batches, refining.maximumBatches());
        var quote = new Quote(definition.processType(), required, batches * required, batches,
                batches * definition.energyKwhPerBatch(), batches > 0 ? "" : "No effective operating capacity");
        return new WorkPlan(quote, recipe, refining, definition);
    }

    private static WorkPlan cachedPlan(GameState state, IndustrialFacility facility,
            IndustryRecipeCatalog.FacilityPlan facilityPlan, int paidOperators) {
        synchronized (PLANS) {
            discardExpiredPlans();
            var byFacility = PLANS.get(new StateReference(state, null));
            var byPlan = byFacility == null ? null : byFacility.get(facility);
            var byOperators = byPlan == null ? null : byPlan.get(facilityPlan);
            return byOperators == null ? null : byOperators.get(paidOperators);
        }
    }

    private static WorkPlan cachePlan(GameState state, IndustrialFacility facility,
            IndustryRecipeCatalog.FacilityPlan facilityPlan, int paidOperators, WorkPlan calculated) {
        synchronized (PLANS) {
            discardExpiredPlans();
            var byFacility = PLANS.computeIfAbsent(new StateReference(state, EXPIRED_STATES),
                    ignored -> new IdentityHashMap<>());
            var byPlan = byFacility.computeIfAbsent(facility, ignored -> new IdentityHashMap<>());
            var byOperators = byPlan.computeIfAbsent(facilityPlan, ignored -> new HashMap<>());
            return byOperators.computeIfAbsent(paidOperators, ignored -> calculated);
        }
    }

    private static void discardExpiredPlans() {
        StateReference expired;
        while ((expired = (StateReference) EXPIRED_STATES.poll()) != null) PLANS.remove(expired);
    }

    private static final class StateReference extends WeakReference<GameState> {
        private final int identityHash;

        private StateReference(GameState state, ReferenceQueue<GameState> queue) {
            super(state, queue);
            identityHash = System.identityHashCode(state);
        }

        @Override public int hashCode() { return identityHash; }

        @Override public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof StateReference reference)) return false;
            GameState state = get();
            return state != null && state == reference.get();
        }
    }

    private static WorkPlan blockedPlan(IndustryRecipeCatalog.Recipe recipe, RefineryProcess.Plan refining,
                                        Definition definition, String reason) {
        return new WorkPlan(blocked(definition, reason), recipe, refining, definition);
    }

    public static double serviceEfficiencyMultiplier(GameState state, IndustrialFacility facility,
                                                      String applicationId) {
        return com.spaceconquest.engine.economy.ServiceSectorPolicy.load().efficiencyMultiplier(
                state.businessLedger().serviceCoverageRatio(facility.planetId(), applicationId));
    }

    /** Shared capacity estimate for legacy recipes, including the same service modifier used at settlement. */
    public static double legacyBatchesPerDay(GameState state, IndustrialFacility facility,
                                             IndustryRecipeCatalog.Recipe recipe, int workers) {
        if (state == null || facility == null || recipe == null || workers <= 0
                || recipe.workersPerBatch() <= 0) return 0;
        return workers * facility.getEffectiveThroughputMultiplier()
                * ApplicationProduction.modifiersForFacility(state, facility).effectMultiplier()
                * recipe.technologyMultiplier(state, facility.ownerEntityId())
                * serviceEfficiencyMultiplier(state, facility, recipe.applicationId())
                / recipe.workersPerBatch();
    }
    /** Rated baseline load for catalogs and opening assets without a world snapshot. */
    public static double nominalKw(IndustrialFacility facility, int operators) {
        var selected = DevelopedFactory.recipe(facility);
        var definition = selected != null && selected.work() != null ? selected.work() : definition(facility.applicationId());
        if (definition == null || facility.tier() <= 0 || !supports(facility, facility.applicationId())) return 0;
        double scale = facility.getEffectiveThroughputMultiplier();
        double batches = facility.productionEquipment().ratedWorkPerDay() * scale
                * facility.productionEquipment().staffedFraction(Math.min(Math.max(0, operators), Math.max(0, facility.allocatedWorkers())))
                / definition.workPerBatch();
        if (definition.minimumProcessingDays() > 0) batches = Math.min(batches, scale * facility.productionEquipment().effectiveLines() / definition.minimumProcessingDays());
        var recipe = IndustryRecipeCatalog.find(facility.applicationId());
        if (recipe.farming() != null) batches = Math.min(batches, scale * facility.productionEquipment().effectiveLines() / recipe.farming().growingDays());
        return batches * definition.energyKwhPerBatch() / 24;
    }
    private static Quote blocked(Definition definition, String reason) {
        return new Quote(definition.processType(), definition.workPerBatch(), 0, 0, 0, reason);
    }
    public static double requestedKw(GameState state, IndustrialFacility facility, int operators) {
        return requestedKw(state, facility, operators, null);
    }

    public static double requestedKw(GameState state, IndustrialFacility facility, int operators,
                                     IndustryRecipeCatalog.FacilityPlan facilityPlan) {
        var plan = facilityPlan == null ? plan(state, facility, operators)
                : plan(state, facility, operators, facilityPlan);
        var quote = plan.quote();
        var recipe = plan.recipe();
        var hub = FacilityMarketAccess.hub(state, facility);
        if (hub == null || quote.batchesPerDay() <= 0) return 0;
        double batches = quote.batchesPerDay();
        batches = Math.min(batches, ProcessInput.maximumBatches(state, facility.planetId(), recipe.inputSources(), state.geologicalDeposits()));
        var refining = plan.refining();
        if (refining != null) batches = Math.min(batches, refining.maximumBatches());
        return com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(
                batches * plan.definition().energyKwhPerBatch() / 24);
    }
    public static List<PowerGridState> settleGrids(GameState beforeBilling, List<PowerGridState> legacy,
            Map<String, EnergyBudget> requestedWorkEnergy, Map<String, Double> actualWorkEnergyByBody) {
        Map<String, Double> requestedByBody = requestedWorkEnergyByBody(beforeBilling, requestedWorkEnergy);
        return legacy.stream().map(grid -> {
            // Billing settles station loads together with actual process energy.
            if (beforeBilling.orbitalStations().stream().anyMatch(station -> station.id().equals(grid.entityId())))
                return grid;
            double battery = beforeBilling.powerGrids().stream().filter(g -> g.entityId().equals(grid.entityId()))
                    .mapToDouble(PowerGridState::currentStoredKwh).findFirst().orElse(0);
            double actualWorkKw = actualWorkEnergyByBody.getOrDefault(grid.entityId(), 0.0) / 24;
            double requestedWorkKw = requestedByBody.getOrDefault(grid.entityId(), 0.0) / 24;
            var settled = new PowerProcessor().balanceGrid(grid.entityId(), grid.totalGenerationKw(),
                    Math.max(0, grid.totalDemandKw() - requestedWorkKw + actualWorkKw),
                    battery, grid.batteryCapacityKwh());
            return new PowerGridState(settled.entityId(), settled.totalGenerationKw(), settled.totalDemandKw(),
                    settled.netBalanceKw(), settled.batteryCapacityKwh(), settled.currentStoredKwh(),
                    settled.isDeficitBrownoutActive(), grid.lastCombatBatteryDrawKwh(), grid.combatIndustrySuspended(),
                    grid.combatPowerDispatchActive(), grid.electricityTariffCreditsPerKwh());
        }).toList();
    }

    private static Map<String, Double> requestedWorkEnergyByBody(GameState state,
            Map<String, EnergyBudget> requestedWorkEnergy) {
        Map<String, Double> requestedByBody = new java.util.HashMap<>();
        for (IndustrialFacility facility : state.industrialFacilities()) {
            EnergyBudget budget = requestedWorkEnergy.get(facility.id());
            if (budget != null) requestedByBody.merge(facility.planetId(), budget.availableKwh(), Double::sum);
        }
        return requestedByBody;
    }
}
