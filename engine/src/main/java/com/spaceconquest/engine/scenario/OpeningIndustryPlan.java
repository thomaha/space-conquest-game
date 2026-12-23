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
    final Map<String, Double> dailyMaintenance = new TreeMap<>();
    final Map<String, Double> retainedDemand = new TreeMap<>();
    final Map<String, Double> residentOutputDemandKgPerDay = new TreeMap<>();
    final Map<String, Double> residentSources = new TreeMap<>();
    final Map<String, Double> installedOutputKgPerDay = new TreeMap<>();

    OpeningIndustryPlan(OpeningIndustryDefinition definition, GameState state, Empire owner, Planet body) {
        this.definition = definition; this.state = state; this.owner = owner; this.body = body;
        residentNeeds();
        new TreeMap<>(definition.roots()).forEach((app, count) -> add(app, count, new HashSet<>()));
        definition.conditionalRoots().forEach((resource, applications) -> {
            if (!body.resources().contains(resource)) return;
            new TreeMap<>(applications).forEach((app, count) -> add(app, count, new HashSet<>()));
        });
        addResidentIndustrialOutputTargets();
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
            String supplier = definition.suppliers().get(id);
            double capacityTarget = target
                    * definition.householdProductionCapacityMultiplierByMaterial().getOrDefault(id, 1.0);
            if (supplier != null && capacityTarget > target)
                ensureSupplierCapacity(supplier, id, capacityTarget);
        });
        for (String material : definition.residentDemandMaterials()) require(material, 0, new HashSet<>());
        addResidentServiceInputDemand();
        definition.residentWasteServices().forEach((app, feed) -> {
            double kg = residentSources.getOrDefault(feed, 0.0);
            if (kg <= 0) return;
            var recipe = DevelopmentKnowledge.definition(app).generation(1).recipe();
            double input = recipe.inputsKg().getOrDefault(feed, 0.0) * baseBatches(app);
            if (input <= 0) throw new IllegalArgumentException("Resident service does not consume its configured flow: " + app);
            int extra = (int) Math.ceil(kg * definition.residentWasteServiceCapacityFactor() / input)
                    - units.getOrDefault(app, 0);
            if (extra > 0) add(app, extra, new HashSet<>());
        });
        accountPlannedResidentDemandAtInstalledCapacity();
    }

    private void addResidentServiceInputDemand() {
        long residents = body.populations().stream().mapToLong(Population::totalCount).sum();
        if (residents <= 0) return;
        var policy = com.spaceconquest.engine.economy.ServiceSectorPolicy.load();
        double price = com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(policy.operatingInputMaterialId());
        if (price <= 0.0) return;
        double inputCredits = com.spaceconquest.engine.economy.PublicSectorBudgetRequirements
                .residentServiceInputCostCredits(null, "", residents);
        double inputKg = inputCredits / price;
        if (inputKg <= 0.0) return;
        retainedDemand.merge(policy.operatingInputMaterialId(), inputKg, Double::sum);
        require(policy.operatingInputMaterialId(), 0.0, new HashSet<>());
    }

    private void addResidentIndustrialOutputTargets() {
        long residents = body.populations().stream().mapToLong(Population::totalCount).sum();
        if (residents <= 0) return;
        definition.residentAnnualOutputKgPerResident().forEach((material, annualKgPerResident) -> {
            double targetKgPerDay = annualKgPerResident * residents / 365.0;
            retainedDemand.merge(material, targetKgPerDay, Double::sum);
            residentOutputDemandKgPerDay.put(material, targetKgPerDay);
            planMaterialOutput(material, capacityTargetKgPerDay(material), new HashSet<>());
        });
    }

    private void planMaterialOutput(String material, double targetKgPerDay, Set<String> path) {
        if (targetKgPerDay <= 1e-10) return;
        var shares = definition.outputSupplierShares().get(material);
        if (shares == null) shares = definition.householdProductionSupplierShares().get(material);
        if (shares == null) shares = definition.residentAnnualOutputSupplierShares().get(material);
        if (shares != null) {
            shares.forEach((application, share) -> planSupplierOutput(application, material,
                    targetKgPerDay * share, new HashSet<>(path)));
            return;
        }
        String supplier = definition.suppliers().get(material);
        if (supplier == null) throw new IllegalArgumentException("No opening supplier for " + material);
        planSupplierOutput(supplier, material, targetKgPerDay, path);
    }

    double capacityTargetKgPerDay(String material) {
        double benchmark = residentOutputDemandKgPerDay.getOrDefault(material, 0.0);
        double otherRetainedDemand = Math.max(0.0,
                retainedDemand.getOrDefault(material, 0.0) - benchmark);
        return capacityTargetKgPerDay(dailyInputs.getOrDefault(material, 0.0), otherRetainedDemand,
                benchmark, installedOutputKgPerDay.getOrDefault(material, 0.0));
    }

    static double capacityTargetKgPerDay(double modeledUseKgPerDay,
                                         double otherRetainedDemandKgPerDay,
                                         double benchmarkKgPerDay) {
        return Math.max(benchmarkKgPerDay, modeledUseKgPerDay + otherRetainedDemandKgPerDay);
    }

    static double capacityTargetKgPerDay(double modeledUseKgPerDay,
                                         double otherRetainedDemandKgPerDay,
                                         double benchmarkKgPerDay,
                                         double installedOutputKgPerDay) {
        return Math.max(0, capacityTargetKgPerDay(modeledUseKgPerDay,
                otherRetainedDemandKgPerDay, benchmarkKgPerDay) - installedOutputKgPerDay);
    }

    private void planMaintenanceMaterialCapacity() {
        var localUpkeep = com.spaceconquest.engine.economy.MunicipalAssetReplacementDemand
                .plannedDailyUse(state, body.id());
        for (int pass = 0; pass < definition.maximumPasses(); pass++) {
            var priorUnits = new TreeMap<>(units);
            var requirementsByProduct = new TreeMap<String, Double>();
            localUpkeep.forEach((required, kg) -> findSuppliedMaterial(required)
                    .ifPresent(product -> requirementsByProduct.merge(product, kg, Double::sum)));
            for (String application : new TreeSet<>(units.keySet())) {
                if (units.get(application) <= 0) continue;
                FacilityMaintenancePolicy.dailyMaterialRequirements(state, facility(application))
                        .forEach((required, kg) -> findSuppliedMaterial(required)
                                .ifPresent(product -> requirementsByProduct.merge(product, kg, Double::sum)));
            }
            state.industrialFacilities().stream()
                    .filter(existing -> body.id().equals(existing.planetId())
                            && !definition.replacesExistingFacility(existing.applicationId()))
                    .forEach(existing -> FacilityMaintenancePolicy.dailyMaterialRequirements(state, existing)
                            .forEach((required, kg) -> findSuppliedMaterial(required)
                                    .ifPresent(product -> requirementsByProduct.merge(product, kg, Double::sum))));
            requirementsByProduct.forEach((product, kg) -> {
                double benchmark = residentOutputDemandKgPerDay.getOrDefault(product, 0.0);
                double otherRetainedDemand = Math.max(0.0, retainedDemand.getOrDefault(product, 0.0) - benchmark);
                double uncovered = capacityTargetKgPerDay(dailyInputs.getOrDefault(product, 0.0) + kg,
                        otherRetainedDemand, benchmark, installedOutputKgPerDay.getOrDefault(product, 0.0));
                if (uncovered > 1e-10)
                    planMaterialOutput(product, uncovered + outputBatchKg(product), new HashSet<>());
            });
            if (priorUnits.equals(units)) {
                dailyMaintenance.clear();
                dailyMaintenance.putAll(requirementsByProduct);
                return;
            }
        }
        throw new IllegalArgumentException("Opening maintenance equipment capacity did not converge");
    }

    private Optional<String> findSuppliedMaterial(String requiredMaterial) {
        for (String candidate : MaterialGradePolicy.qualifyingMaterialIds(requiredMaterial,
                MaterialGradePolicy.catalog())) {
            String supplier = definition.suppliers().get(candidate);
            if (supplier == null) continue;
            var generation = DevelopmentKnowledge.definition(supplier).generation(1);
            if (generation != null && generation.recipe() != null
                    && generation.recipe().outputsKg().containsKey(candidate)) return Optional.of(candidate);
        }
        return Optional.empty();
    }

    private double outputBatchKg(String material) {
        String supplier = definition.suppliers().get(material);
        var generation = supplier == null ? null : DevelopmentKnowledge.definition(supplier).generation(1);
        return generation == null || generation.recipe() == null
                ? 0 : generation.recipe().outputsKg().getOrDefault(material, 0.0);
    }

    private void planSupplierOutput(String application, String material, double outputKg, Set<String> path) {
        if (outputKg <= 1e-10) return;
        if (application == null || DevelopmentKnowledge.definition(application) == null)
            throw new IllegalArgumentException("Opening supplier has no development definition for "
                    + material + ": " + application);
        if (!path.add(application) || path.size() > definition.maximumPasses())
            throw new IllegalArgumentException("Cyclic opening supplier chain: " + application);
        var recipe = DevelopmentKnowledge.definition(application).generation(1).recipe();
        if (recipe == null) throw new IllegalArgumentException("Opening output supplier has no production recipe: " + application);
        double outputPerBatch = recipe.outputsKg().getOrDefault(material, 0.0);
        if (outputPerBatch <= 0) throw new IllegalArgumentException("Opening supplier does not produce " + material + ": " + application);
        double requiredBatches = outputKg / outputPerBatch;
        int neededUnits = (int) Math.ceil(requiredBatches / baseBatches(application) - 1e-10);
        int totalUnits = Math.max(neededUnits, units.getOrDefault(application, 0));
        if (totalUnits > definition.maximumUnits()) throw new IllegalArgumentException("Opening supplier exceeds unit bound: " + application
                + " (required=" + totalUnits + ", maximum=" + definition.maximumUnits() + ", for=" + material
                + ", dependency path=" + new TreeSet<>(path) + ")");
        totalUnits = fitGeologicalCapacity(application, fitLandCapacity(application, totalUnits));
        units.put(application, totalUnits);
        double targetBatches = Math.min(requiredBatches, baseBatches(application) * totalUnits);
        double additionalBatches = targetBatches - plannedBatchesPerDay.getOrDefault(application, 0.0);
        if (additionalBatches > 1e-10) planInputs(application, recipe, additionalBatches, path);
        path.remove(application);
    }

    private void ensureSupplierCapacity(String application, String material, double targetKgPerDay) {
        var generation = DevelopmentKnowledge.definition(application).generation(1);
        var recipe = generation == null ? null : generation.recipe();
        if (recipe == null) return;
        double outputPerBatch = recipe.outputsKg().getOrDefault(material, 0.0);
        if (outputPerBatch <= 0) return;
        double requiredBatches = targetKgPerDay / outputPerBatch;
        int neededUnits = (int) Math.ceil(requiredBatches / baseBatches(application) - 1e-10);
        int totalUnits = Math.max(neededUnits, units.getOrDefault(application, 0));
        if (totalUnits > definition.maximumUnits()) throw new IllegalArgumentException("Opening capacity exceeds unit bound: "
                + application + " (required=" + totalUnits + ", maximum=" + definition.maximumUnits() + ")");
        totalUnits = fitGeologicalCapacity(application, fitLandCapacity(application, totalUnits));
        units.put(application, totalUnits);
        double targetBatches = Math.min(requiredBatches, baseBatches(application) * totalUnits);
        double additionalBatches = targetBatches - plannedBatchesPerDay.getOrDefault(application, 0.0);
        if (additionalBatches > 1e-10) {
            var path = new HashSet<String>();
            path.add(application);
            planInputs(application, recipe, additionalBatches, path);
        }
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
            if (!body.id().equals(facility.planetId()) || definition.replacesExistingFacility(facility.applicationId())) continue;
            var recipe = IndustryRecipeCatalog.forFacility(state, facility); if (recipe == null) continue;
            // Existing local output reduces the additional opening capacity required.
            double batches = ProductionWork.nominalBatches(state, facility, recipe);
            recipe.outputsKg().forEach((id, kg) -> {
                if (isPlannedSupplierOutput(id))
                    installedOutputKgPerDay.merge(id, kg * batches, Double::sum);
            });
            recipe.inputsKg().forEach((id, kg) -> {
                double dailyInput = kg * batches;
                if (definition.residentDemandMaterials().contains(id)) retainedDemand.merge(id, dailyInput, Double::sum);
                if (definition.suppliers().containsKey(id)) require(id, dailyInput, new HashSet<>());
            });
        }
    }

    private boolean isPlannedSupplierOutput(String materialId) {
        return definition.suppliers().containsKey(materialId)
                || definition.outputSupplierShares().containsKey(materialId)
                || definition.householdProductionSupplierShares().containsKey(materialId)
                || definition.residentAnnualOutputSupplierShares().containsKey(materialId);
    }

    private void add(String app, int extra, Set<String> path) {
        if (!path.add(app) || path.size() > definition.maximumPasses()) throw new IllegalArgumentException("Cyclic opening supplier chain: " + app);
        int total = Math.addExact(units.getOrDefault(app, 0), extra);
        if (total > definition.maximumUnits()) throw new IllegalArgumentException("Opening supplier exceeds unit bound: " + app
                + " (required=" + total + ", maximum=" + definition.maximumUnits() + ", applications=" + new TreeSet<>(path) + ")");
        total = fitGeologicalCapacity(app, fitLandCapacity(app, total));
        units.put(app, total);
        var development = DevelopmentKnowledge.definition(app);
        if (development == null) throw new IllegalArgumentException("Opening industry references an unknown application: "
                + app + " (dependency path=" + new TreeSet<>(path) + ")");
        var generation = development.generation(1);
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
        boolean hasSharedSuppliers = definition.outputSupplierShares().containsKey(material);
        if (supplier == null && !hasSharedSuppliers && definition.coproductMaterials().contains(material)) return;
        if (supplier == null && !hasSharedSuppliers)
            throw new IllegalArgumentException("No opening supplier or finite reserve for " + material);
        if (hasSharedSuppliers) {
            planMaterialOutput(material, capacityTargetKgPerDay(material), path);
            return;
        }
        var recipe = DevelopmentKnowledge.definition(supplier).generation(1).recipe();
        double output = recipe.outputsKg().getOrDefault(material, 0.0) * baseBatches(supplier);
        if (output <= 0) throw new IllegalArgumentException("Opening supplier does not produce " + material);
        planMaterialOutput(material, capacityTargetKgPerDay(material), path);
    }

    double baseBatches(String app) {
        var recipe = DevelopmentKnowledge.definition(app).generation(1).recipe();
        if (recipe == null || recipe.work() == null) return 0;
        var work = recipe.work();
        double serviceEfficiency = com.spaceconquest.engine.economy.ServiceSectorPolicy.load()
                .efficiencyMultiplier(state.businessLedger().serviceCoverageRatio(body.id(), app));
        double batches = work.equipment().ratedWorkPerDay() * serviceEfficiency / work.workPerBatch();
        if (work.minimumProcessingDays() > 0)
            batches = Math.min(batches, work.equipment().effectiveLines() * serviceEfficiency / work.minimumProcessingDays());
        if (recipe.farming() != null)
            batches = Math.min(batches, work.equipment().effectiveLines() / recipe.farming().growingDays());
        return batches;
    }

    double plannedOutputKgPerDay(String material) {
        double output = 0;
        for (var planned : plannedBatchesPerDay.entrySet()) {
            var definition = DevelopmentKnowledge.definition(planned.getKey());
            var generation = definition == null ? null : definition.generation(1);
            var recipe = generation == null ? null : generation.recipe();
            if (recipe != null) output += recipe.outputsKg().getOrDefault(material, 0.0) * planned.getValue();
        }
        return output;
    }

    IndustrialFacility facility(String app) {
        var equipment = equipmentForUnits(app, units.get(app));
        var plant = PowerPlantCatalog.find(app);
        int allocatedWorkers = plant == null ? plannedWorkers(app, equipment, baseBatches(app) * units.get(app))
                : Math.toIntExact(equipment.referenceCrew());
        return ScenarioFactoryAssets.commission(new IndustrialFacility("opening:" + owner.id() + ":" + body.id() + ":" + app,
                body.id(), app, facilityOwnerId(app), facilityOwnershipType(app),
                1, allocatedWorkers, equipment.operatorProfession(), false, 0, equipment));
    }

    private String facilityOwnerId(String application) {
        if (isHiveOwner() || SocietalEconomicOwnershipPolicy.load()
                .isPublicIndustry(owner.societyStructure(), application)) return owner.id();
        String role = definition.corporationOwnedApplications().getOrDefault(application,
                SocietalEconomicOwnershipPolicy.load().forSociety(owner.societyStructure())
                        .privateIndustryCorporationRole());
        var setup = StartingEconomySetup.load();
        if (setup.corporationGroups().stream().noneMatch(group -> group.role().equals(role)))
            throw new IllegalArgumentException("Unknown opening-industry corporation role " + role
                    + " for " + application);
        return setup.corporationIdPrefix() + owner.id() + "_" + role;
    }

    private String facilityOwnershipType(String application) {
        if (isHiveOwner()) return IndustrialFacility.HIVE_GRID;
        return SocietalEconomicOwnershipPolicy.load().isPublicIndustry(owner.societyStructure(), application)
                ? IndustrialFacility.PUBLIC_STATE : IndustrialFacility.PRIVATE_CORPORATE;
    }

    private boolean isHiveOwner() {
        return owner.societyStructure() != null
                && owner.societyStructure().toLowerCase(Locale.ROOT).contains("hive");
    }

    private int fitLandCapacity(String application, int desiredUnits) {
        if (desiredUnits <= 0) return 0;
        var recipe = DevelopmentKnowledge.definition(application).generation(1).recipe();
        if (recipe == null || recipe.farming() == null) return desiredUnits;
        var alreadyPlanned = new ArrayList<IndustrialFacility>(state.industrialFacilities());
        for (var planned : units.entrySet()) {
            if (planned.getKey().equals(application) || planned.getValue() <= 0) continue;
            var plannedRecipe = DevelopmentKnowledge.definition(planned.getKey()).generation(1).recipe();
            if (plannedRecipe == null || plannedRecipe.farming() == null) continue;
            var equipment = equipmentForUnits(planned.getKey(), planned.getValue());
            alreadyPlanned.add(new IndustrialFacility("opening-plan-preview:" + body.id() + ":" + planned.getKey(),
                    body.id(), planned.getKey(), facilityOwnerId(planned.getKey()), facilityOwnershipType(planned.getKey()), 1, 0,
                    equipment.operatorProfession(), false, 0.0, equipment));
        }
        var previewState = state.toBuilder().industrialFacilities(alreadyPlanned).build();
        int low = 0, high = desiredUnits;
        while (low < high) {
            int candidateUnits = low + (high - low + 1) / 2;
            var equipment = equipmentForUnits(application, candidateUnits);
            var preview = new IndustrialFacility("opening-plan-candidate:" + body.id() + ":" + application,
                    body.id(), application, facilityOwnerId(application), facilityOwnershipType(application), 1, 0,
                    equipment.operatorProfession(), false, 0.0, equipment);
            if (recipe.farming().permits(previewState, preview)) low = candidateUnits;
            else high = candidateUnits - 1;
        }
        return low;
    }
    private int fitGeologicalCapacity(String application, int desiredUnits) {
        if (desiredUnits <= 0) return 0;
        var recipe = DevelopmentKnowledge.definition(application).generation(1).recipe();
        if (recipe == null) return desiredUnits;
        int allowedUnits = desiredUnits;
        for (var source : recipe.inputSources()) {
            if (source.source() != ProcessInput.Source.DEPOSIT
                    || !definition.geologyOwnedDepositMaterials().contains(source.materialId())) continue;
            double availableKg = state.geologicalDeposits().stream()
                    .filter(deposit -> deposit.planetId().equals(body.id())
                            && deposit.materialId().equals(source.materialId()) && deposit.isDiscovered())
                    .mapToDouble(GeologicalDeposit::remainingVolumeKg).sum();
            double perUnitReserveKg = source.kgPerBatch() * baseBatches(application)
                    * definition.depositReserveDays();
            if (perUnitReserveKg <= 0) continue;
            allowedUnits = Math.min(allowedUnits,
                    (int) Math.floor(availableKg / perUnitReserveKg + 1e-10));
        }
        return allowedUnits;
    }

    private ProductionEquipment equipmentForUnits(String app, int count) {
        var base = DevelopmentKnowledge.definition(app).generation(1).equipmentTemplate(app);
        int equivalentLines = Math.multiplyExact(base.parallelLines(), count);
        int lineSize = Math.min(ProductionEquipment.MAX_AGGREGATE_LINE_SIZE,
                Math.max(1, (int) Math.ceil(equivalentLines / (double) ProductionEquipment.MAX_PRODUCTION_LINES)));
        int visibleLines = Math.min(ProductionEquipment.MAX_PRODUCTION_LINES,
                Math.max(1, (int) Math.ceil(equivalentLines / (double) lineSize)));
        lineSize = Math.min(ProductionEquipment.MAX_AGGREGATE_LINE_SIZE,
                Math.max(lineSize, (int) Math.ceil(equivalentLines / (double) visibleLines)));
        var plant = PowerPlantCatalog.find(app);
        int operatorsPerLine = plant == null ? base.referenceOperators() : plant.requiredWorkers();
        String operatorProfession = plant == null ? base.operatorProfession() : plant.workerProfessionId();
        var equipment = new ProductionEquipment(base.id(), base.processType(), base.workUnitsPerDay(), operatorsPerLine,
                operatorProfession, base.autonomousFraction(), base.operatorSkill(), visibleLines, null, lineSize,
                base.referenceWorkersByProfession());
        return equipment;
    }

    private int plannedWorkers(String application, ProductionEquipment equipment, double maximumBatches) {
        if (maximumBatches <= 0 || equipment.autonomousFraction() >= 1) return 0;
        double plannedBatches = plannedBatchesPerDay.getOrDefault(application, maximumBatches);
        double utilization = Math.clamp(plannedBatches / maximumBatches, 0, 1);
        if (utilization <= equipment.autonomousFraction()) return 0;
        double operators = (utilization - equipment.autonomousFraction())
                / (1 - equipment.autonomousFraction()) * equipment.referenceCrew()
                / Math.max(1e-9, equipment.operatorSkill());
        long workers = Math.min(equipment.referenceCrew(), (long) Math.ceil(operators));
        if (workers > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Opening facility workforce exceeds integer capacity for "
                    + application + ": " + workers);
        return (int) workers;
    }

    List<IndustrialFacility> facilities() { return units.entrySet().stream().filter(entry -> entry.getValue() > 0)
            .map(entry -> facility(entry.getKey())).toList(); }

    void balancePower() {
        var shares = locallyAvailablePowerShares();
        if (shares.isEmpty()) throw new IllegalArgumentException("No opening power source fits the local environment");
        shares.keySet().forEach(app -> {
            if (!units.containsKey(app)) add(app, 1, new HashSet<>());
        });
        for (int pass = 0; pass < definition.maximumPasses(); pass++) {
            planMaintenanceMaterialCapacity();
            double processDemand = facilities().stream()
                    .mapToDouble(f -> PowerProcessor.requestedIndustryKw(f, f.allocatedWorkers())).sum();
            long residents = body.populations().stream().mapToLong(Population::totalCount).sum();
            double referenceDemand = ElectricityDemandReference.load().grossAverageKwPerPerson() * residents;
            double targetKw = Math.max(processDemand, referenceDemand) * definition.powerReserveFactor();
            double availableShare = shares.values().stream().mapToDouble(Double::doubleValue).sum();
            boolean expanded = false;
            for (var source : shares.entrySet()) {
                var plant = PowerPlantCatalog.find(source.getKey());
                var preview = facility(source.getKey());
                double environment = PowerGenerationProcessor.environmentFactor(state.solarSystems(), preview, plant);
                if (environment <= 0) continue;
                double normalizedShare = source.getValue() / availableShare;
                int needed = (int) Math.ceil(targetKw * normalizedShare / (plant.kwPerTier() * environment));
                int extra = needed - units.getOrDefault(source.getKey(), 0);
                if (extra <= 0) continue;
                add(source.getKey(), extra, new HashSet<>());
                expanded = true;
            }
            if (!expanded) return;
        }
        throw new IllegalArgumentException("Opening power and fuel requirements did not converge");
    }

    private Map<String, Double> configuredPowerShares() {
        var shares = ElectricityDemandReference.load().generationShares();
        return shares.isEmpty() ? Map.of(definition.powerApplication(), 1.0) : new TreeMap<>(shares);
    }

    private Map<String, Double> locallyAvailablePowerShares() {
        return locallyAvailablePowerShares(configuredPowerShares(), state, owner, body);
    }

    static Map<String, Double> locallyAvailablePowerShares(Map<String, Double> configured,
                                                            GameState state, Empire owner, Planet body) {
        var available = new TreeMap<String, Double>();
        for (var source : configured.entrySet()) {
            var plant = PowerPlantCatalog.find(source.getKey());
            if (plant == null) throw new IllegalArgumentException("Unknown opening power source: " + source.getKey());
            var preview = new IndustrialFacility("opening:power-source-check:" + source.getKey(), body.id(),
                    source.getKey(), owner.id(), IndustrialFacility.PUBLIC_STATE, 1, 0,
                    plant.workerProfessionId(), false, 0.0);
            if (PowerGenerationProcessor.environmentFactor(state.solarSystems(), preview, plant) > 0)
                available.put(source.getKey(), source.getValue());
        }
        return java.util.Collections.unmodifiableMap(available);
    }
}
