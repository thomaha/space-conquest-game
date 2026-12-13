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
    public static GameState prepare(GameState state) {
        return prepare(state, GridSupplyPricing.forecast(state));
    }
    public static GameState prepare(GameState state, GridSupplyPricing.Forecast forecast) {
        var decisions = new HashMap<String, Decision>();
        for (var assigned : state.industrialFacilities()) {
            boolean privateCorporate = IndustrialFacility.PRIVATE_CORPORATE.equals(assigned.ownershipType());
            boolean publicProfitabilityPolicy = IndustrialFacility.PUBLIC_STATE.equals(assigned.ownershipType())
                    && EmpirePolicyCatalog.selectedEffect(state, assigned.ownerEntityId(),
                    "state_industry_operation", "require_funded_profitability");
            var facility = privateCorporate || publicProfitabilityPolicy
                    ? FactoryStaffing.forAvailableWork(state, assigned,
                            forecast.productionEnergyKwh().getOrDefault(assigned.id(), 0.0))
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
                            reason,
                            0, 0, ProductionConstraints.inspect(state, assigned, forecast)));
                }
                continue;
            }
            if (PowerPlantCatalog.find(facility.applicationId()) != null) {
                boolean active = forecast.tariffs().containsKey(facility.planetId()) && PowerGenerationProcessor.environmentFactor(state.solarSystems(), facility) > 0;
                decisions.put(facility.id(), new Decision(active ? facility.allocatedWorkers() : 0, active,
                        active ? "Local electricity service" : "No available local electricity sales", 0, 0,
                        ProductionConstraints.inspect(state, facility, forecast)));
                continue;
            }
            var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
            if (hub == null || IndustryRecipeCatalog.find(facility.applicationId()) == null) continue;
            Decision decision = new Decision(0, false, "No funded profitable demand or available inputs", 0, 0);
            Decision committedWork = null;
            for (int divisor : new int[]{1, 2, 4}) {
                int workers = facility.allocatedWorkers() / divisor;
                var preview = new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(),
                        facility.ownershipType(), facility.tier(), workers, facility.workerProfessionId(), facility.isUndergoingExpansion(),
                        facility.expansionProgress(), facility.productionEquipment());
                var quoteState = state.toBuilder().industrialFacilities(state.industrialFacilities().stream()
                        .map(f -> f.id().equals(facility.id()) ? preview : f).toList()).build();
                var offers = FacilitySupplyPricing.offers(quoteState, hub, forecast.tariffs().getOrDefault(hub.entityId(), .02), forecast.productionEnergyKwh(), facility.id());
                double expected = 0, required = 0, spot = 0, projectedCropReceipts = 0;
                var marketAccount = state.marketAccounts().stream().filter(account -> account.hubId().equals(hub.id()))
                        .findFirst().orElse(null);
                double demandCredit = MarketCreditPolicy.availableDemandBasketCredit(hub, marketAccount);
                double creditBackedSpot = 0;
                for (var offer : offers) {
                    required += offer.quantityKg() * offer.retailPricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE;
                    double remaining = offer.quantityKg();
                    for (var contract : state.businessLedger().contracts()) {
                        if (!contract.openAt(state.turn()) || !contract.facilityId().equals(facility.id())
                                || !contract.supplierOwnerId().equals(facility.ownerEntityId()) || !contract.materialId().equals(offer.materialId())) continue;
                        double committed = Math.min(remaining, contract.remainingKg() / Math.max(1, offer.deliveryDays()));
                        expected += committed * contract.pricePerKg(); remaining -= committed;
                    }
                    var order = hub.activeOrders().get(offer.materialId());
                    var recipe = IndustryRecipeCatalog.find(facility.applicationId());
                    double wanted = order == null || recipe == null ? 0
                            : FactoryStaffing.replenishmentKg(state, facility, recipe, hub, offer.materialId(), null);
                    if (order != null) {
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
                }
                double buyerCash = marketAccount == null ? 0 : marketAccount.unsettledSalesCredits();
                expected += Math.min(spot, buyerCash + creditBackedSpot) + projectedCropReceipts;
                if (divisor == 1 && required > 0 && state.businessLedger().contracts().stream().anyMatch(c -> c.openAt(state.turn())
                        && c.facilityId().equals(facility.id()) && c.supplierOwnerId().equals(facility.ownerEntityId())))
                    committedWork = new Decision(workers, true, "Fulfilling funded contract; current margin below target", expected, required);
                if (required > 0 && expected + Math.max(1e-7, required * 1e-9) >= required) {
                    decision = new Decision(workers, true, divisor == 1 ? "Funded target margin" : "Reduced to funded profitable capacity", expected, required);
                    break;
                }
                if (required > 0) decision = new Decision(0, false, "Expected receipts do not cover costs, tax and replacement", expected, required);
            }
            if (!decision.operate() && committedWork != null) decision = committedWork;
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
        double availableKwh = forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0);
        double requiredKwh = ProductionWork.quote(state, facility, retained).energyKwh();
        return availableKwh + Math.max(1e-7, requiredKwh * 1e-9) >= requiredKwh ? retained : 0;
    }
    private static String policyEmpireId(GameState state, IndustrialFacility facility) {
        if (!IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) return facility.ownerEntityId();
        return state.corporations().stream().filter(corporation -> corporation.id().equals(facility.ownerEntityId()))
                .map(com.spaceconquest.engine.Corporation::empireId).filter(Objects::nonNull).findFirst().orElse("");
    }
    private static int assignedOrderWorkers(GameState state, IndustrialFacility assigned,
                                            IndustrialFacility resolved, GridSupplyPricing.Forecast forecast) {
        if (!usesOrderStaffing(resolved)) return Math.max(0, resolved.allocatedWorkers());
        return Math.max(0, FactoryStaffing.forAvailableWork(state, assigned,
                forecast.productionEnergyKwh().getOrDefault(assigned.id(), 0.0)).allocatedWorkers());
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
