package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.market.MarketCreditPolicy;


/** Commodity factories hire for attainable replenishment; assigned public services keep their declared staffing. */
public final class FactoryStaffing {
    private FactoryStaffing() {}

    /** Counts the standing crop pipeline as inventory and reserves a market refill horizon after it. */
    public static double replenishmentHorizonDays(IndustryRecipeCatalog.Recipe recipe) {
        double horizon = com.spaceconquest.engine.market.MarketStockpilePolicy.refillHorizonDays();
        return recipe == null || recipe.farming() == null ? horizon
                : horizon + recipe.farming().growingDays();
    }

    public static double replenishmentTargetKg(com.spaceconquest.engine.CommercialHub hub,
                                               IndustryRecipeCatalog.Recipe recipe, String materialId) {
        if (hub == null) return 0;
        var explicit = hub.stockTargets().get(materialId);
        var order = hub.activeOrders().get(materialId);
        if (explicit != null) {
            double cropPipeline = recipe == null || recipe.farming() == null || order == null
                    ? 0 : Math.max(0, order.demandKg()) * recipe.farming().growingDays();
            return explicit.targetStockKg() + cropPipeline;
        }
        return order == null ? 0 : com.spaceconquest.engine.market.MarketStockpilePolicy
                .targetStockKg(order, replenishmentHorizonDays(recipe));
    }

    /** Estimates how long current output stock can satisfy demand before this line needs to restart. */
    public static double expectedIdleDays(GameState state, IndustrialFacility facility,
            IndustryRecipeCatalog.Recipe recipe, com.spaceconquest.engine.CommercialHub hub) {
        if (hub == null || recipe == null) return Double.NaN;
        var byproducts = recipe.infrastructure() == null ? java.util.Set.<String>of()
                : java.util.Set.copyOf(recipe.infrastructure().byproductMaterialIds());
        boolean hasPrimary = recipe.outputsKg().keySet().stream().anyMatch(id -> !byproducts.contains(id));
        boolean valuableByproducts = hasPrimary && byproductsCanDriveProduction(state, facility, recipe, hub, byproducts);
        double earliestNeed = Double.POSITIVE_INFINITY;
        boolean hasOutputDemand = false;
        for (var output : recipe.outputsKg().entrySet()) {
            if (hasPrimary && !valuableByproducts && byproducts.contains(output.getKey())) continue;
            var order = hub.activeOrders().get(output.getKey());
            if (order == null || order.demandKg() <= 0) continue;
            hasOutputDemand = true;
            double target = replenishmentTargetKg(hub, recipe, output.getKey());
            var account = state.industryAccounts().stream()
                    .filter(value -> value.facilityId().equals(facility.id())).findFirst().orElse(null);
            double heldOutput = account == null ? 0 : account.unsoldStockKg().getOrDefault(output.getKey(), 0.0)
                    + account.pendingProduction().stream()
                    .mapToDouble(batch -> batch.outputsKg().getOrDefault(output.getKey(), 0.0)).sum()
                    + cultivatedOutputKg(account, recipe, output.getKey());
            earliestNeed = Math.min(earliestNeed,
                    Math.max(0, order.supplyKg() + heldOutput - target) / order.demandKg());
        }
        return hasOutputDemand && earliestNeed <= 0 ? Double.NaN : earliestNeed;
    }
    public static IndustrialFacility forAvailableWork(GameState state, IndustrialFacility facility, double availableKwh) {
        return forAvailableWork(state, facility, availableKwh, null);
    }
    public static IndustrialFacility forAvailableWork(GameState state, IndustrialFacility facility, double availableKwh, String requestedMaterial) {
        return forAvailableWork(state, facility, availableKwh, requestedMaterial, null);
    }
    public static IndustrialFacility forAvailableWork(GameState state, IndustrialFacility facility, double availableKwh,
                                                       String requestedMaterial,
                                                       IndustryRecipeCatalog.FacilityPlan resolvedPlan) {
        if (IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())
                || ProductionWork.definition(facility.applicationId()) == null
                || IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())
                && OperatingReservePolicy.forFacilityApplication(facility.applicationId()).infrastructureFundingShare() > 0) return facility;
        var stockedInputs = facilityInputStock(state, facility);
        var facilityPlan = resolvedPlan == null
                ? IndustryRecipeCatalog.planForFacility(state, facility, stockedInputs) : resolvedPlan;
        var recipe = facilityPlan.recipe();
        var quote = ProductionWork.quote(state, facility, facility.allocatedWorkers(), facilityPlan);
        double batches = Math.min(quote.batchesPerDay(), Math.max(0, availableKwh)
                / ProductionWork.definition(facilityPlan).energyKwhPerBatch());
        var hub = FacilityMarketAccess.hub(state, facility);
        batches = Math.min(batches, marketInputBatches(state, facility, recipe, batches, hub, stockedInputs));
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

    /** Tiny demand pauses a line only while its output stock is already above target. */
    public static boolean belowMinimumCrewDemandWithSurplus(GameState state, IndustrialFacility facility,
            IndustryRecipeCatalog.Recipe recipe, com.spaceconquest.engine.CommercialHub hub, double batches) {
        if (Double.isFinite(batches) && batches > 0
                && demandSupportsMinimumCrew(state, facility, batches)) return false;
        double idleDays = expectedIdleDays(state, facility, recipe, hub);
        return Double.isFinite(idleDays) && idleDays > 0;
    }

    private static boolean demandSupportsMinimumCrew(GameState state, IndustrialFacility facility, double batches) {
        if (!Double.isFinite(batches) || batches <= 0) return false;
        double oneWorkerCapacity = ProductionWork.quote(state, facility, 1).batchesPerDay();
        return batches + Math.max(1e-9, oneWorkerCapacity * 1e-9) >= oneWorkerCapacity;
    }

    private static double marketInputBatches(GameState state, IndustrialFacility facility,
                                              IndustryRecipeCatalog.Recipe recipe, double requested,
                                              com.spaceconquest.engine.CommercialHub hub,
                                              java.util.Map<String, Double> heldInputs) {
        if (hub == null) return 0;
        var available = MaterialGradePolicy.includeHeldStock(
                MaterialGradePolicy.marketStock(state, facility, hub), heldInputs, (id, kg) -> 0);
        return MaterialGradePolicy.planMarketInputs(recipe.requiredInputsKg(), requested,
                available, MaterialGradePolicy.catalog()).batches();
    }

    private static java.util.Map<String, Double> facilityInputStock(GameState state, IndustrialFacility facility) {
        return state.industryAccounts().stream().filter(account -> account.facilityId().equals(facility.id()))
                .findFirst().map(IndustryAccount::inputStockKg).orElse(java.util.Map.of());
    }
    public static double replenishmentBatches(GameState state, IndustrialFacility facility,
            IndustryRecipeCatalog.Recipe recipe, com.spaceconquest.engine.CommercialHub hub, String requestedMaterial) {
        if (IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()) || IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())
                && OperatingReservePolicy.forFacilityApplication(facility.applicationId()).infrastructureFundingShare() > 0)
            return Double.POSITIVE_INFINITY;
        if (hub == null) return 0;
        double primaryBatches = Double.POSITIVE_INFINITY;
        double saleableByproductBatches = 0;
        double requestedByproductBatches = 0;
        double allByproductBatches = Double.POSITIVE_INFINITY;
        var byproducts = recipe.infrastructure() == null ? java.util.Set.<String>of()
                : java.util.Set.copyOf(recipe.infrastructure().byproductMaterialIds());
        boolean hasPrimaryOutput = recipe.outputsKg().keySet().stream().anyMatch(id -> !byproducts.contains(id));
        boolean valuableByproducts = hasPrimaryOutput
                && byproductsCanDriveProduction(state, facility, recipe, hub, byproducts);
        for (var output : recipe.outputsKg().entrySet()) {
            double needed = replenishmentKg(state, facility, recipe, hub, output.getKey(), requestedMaterial)
                    / output.getValue();
            if (!byproducts.contains(output.getKey())) {
                primaryBatches = Math.min(primaryBatches, needed);
            } else {
                allByproductBatches = Math.min(allByproductBatches, needed);
                if (output.getKey().equals(requestedMaterial)) requestedByproductBatches = needed;
                if (valuableByproducts) saleableByproductBatches = Math.max(saleableByproductBatches, needed);
            }
        }
        if (!hasPrimaryOutput) return Double.isFinite(allByproductBatches) ? allByproductBatches : 0;
        if (primaryBatches > 0) return primaryBatches;
        return Math.max(saleableByproductBatches, requestedByproductBatches);
    }

    private static boolean byproductsCanDriveProduction(GameState state, IndustrialFacility facility,
            IndustryRecipeCatalog.Recipe recipe, com.spaceconquest.engine.CommercialHub hub,
            java.util.Set<String> byproducts) {
        double primaryMass = 0;
        double primaryValue = 0;
        for (var output : recipe.outputsKg().entrySet()) {
            if (byproducts.contains(output.getKey())) continue;
            double price = com.spaceconquest.engine.market.OrePricing.bidPrice(hub, output.getKey(),
                    OreAssay.standard(output.getKey()))
                    * MarketCreditPolicy.WHOLESALE_SHARE;
            primaryMass += output.getValue();
            primaryValue += output.getValue() * price;
        }
        double saleableByproductValue = 0;
        for (var output : recipe.outputsKg().entrySet()) {
            if (!byproducts.contains(output.getKey())) continue;
            double gap = replenishmentKg(state, facility, recipe, hub, output.getKey(), null);
            double saleableKg = Math.min(output.getValue(), gap);
            if (saleableKg <= 0) continue;
            double price = com.spaceconquest.engine.market.OrePricing.bidPrice(hub, output.getKey(),
                    OreAssay.standard(output.getKey()))
                    * MarketCreditPolicy.WHOLESALE_SHARE;
            saleableByproductValue += saleableKg * price;
        }
        // A small, expensive residue must not win on unit price alone and pull a bulk line.
        return saleableByproductValue > 0 && primaryMass > 0 && saleableByproductValue > primaryValue;
    }
    public static double replenishmentKg(GameState state, IndustrialFacility facility, IndustryRecipeCatalog.Recipe recipe,
            com.spaceconquest.engine.CommercialHub hub, String id, String requestedMaterial) {
        var account = state.industryAccounts().stream().filter(a -> a.facilityId().equals(facility.id())).findFirst().orElse(null);
        var order = hub.activeOrders().get(id);
        var target = hub.stockTargets().get(id);
        double contracted = state.businessLedger().contracts().stream().filter(c -> c.openAt(state.turn())
                && c.facilityId().equals(facility.id()) && c.supplierOwnerId().equals(facility.ownerEntityId())
                && c.hubId().equals(hub.id()) && c.materialId().equals(id)).mapToDouble(c -> c.remainingKg()).sum();
        if (recipe.infrastructure() != null && recipe.infrastructure().byproductMaterialIds().contains(id)
                && !id.equals(requestedMaterial) && target == null && (order == null || order.demandKg() <= 0)) return 0;
        double directFlowNeed = directFlowNeed(state, recipe, hub, id, account);
        if (!Double.isNaN(directFlowNeed)) return Math.max(directFlowNeed,
                Math.max(0, contracted - heldOutputKg(account, recipe, id)));
        double stock = order == null ? 0 : Math.max(0, order.supplyKg());
        double targetKg = replenishmentTargetKg(hub, recipe, id);
        double held = heldOutputKg(account, recipe, id);
        double desiredRate = demandResponsiveOutputKg(order == null ? 0 : order.demandKg(),
                targetKg, stock + held);
        double contractNeed = Math.max(0, contracted - held);
        return Math.max(desiredRate, contractNeed);
    }

    public static double replenishmentKg(GameState state, IndustrialFacility facility,
            IndustryRecipeCatalog.Recipe recipe, com.spaceconquest.engine.CommercialHub hub,
            String id, String requestedMaterial, IndustryAccount account, double contracted) {
        var order = hub.activeOrders().get(id);
        double stock = order == null ? 0 : order.supplyKg();
        var target = hub.stockTargets().get(id);
        if (recipe.infrastructure() != null && recipe.infrastructure().byproductMaterialIds().contains(id)
                && !id.equals(requestedMaterial) && target == null && (order == null || order.demandKg() <= 0)) return 0;
        double directFlowNeed = directFlowNeed(state, recipe, hub, id, account);
        if (!Double.isNaN(directFlowNeed)) return Math.max(directFlowNeed, Math.max(0, contracted - heldOutputKg(account, recipe, id)));
        double targetKg = replenishmentTargetKg(hub, recipe, id);
        double held = heldOutputKg(account, recipe, id);
        double desiredRate = demandResponsiveOutputKg(order == null ? 0 : order.demandKg(),
                targetKg, stock + held);
        double contractNeed = Math.max(0, contracted - held);
        return Math.max(desiredRate, contractNeed);
    }

    private static double directFlowNeed(GameState state, IndustryRecipeCatalog.Recipe recipe,
            com.spaceconquest.engine.CommercialHub hub, String materialId, IndustryAccount account) {
        if (!com.spaceconquest.engine.market.MarketStoragePolicy.surfaceWaterOnDemand(state, hub.entityId())
                || recipe.outputsKg().containsKey(materialId)
                || recipe.inputSources().stream().noneMatch(input -> input.source()
                == ProcessInput.Source.SURFACE_LIQUID_WATER && materialId.equals(input.materialId())))
            return Double.NaN;
        var order = hub.activeOrders().get(materialId);
        if (order == null) return 0;
        double held = heldOutputKg(account, recipe, materialId);
        return Math.max(0, order.demandKg() - order.supplyKg() - held);
    }

    private static double heldOutputKg(IndustryAccount account,
            IndustryRecipeCatalog.Recipe recipe, String materialId) {
        if (account == null) return 0;
        return account.unsoldStockKg().getOrDefault(materialId, 0.0)
                + account.pendingProduction().stream().mapToDouble(batch ->
                        batch.outputsKg().getOrDefault(materialId, 0.0)).sum()
                + cultivatedOutputKg(account, recipe, materialId);
    }

    static double demandResponsiveOutputKg(double demandKgPerDay, double targetStockKg,
                                           double marketStockKg) {
        double demand = Double.isFinite(demandKgPerDay) ? Math.max(0, demandKgPerDay) : 0;
        if (!Double.isFinite(targetStockKg) || targetStockKg <= 0) return demand;
        double stock = Math.max(0, marketStockKg);
        if (demand <= 0) {
            double fillFraction = Math.max(0, 1 - stock / targetStockKg);
            return targetStockKg / com.spaceconquest.engine.market.MarketStockpilePolicy.refillHorizonDays()
                    * fillFraction;
        }
        // MarketDemandProcessor has already added a proportional stock refill to
        // order demand while inventory is below target. Applying a second fill
        // multiplier here double-counts that refill and creates persistent
        // overproduction. Only reduce demand-responsive output when stock is
        // above its target so the excess can drain gradually.
        double rate = stock >= targetStockKg ? targetStockKg / Math.max(targetStockKg, stock) : 1.0;
        return demand * Math.max(0, rate);
    }

    private static double cultivatedOutputKg(IndustryAccount account,
            IndustryRecipeCatalog.Recipe recipe, String materialId) {
        if (account == null || recipe == null || recipe.farming() == null) return 0;
        return account.farmingState().expectedOutputBatches() * recipe.outputsKg().getOrDefault(materialId, 0.0);
    }
}
