package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.GameState;


/** Commodity factories hire for attainable replenishment; assigned public services keep their declared staffing. */
public final class FactoryStaffing {
    private FactoryStaffing() {}
    public static IndustrialFacility forAvailableWork(GameState state, IndustrialFacility facility, double availableKwh) {
        return forAvailableWork(state, facility, availableKwh, null);
    }
    public static IndustrialFacility forAvailableWork(GameState state, IndustrialFacility facility, double availableKwh, String requestedMaterial) {
        return forAvailableWork(state, facility, availableKwh, requestedMaterial, null);
    }
    public static IndustrialFacility forAvailableWork(GameState state, IndustrialFacility facility, double availableKwh,
                                                       String requestedMaterial,
                                                       IndustryRecipeCatalog.FacilityPlan resolvedPlan) {
        var policy = OperatingReservePolicy.forApplication(facility.applicationId());
        if (IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                || ProductionWork.definition(facility.applicationId()) == null
                || IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType()) && policy != null
                && policy.infrastructureFundingShare() > 0) return facility;
        var facilityPlan = resolvedPlan == null
                ? IndustryRecipeCatalog.planForFacility(state, facility) : resolvedPlan;
        var recipe = facilityPlan.recipe();
        var quote = ProductionWork.quote(state, facility, facility.allocatedWorkers(), facilityPlan);
        double batches = Math.min(quote.batchesPerDay(), Math.max(0, availableKwh)
                / ProductionWork.definition(facilityPlan).energyKwhPerBatch());
        var hub = FacilityMarketAccess.hub(state, facility);
        batches = Math.min(batches, marketInputBatches(recipe, batches, hub));
        batches = Math.min(batches, ProcessInput.maximumBatches(state, facility.planetId(), recipe.inputSources(), state.geologicalDeposits()));
        batches = Math.min(batches, FactoryOutputStorage.maximumBatches(state, facility, recipe));
        batches = Math.min(batches, replenishmentBatches(state, facility, recipe, hub, requestedMaterial));
        var equipment = facility.productionEquipment();
        double workFraction = batches <= 0 ? 0 : batches * quote.requiredWorkPerBatch()
                / (equipment.ratedWorkPerDay() * facility.getEffectiveThroughputMultiplier());
        double operators = equipment.autonomousFraction() >= 1 || workFraction <= equipment.autonomousFraction() ? 0
                : (workFraction - equipment.autonomousFraction()) / (1 - equipment.autonomousFraction())
                * equipment.referenceCrew() / Math.max(1e-9, equipment.operatorSkill());
        int workers = (int) Math.min(facility.allocatedWorkers(), Math.ceil(Math.max(0, operators) - 1e-9));
        return new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(),
                facility.ownershipType(), facility.tier(), workers, facility.workerProfessionId(), facility.isUndergoingExpansion(),
                facility.expansionProgress(), equipment);
    }

    public static double replenishmentBatches(GameState state, IndustrialFacility facility,
            IndustryRecipeCatalog.Recipe recipe, com.spaceconquest.engine.CommercialHub hub) {
        return replenishmentBatches(state, facility, recipe, hub, null);
    }

    private static double marketInputBatches(IndustryRecipeCatalog.Recipe recipe, double requested,
                                              com.spaceconquest.engine.CommercialHub hub) {
        if (hub == null) return 0;
        return MaterialGradePolicy.planMarketInputs(recipe.inputsKg(), requested,
                MaterialGradePolicy.marketStock(hub), MaterialGradePolicy.catalog()).batches();
    }
    public static double replenishmentBatches(GameState state, IndustrialFacility facility,
            IndustryRecipeCatalog.Recipe recipe, com.spaceconquest.engine.CommercialHub hub, String requestedMaterial) {
        var policy = OperatingReservePolicy.forApplication(facility.applicationId());
        if (IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()) || IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())
                && policy != null && policy.infrastructureFundingShare() > 0) return Double.POSITIVE_INFINITY;
        if (hub == null) return 0;
        double batches = 0;
        for (var output : recipe.outputsKg().entrySet()) {
            batches = Math.max(batches, replenishmentKg(state, facility, recipe, hub, output.getKey(), requestedMaterial) / output.getValue());
        }
        return batches;
    }
    public static double replenishmentKg(GameState state, IndustrialFacility facility, IndustryRecipeCatalog.Recipe recipe,
            com.spaceconquest.engine.CommercialHub hub, String id, String requestedMaterial) {
        var account = state.industryAccounts().stream().filter(a -> a.facilityId().equals(facility.id())).findFirst().orElse(null);
        var order = hub.activeOrders().get(id);
        double stock = order == null ? 0 : order.supplyKg();
        var target = hub.stockTargets().get(id);
        double demandHorizon = com.spaceconquest.engine.market.MarketStockpilePolicy.refillHorizonDays();
        double wanted = Math.max(0, (target == null ? (order == null ? 0 : order.demandKg() * demandHorizon)
                : target.targetStockKg()) - stock);
        double contracted = state.businessLedger().contracts().stream().filter(c -> c.openAt(state.turn())
                && c.facilityId().equals(facility.id()) && c.supplierOwnerId().equals(facility.ownerEntityId())
                && c.hubId().equals(hub.id()) && c.materialId().equals(id)).mapToDouble(c -> c.remainingKg()).sum();
        // A byproduct cannot drive production from empty storage alone, but real market demand still can.
        if (recipe.infrastructure() != null && recipe.infrastructure().byproductMaterialIds().contains(id)
                && !id.equals(requestedMaterial) && target == null && (order == null || order.demandKg() <= 0)) wanted = 0;
        double held = account == null ? 0 : account.unsoldStockKg().getOrDefault(id, 0.0)
                + account.pendingProduction().stream().mapToDouble(p -> p.outputsKg().getOrDefault(id, 0.0)).sum();
        return Math.max(0, Math.max(wanted, contracted) - held);
    }

    public static double replenishmentKg(GameState state, IndustrialFacility facility,
            IndustryRecipeCatalog.Recipe recipe, com.spaceconquest.engine.CommercialHub hub,
            String id, String requestedMaterial, IndustryAccount account, double contracted) {
        var order = hub.activeOrders().get(id);
        double stock = order == null ? 0 : order.supplyKg();
        var target = hub.stockTargets().get(id);
        double demandHorizon = com.spaceconquest.engine.market.MarketStockpilePolicy.refillHorizonDays();
        double wanted = Math.max(0, (target == null ? (order == null ? 0 : order.demandKg() * demandHorizon)
                : target.targetStockKg()) - stock);
        if (recipe.infrastructure() != null && recipe.infrastructure().byproductMaterialIds().contains(id)
                && !id.equals(requestedMaterial) && target == null && (order == null || order.demandKg() <= 0)) wanted = 0;
        double held = account == null ? 0 : account.unsoldStockKg().getOrDefault(id, 0.0)
                + account.pendingProduction().stream().mapToDouble(p -> p.outputsKg().getOrDefault(id, 0.0)).sum();
        return Math.max(0, Math.max(wanted, contracted) - held);
    }
}
