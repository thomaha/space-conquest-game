package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.*;
import com.spaceconquest.engine.governance.EmpirePolicyCatalog;
import java.util.*;

/** Commercial staffing forecasts and ownership-neutral capacity reports. Allocated settings remain unchanged. */
public final class BusinessOperatingPlan {
    public record Decision(int requestedWorkers, boolean operate, String reason, double expectedReceipts, double requiredReceipts,
                           List<ProductionConstraints.Constraint> constraints) {
        public Decision(int requestedWorkers, boolean operate, String reason, double expectedReceipts, double requiredReceipts) {
            this(requestedWorkers, operate, reason, expectedReceipts, requiredReceipts, List.of());
        }
        public Decision {
            constraints = List.copyOf(constraints);
            if (requestedWorkers < 0 || reason == null
                    || !Double.isFinite(expectedReceipts) || expectedReceipts < 0 || !Double.isFinite(requiredReceipts) || requiredReceipts < 0)
                throw new IllegalArgumentException("Invalid business operating decision");
        }
    }
    private BusinessOperatingPlan() {}

    // Daily input prices can move between the supplier quote and the staffing decision.
    // Defer at most five percent of receipts from capital recovery, never operating costs.
    private static final double MAX_CAPITAL_DEFERRAL_SHARE = 0.05;

    record ProfitEstimate(double expectedReceipts, double requiredReceipts, double operatingCosts) {
        boolean funded() {
            double minimum = Math.max(operatingCosts, requiredReceipts * (1 - MAX_CAPITAL_DEFERRAL_SHARE));
            return requiredReceipts > 0
                    && expectedReceipts + Math.max(1e-7, requiredReceipts * 1e-9) >= minimum;
        }
    }
    private record ContractSales(double receipts, double remainingKg) {}

    public static GameState prepare(GameState state) {
        return prepare(state, GridSupplyPricing.forecast(state));
    }
    public static GameState prepare(GameState state, GridSupplyPricing.Forecast forecast) {
        var decisions = new HashMap<String, Decision>();
        Map<String, Integer> generatorWorkers = PowerPlantPayrollPlan.requestedWorkers(state,
                forecast.demandKwByBody());
        for (var assigned : state.industrialFacilities()) {
            boolean privateCorporate = IndustrialFacility.PRIVATE_CORPORATE.equals(assigned.ownershipType());
            boolean publicProfitabilityPolicy = IndustrialFacility.PUBLIC_STATE.equals(assigned.ownershipType())
                    && EmpirePolicyCatalog.selectedEffect(state, assigned.ownerEntityId(),
                    "state_industry_operation", "require_funded_profitability");
            var facility = privateCorporate || publicProfitabilityPolicy
                    ? FactoryStaffing.forAvailableWork(state, assigned,
                            plannedEnergyKwh(forecast, assigned.id()))
                    : assigned;
            if (!privateCorporate && !publicProfitabilityPolicy) {
                if (facility.tier() > 0 && (DevelopedFactory.recipe(facility) != null || PowerPlantCatalog.forFacility(facility) != null)) {
                    int workers = assignedOrderWorkers(state, assigned, facility, forecast);
                    boolean hasWork = workers > 0;
                    int retainedWorkers = hasWork ? 0 : retainedIdleWorkers(state, assigned, forecast);
                    String reason = usesOrderStaffing(facility)
                            ? hasWork ? "ui.industry.operating.decision.order_backed_capacity"
                            : retainedWorkers > 0 ? "ui.industry.operating.decision.retaining_staff_for_short_idle"
                            : "ui.industry.operating.decision.no_order_backed_work"
                            : hasWork ? "ui.industry.operating.decision.assigned_capacity"
                            : "ui.industry.operating.decision.no_assigned_capacity";
                    decisions.put(facility.id(), new Decision(hasWork ? workers : retainedWorkers, hasWork,
                            reason, 0, 0, ProductionConstraints.inspect(state, assigned, forecast)));
                }
                continue;
            }
            if (PowerPlantCatalog.find(facility.applicationId()) != null) {
                boolean active = forecast.tariffs().containsKey(facility.planetId()) && PowerGenerationProcessor.environmentFactor(state.solarSystems(), facility) > 0;
                int requestedWorkers = active ? generatorWorkers.getOrDefault(facility.id(), 0) : 0;
                decisions.put(facility.id(), new Decision(requestedWorkers, active && requestedWorkers > 0,
                        active ? "Local electricity service" : "No available local electricity sales", 0, 0,
                        ProductionConstraints.inspect(state, facility, forecast)));
                continue;
            }
            var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
            if (hub == null || IndustryRecipeCatalog.find(facility.applicationId()) == null) continue;
            // Quote from installed capacity; FacilitySupplyPricing applies work/input limits once.
            // Passing the pre-staffed preview makes its reduced crew look like the installed base
            // and over-allocates fixed maintenance and capital to the smaller quote.
            Decision decision = fundedCapacityDecision(state, assigned, hub, forecast);
            if (!decision.operate()) {
                int retainedWorkers = retainedIdleWorkers(state, assigned, forecast);
                if (retainedWorkers > 0) decision = new Decision(retainedWorkers, false,
                        "ui.industry.operating.decision.retaining_staff_for_short_idle",
                        decision.expectedReceipts(), decision.requiredReceipts());
            }
            var constraints = new ArrayList<>(ProductionConstraints.inspect(state, assigned, forecast));
            if (!decision.operate() && decision.requiredReceipts() > decision.expectedReceipts())
                constraints.add(new ProductionConstraints.Constraint("Funded demand", "credits/day", decision.requiredReceipts(), decision.expectedReceipts()));
            decisions.put(facility.id(), new Decision(decision.requestedWorkers(), decision.operate(), decision.reason(),
                    decision.expectedReceipts(), decision.requiredReceipts(), constraints));
        }
        return state.toBuilder().businessLedger(state.businessLedger().withDecisions(decisions)).build();
    }

    private static Decision fundedCapacityDecision(GameState state, IndustrialFacility facility,
            com.spaceconquest.engine.CommercialHub hub, GridSupplyPricing.Forecast forecast) {
        int maximumWorkers = facility.allocatedWorkers();
        if (maximumWorkers <= 0) return noFundedWork();
        var full = estimateAtWorkers(state, facility, hub, forecast, maximumWorkers);
        int capacityPoints = OperatingCapacityPoints.forFacility(facility, maximumWorkers);
        if (full.funded()) return graduallyAdjustedDecision(state, facility, hub, forecast,
                maximumWorkers, capacityPoints, capacityPoints, full);
        if (hasOpenContract(state, facility) && full.requiredReceipts() > 0)
            return new Decision(maximumWorkers, true, "Fulfilling funded contract below cost-cover floor",
                    full.expectedReceipts(), full.requiredReceipts());
        if (capacityPoints <= 1) return unfundedEstimate(full);
        var estimates = new HashMap<Integer, ProfitEstimate>();
        int bestPoint = OperatingCapacityPoints.largestFundedPoint(capacityPoints, point ->
                estimates.computeIfAbsent(point, ignored -> estimateAtWorkers(state, facility, hub, forecast,
                        OperatingCapacityPoints.workersAtPoint(maximumWorkers, point, capacityPoints))).funded());
        if (bestPoint == 0) return unfundedEstimate(full);
        ProfitEstimate best = estimates.get(bestPoint);
        return graduallyAdjustedDecision(state, facility, hub, forecast, maximumWorkers,
                capacityPoints, bestPoint, best);
    }

    private static Decision graduallyAdjustedDecision(GameState state, IndustrialFacility facility,
            com.spaceconquest.engine.CommercialHub hub, GridSupplyPricing.Forecast forecast,
            int maximumWorkers, int capacityPoints, int desiredPoint, ProfitEstimate desiredEstimate) {
        var previous = state.businessLedger().operatingDecisions().get(facility.id());
        if (previous == null) return decisionForPoint(maximumWorkers, capacityPoints, desiredPoint, desiredEstimate);
        int previousPoint = previous.operate()
                ? OperatingCapacityPoints.pointAtOrBelowWorkers(maximumWorkers,
                        previous.requestedWorkers(), capacityPoints)
                : 0;
        int selectedPoint = OperatingCapacityPoints.stepToward(previousPoint, desiredPoint);
        if (selectedPoint <= 0) return unfundedEstimate(desiredEstimate);
        if (selectedPoint == desiredPoint)
            return decisionForPoint(maximumWorkers, capacityPoints, desiredPoint, desiredEstimate);
        int workers = OperatingCapacityPoints.workersAtPoint(maximumWorkers, selectedPoint, capacityPoints);
        ProfitEstimate selectedEstimate = estimateAtWorkers(state, facility, hub, forecast, workers);
        if (!selectedEstimate.funded())
            return decisionForPoint(maximumWorkers, capacityPoints, desiredPoint, desiredEstimate);
        return decisionForPoint(maximumWorkers, capacityPoints, selectedPoint, selectedEstimate);
    }

    private static Decision decisionForPoint(int maximumWorkers, int capacityPoints,
            int point, ProfitEstimate estimate) {
        int workers = OperatingCapacityPoints.workersAtPoint(maximumWorkers, point, capacityPoints);
        return decision(workers, estimate, point >= capacityPoints);
    }

    private static ProfitEstimate estimateAtWorkers(GameState state, IndustrialFacility facility,
            com.spaceconquest.engine.CommercialHub hub, GridSupplyPricing.Forecast forecast, int workers) {
        var offers = FacilitySupplyPricing.offersAtWorkerLimit(state, hub,
                forecast.tariffs().getOrDefault(hub.entityId(), .02), plannedEnergyKwh(forecast),
                facility.id(), workers);
        var marketAccount = state.marketAccounts().stream().filter(account -> account.hubId().equals(hub.id()))
                .findFirst().orElse(null);
        double demandCredit = MarketCreditPolicy.availableDemandBasketCredit(hub, marketAccount);
        double expected = 0;
        double required = 0;
        double operatingCosts = 0;
        double spot = 0;
        double projectedCropReceipts = 0;
        double creditBackedSpot = 0;
        for (var offer : offers) {
            operatingCosts += offer.operatingCosts();
            required += SupplyPricingPolicy.current().costCoveringReceipts(
                    offer.operatingCosts(), offer.capitalReserve(), offer.profitTaxRate());
            var committed = committedContractSales(state, facility, offer.materialId(), offer.quantityKg(),
                    offer.deliveryDays());
            expected += committed.receipts();
            double remaining = committed.remainingKg();
            var order = hub.activeOrders().get(offer.materialId());
            var recipe = IndustryRecipeCatalog.find(facility.applicationId());
            double wanted = order == null || recipe == null ? 0
                    : FactoryStaffing.replenishmentKg(state, facility, recipe, hub, offer.materialId(), null);
            if (order == null) continue;
            double quantity = Math.min(remaining, wanted);
            double wholesalePrice = order.pricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE;
            double materialSpot = quantity * wholesalePrice;
            spot += materialSpot;
            double materialCredit = MarketCreditPolicy.availableSupplierCredit(hub, marketAccount,
                    offer.materialId(), wholesalePrice);
            double financed = Math.min(demandCredit, Math.min(materialSpot, materialCredit));
            creditBackedSpot += financed;
            demandCredit -= financed;
            if (recipe != null && recipe.farming() != null && order.demandKg() > 0
                    && order.supplyKg() < com.spaceconquest.engine.market.MarketStockpilePolicy
                    .targetStockKg(order, recipe.farming().growingDays())) {
                double likelyDailySales = Math.min(remaining, order.demandKg());
                projectedCropReceipts += Math.max(0, likelyDailySales - quantity) * wholesalePrice;
            }
        }
        double buyerCash = marketAccount == null ? 0 : marketAccount.unsettledSalesCredits();
        expected += Math.min(spot, buyerCash + creditBackedSpot) + projectedCropReceipts;
        return new ProfitEstimate(expected, required, operatingCosts);
    }

    private static ContractSales committedContractSales(GameState state, IndustrialFacility facility,
            String materialId, double offeredKg, double deliveryDays) {
        double remaining = offeredKg;
        double receipts = 0;
        for (var contract : state.businessLedger().contracts()) {
            if (!contract.openAt(state.turn()) || !contract.facilityId().equals(facility.id())
                    || !contract.supplierOwnerId().equals(facility.ownerEntityId())
                    || !contract.materialId().equals(materialId)) continue;
            double committed = Math.min(remaining, contract.remainingKg() / Math.max(1.0, deliveryDays));
            receipts += committed * contract.pricePerKg();
            remaining -= committed;
        }
        return new ContractSales(receipts, remaining);
    }

    private static boolean hasOpenContract(GameState state, IndustrialFacility facility) {
        return state.businessLedger().contracts().stream().anyMatch(contract -> contract.openAt(state.turn())
                && contract.facilityId().equals(facility.id())
                && contract.supplierOwnerId().equals(facility.ownerEntityId()));
    }

    private static Decision decision(int workers, ProfitEstimate estimate, boolean fullCapacity) {
        if (estimate.expectedReceipts() + 1e-7 < estimate.requiredReceipts())
            return new Decision(workers, true, "Operating costs covered with partial capital recovery",
                    estimate.expectedReceipts(), estimate.requiredReceipts());
        return new Decision(workers, true, fullCapacity ? "Funded cost-covering work"
                : "Reduced to funded cost-covering capacity", estimate.expectedReceipts(), estimate.requiredReceipts());
    }

    private static Decision unfundedEstimate(ProfitEstimate estimate) {
        if (estimate.requiredReceipts() <= 0) return noFundedWork();
        return new Decision(0, false, "Expected receipts do not cover costs, tax and replacement",
                estimate.expectedReceipts(), estimate.requiredReceipts());
    }

    private static Decision noFundedWork() {
        return new Decision(0, false, "No funded cost-covering demand or available inputs", 0, 0);
    }

    private static int retainedIdleWorkers(GameState state, IndustrialFacility facility,
                                          GridSupplyPricing.Forecast forecast) {
        if (!usesOrderStaffing(facility)) return 0;
        var recipe = DevelopedFactory.recipe(facility);
        if (recipe == null || recipe.work() == null) return 0;
        String empireId = policyEmpireId(state, facility);
        double idleWindow = EmpirePolicyCatalog.selectedValue(state, empireId, "factory_idle_staffing",
                "maximumIdleDays", 0);
        double retainedFraction = EmpirePolicyCatalog.selectedValue(state, empireId, "factory_idle_staffing",
                "maximumRetainedWorkforceFraction", 0);
        if (idleWindow <= 0 || retainedFraction <= 0) return 0;
        var account = state.industryAccounts().stream().filter(value -> value.facilityId().equals(facility.id()))
                .findFirst().orElse(null);
        if (account == null || account.paidWorkers() <= 0) return 0;
        var hub = FacilityMarketAccess.hub(state, facility);
        double idleDays = FactoryStaffing.expectedIdleDays(state, facility, recipe, hub);
        if (!Double.isFinite(idleDays) || idleDays >= idleWindow) return 0;
        double retainedShare = retainedFraction * (1 - idleDays / idleWindow);
        int retentionCap = (int) Math.ceil(facility.allocatedWorkers() * retainedShare);
        int retained = Math.min(account.paidWorkers(), Math.max(0, retentionCap));
        if (retained <= 0) return 0;
        double availableKwh = plannedEnergyKwh(forecast, facility.id());
        double requiredKwh = ProductionWork.quote(state, facility, retained).energyKwh();
        return availableKwh + Math.max(1e-7, requiredKwh * 1e-9) >= requiredKwh ? retained : 0;
    }

    private static Map<String, Double> plannedEnergyKwh(GridSupplyPricing.Forecast forecast) {
        if (forecast.priceSignalEnergyKwh().isEmpty()) return forecast.productionEnergyKwh();
        var planned = new HashMap<String, Double>(forecast.productionEnergyKwh());
        planned.putAll(forecast.priceSignalEnergyKwh());
        return Map.copyOf(planned);
    }

    private static double plannedEnergyKwh(GridSupplyPricing.Forecast forecast, String facilityId) {
        return forecast.priceSignalEnergyKwh().getOrDefault(facilityId,
                forecast.productionEnergyKwh().getOrDefault(facilityId, 0.0));
    }

    private static String policyEmpireId(GameState state, IndustrialFacility facility) {
        if (!IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) return facility.ownerEntityId();
        return state.corporations().stream().filter(corporation -> corporation.id().equals(facility.ownerEntityId()))
                .map(com.spaceconquest.engine.Corporation::empireId).filter(Objects::nonNull).findFirst().orElse("");
    }
    private static int assignedOrderWorkers(GameState state, IndustrialFacility assigned,
                                            IndustrialFacility resolved, GridSupplyPricing.Forecast forecast) {
        if (!usesOrderStaffing(resolved)) return Math.max(0, resolved.allocatedWorkers());
        int workers = Math.max(0, FactoryStaffing.forAvailableWork(state, assigned,
                plannedEnergyKwh(forecast, assigned.id())).allocatedWorkers());
        var recipe = DevelopedFactory.recipe(assigned);
        var hub = FacilityMarketAccess.hub(state, assigned);
        if (recipe == null || hub == null) return workers;
        double requested = FactoryStaffing.replenishmentBatches(state, assigned, recipe, hub);
        return workers > 0 && FactoryStaffing.belowMinimumCrewDemandWithSurplus(
                state, assigned, recipe, hub, requested)
                ? 0 : workers;
    }
    private static boolean usesOrderStaffing(IndustrialFacility facility) {
        var recipe = IndustryRecipeCatalog.find(facility.applicationId());
        var reserve = OperatingReservePolicy.forFacilityApplication(facility.applicationId());
        return recipe != null && recipe.work() != null
                && com.spaceconquest.engine.logistics.InfrastructureService.find(facility.applicationId()) == null
                && (reserve == null || reserve.infrastructureFundingShare() <= 0);
    }
    public static boolean allowed(GameState state, IndustrialFacility facility) {
        var decision = state.businessLedger().operatingDecisions().get(facility.id());
        return decision == null || decision.operate();
    }
}
