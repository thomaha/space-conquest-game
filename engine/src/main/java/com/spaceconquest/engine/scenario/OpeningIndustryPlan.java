package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;

/** Bounded supply-capacity planning; application IDs are selected only by scenario data. */
final class OpeningIndustryPlan {
    final OpeningIndustryDefinition definition;
    final GameState state;
    final Empire owner;
    final Planet body;
    final Map<String, Integer> units = new TreeMap<>();
    final Map<String, Double> plannedBatchesPerDay = new TreeMap<>();
    final Map<String, Double> dailyInputs = new TreeMap<>();
    final Map<String, Double> retainedDemand = new TreeMap<>();
    final Map<String, Double> residentSources = new TreeMap<>();

    OpeningIndustryPlan(OpeningIndustryDefinition definition, GameState state, Empire owner, Planet body) {
        this.definition = definition; this.state = state; this.owner = owner; this.body = body;
        residentNeeds();
        new TreeMap<>(definition.roots()).forEach((app, count) -> add(app, count, new HashSet<>()));
        var household = com.spaceconquest.engine.economy.HouseholdDemandPolicy.load().replacementResidents(body.id(), body.populations());
        var targets = new TreeMap<>(household.materialsKg());
        try {
            var races = DataModelLoader.loadRaces().stream().collect(java.util.stream.Collectors.toMap(Race::id, r -> r));
            targets.putAll(com.spaceconquest.engine.economy.HouseholdNeedsPolicy.load()
                    .residentFood(body.id(), body.populations(), state.householdAccounts(), races));
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        targets.forEach((id, kg) -> {
            if (!definition.householdProductionFractions().containsKey(id)) return;
            double target = kg * definition.householdProductionFractions().get(id);
            if (target <= 0) return;
            retainedDemand.merge(id, target, Double::sum);
            require(id, 0, new HashSet<>());
        });
        for (String material : definition.residentDemandMaterials()) require(material, 0, new HashSet<>());
        definition.residentWasteServices().forEach((app, feed) -> {
            double kg = residentSources.getOrDefault(feed, 0.0);
            if (kg <= 0) return;
            var recipe = DevelopmentKnowledge.definition(app).generation(1).recipe();
            double input = recipe.inputsKg().getOrDefault(feed, 0.0) * baseBatches(app);
            if (input <= 0) throw new IllegalArgumentException("Resident service does not consume its configured flow: " + app);
            int extra = (int) Math.ceil(kg * definition.residentServiceCapacityFactor() / input) - units.getOrDefault(app, 0);
            if (extra > 0) add(app, extra, new HashSet<>());
        });
        accountPlannedResidentDemandAtInstalledCapacity();
    }

    private void accountPlannedResidentDemandAtInstalledCapacity() {
        for (var entry : units.entrySet()) {
            var generation = DevelopmentKnowledge.definition(entry.getKey()).generation(1);
            var recipe = generation.recipe();
            if (recipe == null) continue;
            double installedCapacity = baseBatches(entry.getKey()) * entry.getValue();
            double alreadyPlanned = plannedBatchesPerDay.getOrDefault(entry.getKey(), 0.0);
            double unplannedCapacity = Math.max(0.0, installedCapacity - alreadyPlanned);
            if (unplannedCapacity <= 0.0) continue;
            recipe.inputsKg().forEach((material, kgPerBatch) -> {
                if (definition.residentDemandMaterials().contains(material))
                    retainedDemand.merge(material, kgPerBatch * unplannedCapacity
                            * definition.residentServiceCapacityFactor(), Double::sum);
            });
        }
        definition.residentDemandMaterials().forEach(material -> require(material, 0, new HashSet<>()));
    }

    private void residentNeeds() {
        var processor = new PopulationProcessor(); var water = com.spaceconquest.engine.economy.HouseholdWaterPolicy.load();
        try {
            var races = DataModelLoader.loadRaces().stream().collect(java.util.stream.Collectors.toMap(Race::id, r -> r));
            for (var population : body.populations()) {
                var race = races.get(population.raceId()); if (race == null) continue;
                processor.calculateDailyMarketRequirements(population.totalCount(), race, body.atmosphere()).forEach((id, kg) -> {
                    if (definition.residentDemandMaterials().contains(id))
                        retainedDemand.merge(id, kg * definition.residentServiceCapacityFactor(), Double::sum);
                });
                residentSources.merge(water.wastewaterMaterialId(), water.requiredKg(population.totalCount(), race) * water.wastewaterFraction(), Double::sum);
            }
        } catch (java.io.IOException failure) { throw new java.io.UncheckedIOException(failure); }
        for (var facility : state.industrialFacilities()) {
            if (!body.id().equals(facility.planetId()) || definition.replaceApplications().contains(facility.applicationId())) continue;
            var recipe = IndustryRecipeCatalog.forFacility(state, facility); if (recipe == null) continue;
            // Count installed capacity before opening research and markets have settled.
            double batches = ProductionWork.nominalBatches(state, facility, recipe);
            recipe.inputsKg().forEach((id, kg) -> { if (definition.residentDemandMaterials().contains(id)) retainedDemand.merge(id, kg * batches, Double::sum); });
        }
    }

    private void add(String app, int extra, Set<String> path) {
        if (!path.add(app) || path.size() > definition.maximumPasses()) throw new IllegalArgumentException("Cyclic opening supplier chain: " + app);
        int total = Math.addExact(units.getOrDefault(app, 0), extra);
        if (total > definition.maximumUnits()) throw new IllegalArgumentException("Opening supplier exceeds unit bound: " + app
                + " (required=" + total + ", maximum=" + definition.maximumUnits() + ", applications=" + new TreeSet<>(path) + ")");
        units.put(app, total);
        var generation = DevelopmentKnowledge.definition(app).generation(1);
        if (generation.recipe() != null) {
            double targetBatches = baseBatches(app) * total;
            double additionalBatches = targetBatches - plannedBatchesPerDay.getOrDefault(app, 0.0);
            planInputs(app, generation.recipe(), additionalBatches, path);
        } else if (generation.powerPlant() != null && generation.powerPlant().fuelMaterialId() != null)
            require(generation.powerPlant().fuelMaterialId(), generation.powerPlant().fuelKgPerTierDay() * extra, path);
        path.remove(app);
    }

    private void planInputs(String app, IndustryRecipeCatalog.Recipe recipe, double batches, Set<String> path) {
        if (batches <= 1e-10) return;
        plannedBatchesPerDay.merge(app, batches, Double::sum);
        recipe.inputsKg().forEach((material, kg) -> require(material, kg * batches, path));
    }

    private void require(String material, double kg, Set<String> path) {
        dailyInputs.merge(material, kg, Double::sum);
        if (residentSources.containsKey(material)) return;
        if (definition.externalReserveDays().containsKey(material)) return;
        String supplier = definition.suppliers().get(material);
        if (supplier == null) throw new IllegalArgumentException("No opening supplier or finite reserve for " + material);
        var recipe = DevelopmentKnowledge.definition(supplier).generation(1).recipe();
        double output = recipe.outputsKg().getOrDefault(material, 0.0) * baseBatches(supplier);
        if (output <= 0) throw new IllegalArgumentException("Opening supplier does not produce " + material);
        double requiredKg = dailyInputs.get(material) + retainedDemand.getOrDefault(material, 0.0);
        double requiredBatches = requiredKg / recipe.outputsKg().get(material);
        int needed = (int) Math.ceil(requiredBatches / baseBatches(supplier) - 1e-10);
        int total = Math.max(needed, units.getOrDefault(supplier, 0));
        if (total > definition.maximumUnits()) throw new IllegalArgumentException("Opening supplier exceeds unit bound: " + supplier
                + " (required=" + total + ", maximum=" + definition.maximumUnits() + ", for=" + material + ")");
        units.put(supplier, total);
        double targetBatches = Math.min(requiredBatches, baseBatches(supplier) * total);
        double additionalBatches = targetBatches - plannedBatchesPerDay.getOrDefault(supplier, 0.0);
        if (additionalBatches > 1e-10) {
            if (!path.add(supplier) || path.size() > definition.maximumPasses())
                throw new IllegalArgumentException("Cyclic opening supplier chain: " + supplier);
            planInputs(supplier, recipe, additionalBatches, path);
            path.remove(supplier);
        }
    }

    double baseBatches(String app) {
        var work = DevelopmentKnowledge.definition(app).generation(1).recipe().work();
        double batches = work.equipment().ratedWorkPerDay() / work.workPerBatch();
        return work.minimumProcessingDays() > 0 ? Math.min(batches, work.equipment().effectiveLines() / work.minimumProcessingDays()) : batches;
    }

    IndustrialFacility facility(String app) {
        var base = DevelopmentKnowledge.definition(app).generation(1).equipmentTemplate(app);
        var equipment = new ProductionEquipment(base.id(), base.processType(), base.workUnitsPerDay(), base.referenceOperators(),
                base.operatorProfession(), base.autonomousFraction(), base.operatorSkill(), Math.multiplyExact(base.parallelLines(), units.get(app)));
        boolean hive = owner.societyStructure() != null && owner.societyStructure().toLowerCase(Locale.ROOT).contains("hive");
        return ScenarioFactoryAssets.commission(new IndustrialFacility("opening:" + owner.id() + ":" + body.id() + ":" + app,
                body.id(), app, owner.id(), hive ? IndustrialFacility.HIVE_GRID : IndustrialFacility.PUBLIC_STATE,
                1, Math.toIntExact(equipment.referenceCrew()), equipment.operatorProfession(), false, 0, equipment));
    }

    List<IndustrialFacility> facilities() { return units.keySet().stream().map(this::facility).toList(); }

    void balancePower() {
        String app = definition.powerApplication();
        var plant = PowerPlantCatalog.find(app);
        if (plant == null) throw new IllegalArgumentException("Opening power application has no plant");
        if (!units.containsKey(app)) add(app, 1, new HashSet<>());
        for (int pass = 0; pass < definition.maximumPasses(); pass++) {
            double demand = facilities().stream()
                    .mapToDouble(f -> PowerProcessor.requestedIndustryKw(f, f.allocatedWorkers())).sum();
            double environment = PowerGenerationProcessor.environmentFactor(state.solarSystems(), facility(app), plant);
            if (environment <= 0) throw new IllegalArgumentException("Opening power environment unavailable");
            int needed = (int) Math.ceil(demand * definition.powerReserveFactor() / (plant.kwPerTier() * environment));
            int extra = needed - units.get(app);
            if (extra <= 0) return;
            add(app, extra, new HashSet<>());
        }
        throw new IllegalArgumentException("Opening power and fuel requirements did not converge");
    }
}
