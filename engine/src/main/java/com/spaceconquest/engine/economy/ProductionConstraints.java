package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.FacilitySupplyPricing;
import java.util.*;

/** Measured pre-hiring constraints against allocated capacity, not mutually exclusive failure causes. */
public final class ProductionConstraints {
    public record Constraint(String kind, String resource, double required, double available) {
        public Constraint {
            if (kind == null || resource == null || !Double.isFinite(required) || required < 0
                    || !Double.isFinite(available) || available < 0) throw new IllegalArgumentException("Invalid production constraint");
        }
    }
    private ProductionConstraints() {}
    public static List<Constraint> inspect(GameState state, IndustrialFacility facility, GridSupplyPricing.Forecast forecast) {
        var result = new ArrayList<Constraint>();
        var owner = EconomicOwnership.empireFor(state, facility.ownerEntityId());
        var facilityPlan = IndustryRecipeCatalog.planForFacility(state, facility);
        var recipe = facilityPlan.recipe();
        if (recipe == null) return generator(state, facility);
        if (!IndustryRecipeCatalog.isUnlocked(state, facility, owner)) result.add(new Constraint("Research", facility.applicationId(), 1, 0));
        if (facility.tier() < recipe.minTier())
            result.add(new Constraint("Manufacturing capacity", facility.applicationId(), recipe.minTier(), Math.max(0, facility.tier())));
        else if (!FacilityManufacturingCapacity.canOperate(state, facility))
            result.add(new Constraint("Manufacturing capacity", facility.applicationId(), 1, 0));
        var hub = FacilityMarketAccess.hub(state, facility);
        if (hub == null) { result.add(new Constraint("Local marketplace", facility.planetId(), 1, 0)); return List.copyOf(result); }
        double batches;
        double energy;
        if (ProductionWork.definition(facility.applicationId()) != null) {
            var quote = ProductionWork.quote(state, facility, facility.allocatedWorkers(), facilityPlan);
            batches = quote.batchesPerDay(); energy = quote.energyKwh();
            if (!quote.blocker().isEmpty()) result.add(new Constraint("Work or site", quote.blocker(), 1, 0));
        } else {
            batches = Math.max(0, facility.allocatedWorkers()) * facility.getEffectiveThroughputMultiplier()
                    * (owner == null ? 1 : recipe.technologyMultiplier(owner)) / recipe.workersPerBatch();
            energy = PowerProcessor.requestedIndustryKw(facility, facility.allocatedWorkers()) * 24;
        }
        var materialCatalog = MaterialGradePolicy.catalog();
        var marketStock = MaterialGradePolicy.marketStock(state, facility, hub);
        var inputPlan = MaterialGradePolicy.planMarketInputs(recipe.inputsKg(), batches, marketStock, materialCatalog);
        var shortfalls = MaterialGradePolicy.marketShortfallsKg(recipe.inputsKg(), batches, marketStock, materialCatalog);
        shortfalls.forEach((material, missing) -> add(result, "Material", material,
                recipe.inputsKg().get(material) * batches, recipe.inputsKg().get(material) * batches - missing));
        double supportedBatches = Math.min(batches, inputPlan.batches());
        var deposits = ProcessInput.indexForState(state);
        for (var input : recipe.inputSources()) if (input.source() == ProcessInput.Source.DEPOSIT) {
            double available = deposits.availableKg(facility.planetId(), input.materialId());
            add(result, "Deposit", input.materialId(), batches * input.kgPerBatch(), available);
            supportedBatches = Math.min(supportedBatches, available / input.kgPerBatch());
        }
        double inputCostPerBatch = inputPlan.batches() <= 0 ? 0
                : inputPlan.costCredits() / inputPlan.batches();
        double inputs = inputCostPerBatch * supportedBatches;
        // Input-aware grid requests shrink before dispatch; absent inputs are not evidence of a power shortage.
        add(result, "Electricity", "kWh", batches <= 0 ? 0 : energy * supportedBatches / batches,
                forecast.productionEnergyKwh().getOrDefault(facility.id(), 0.0));
        double payroll = facility.allocatedWorkers() * Profession.getBaseWageForProfession(facility.workerProfessionId());
        double cost = inputs + payroll + FacilitySupplyPricing.declaredMaintenance(facility)
                + energy * forecast.tariffs().getOrDefault(facility.planetId(), .02);
        if (!IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()))
            add(result, "Working capital", "credits", cost, FacilitySupplyPricing.cash(state, facility));
        double output = recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum() * batches;
        add(result, "Market storage", "kg", output,
                com.spaceconquest.engine.market.MarketStoragePolicy.availableKg(state, hub));
        return List.copyOf(result);
    }
    private static void add(List<Constraint> result, String kind, String resource, double required, double available) {
        if (required > 0 && available + required * 1e-9 < required)
            result.add(new Constraint(kind, resource, required, Math.max(0, available)));
    }
    private static List<Constraint> generator(GameState state, IndustrialFacility facility) {
        var plant = PowerPlantCatalog.forFacility(facility);
        if (plant == null) return List.of();
        var result = new ArrayList<Constraint>();
        var owner = EconomicOwnership.empireFor(state, facility.ownerEntityId());
        if (owner == null || !owner.unlockedTechIds().contains("electricity") || !owner.unlockedTechIds().contains(plant.requiredTechnology())
                || !com.spaceconquest.engine.technology.ApplicationProduction.isAvailable(owner, facility.applicationId()))
            result.add(new Constraint("Research", facility.applicationId(), 1, 0));
        if (facility.tier() <= 0 || !FacilityManufacturingCapacity.canOperate(state, facility))
            result.add(new Constraint("Manufacturing capacity", facility.applicationId(), 1, 0));
        double environment = PowerGenerationProcessor.environmentFactor(state.solarSystems(), facility);
        if (environment <= 0) result.add(new Constraint("Generator environment", facility.applicationId(), 1, 0));
        var hub = FacilityMarketAccess.hub(state, facility);
        double scale = GenerationCapacity.scale(facility, plant, facility.allocatedWorkers());
        var fuel = hub == null || plant.fuelMaterialId() == null ? null : hub.activeOrders().get(plant.fuelMaterialId());
        double fuelKg = plant.fuelKgPerTierDay() * scale;
        if (plant.fuelMaterialId() != null) add(result, "Rated generator fuel", plant.fuelMaterialId(), fuelKg, fuel == null ? 0 : fuel.supplyKg());
        double fuelPrice = fuel == null || hub == null ? 0 : com.spaceconquest.engine.market.MarketTariffPolicy
                .quote(state, hub, facility.ownerEntityId(), fuel.pricePerKg(),
                        IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())).totalPricePerKg();
        double cost = facility.allocatedWorkers() * Profession.getBaseWageForProfession(facility.workerProfessionId())
                + FacilitySupplyPricing.declaredMaintenance(facility) + fuelKg * Math.max(0, fuelPrice);
        if (!IndustrialFacility.HIVE_GRID.equals(facility.ownershipType()))
            add(result, "Rated generator funding", "credits", cost, FacilitySupplyPricing.cash(state, facility));
        return List.copyOf(result);
    }
}
