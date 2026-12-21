package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.MarketProcessor;
import java.util.*;

/** Reserves a declared share of existing infrastructure appropriations before public administration hires. */
public final class PublicIndustryFunding {
    private PublicIndustryFunding() {}
    public static double reserved(GameState state, SystemEconomy economy) {
        if (economy == null) return 0;
        var bodies = new HashSet<String>();
        state.solarSystems().stream().filter(s -> s.id().equals(economy.systemId())).forEach(s -> s.planets().forEach(p -> {
            bodies.add(p.id()); p.moons().forEach(m -> bodies.add(m.id()));
        }));
        var shares = new HashMap<String, Double>();
        for (var facility : state.industrialFacilities()) {
            if (!bodies.contains(facility.planetId()) || !economy.empireId().equals(facility.ownerEntityId())
                    || !IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) continue;
            var account = state.industryAccounts().stream().filter(a -> a.facilityId().equals(facility.id())).findFirst().orElse(null);
            if (account == null || !account.publicSubsidyEnabled()) continue;
            var policy = OperatingReservePolicy.forFacilityApplication(facility.applicationId());
            if (policy == null || policy.infrastructureFundingShare() <= 0) continue;
            shares.put(facility.applicationId(), policy.infrastructureFundingShare());
        }
        double budget = economy.sectorBudget(state, "infrastructure");
        return Math.max(0, budget)
                * Math.min(1, shares.values().stream().mapToDouble(Double::doubleValue).sum());
    }
    static double request(GameState state, IndustrialFacility facility, IndustryAccount account,
            Map<String, Double> freightRatesByBody) {
        var policy = OperatingReservePolicy.forFacilityApplication(facility.applicationId());
        if (policy == null || policy.infrastructureFundingShare() <= 0) return 0;
        var recipe = IndustryRecipeCatalog.forFacility(state, facility); if (recipe == null) return 0;
        double batches = Math.min(ProductionWork.quote(state, facility, facility.allocatedWorkers()).batchesPerDay(),
                FactoryOutputStorage.maximumBatches(state, facility, recipe));
        var hub = com.spaceconquest.engine.industry.FacilityMarketAccess.hub(state, facility);
        boolean hive = IndustrialFacility.HIVE_GRID.equals(facility.ownershipType());
        double inputs = recipe.inputsKg().entrySet().stream().mapToDouble(e -> {
            var order = hub == null ? null : hub.activeOrders().get(e.getKey());
            if (order == null) return e.getValue() * MarketProcessor.basePricePerKg(e.getKey());
            return e.getValue() * com.spaceconquest.engine.market.MarketTariffPolicy.quote(
                    state, hub, facility.ownerEntityId(), order.pricePerKg(), hive).totalPricePerKg();
        }).sum() * batches;
        double power = account.powerCostsCredits();
        double services = FactoryServicePurchasePolicy.baselineCostCredits(ServiceCategoryPolicy.load(),
                facility.applicationId(), facility.allocatedWorkers());
        double freight = inputs * freightRatesByBody.getOrDefault(facility.planetId(), 0.0);
        double daily = inputs + freight + power
                + FacilityPayroll.dailyCostCredits(facility, facility.allocatedWorkers())
                + services + OperatingReservePolicy.maintenance(facility);
        return Math.max(0, Math.min(policy.maximumCashCredits(), daily * policy.targetDays()) - account.operatingCashCredits());
    }
}
