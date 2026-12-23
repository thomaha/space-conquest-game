package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.technology.*;
import java.io.*;
import java.util.*;

/** Pure, application-driven quotes for direct construction, added capacity and sophistication replacement. */
public final class DevelopedFactory {
    public enum BlockerCode { NONE, UNSUPPORTED_GENERATION, SITE_NOT_CONTROLLED, GENERATION_NOT_RESEARCHED,
        SUPPORTING_LEVELS_MISSING, SITE_UNAVAILABLE, EXISTING_FACILITY_UNAVAILABLE, INVALID_EXPANSION,
        SIZE_LEVEL_UNAVAILABLE, ACTIVE_CROPS, NO_CONSTRUCTION_INVENTORY, EQUIPMENT_MISSING,
        EXPANSION_WORK_UNDEFINED, CULTIVATION_SPACE_UNAVAILABLE }
    public record BlockerData(BlockerCode code, String equipmentType, int equipmentLevel, double missingKg) {
        public BlockerData { code = code == null ? BlockerCode.NONE : code; }
        public static BlockerData none() { return new BlockerData(BlockerCode.NONE, "", 0, 0); }
    }
    public record Quote(String blocker, Map<String, Double> materialsKg, ProductionEquipment equipment, double work,
                        BlockerData blockerData) {
        public Quote(String blocker, Map<String, Double> materialsKg, ProductionEquipment equipment, double work) {
            this(blocker, materialsKg, equipment, work, BlockerData.none());
        }
        public Quote { materialsKg = Map.copyOf(materialsKg); blockerData = blockerData == null ? BlockerData.none() : blockerData; }
        public boolean valid() { return blocker.isEmpty(); }
    }
    private record EquipmentAcquisition(List<FactoryInstallation.Machine> machines, Map<String, Double> materialsKg,
                                       BlockerData blockerData, String blocker) {
        EquipmentAcquisition { machines = List.copyOf(machines); materialsKg = Map.copyOf(materialsKg); }
        boolean valid() { return blocker.isEmpty(); }
    }
    private DevelopedFactory() {}
    public static FactoryInstallation installation(IndustrialFacility facility) {
        return facility.productionEquipment() == null ? null : facility.productionEquipment().installation();
    }
    public static IndustryRecipeCatalog.Recipe recipe(IndustrialFacility facility) {
        var installed = installation(facility);
        if (installed == null) return commissionable(IndustryRecipeCatalog.find(facility.applicationId()));
        var definition = DevelopmentKnowledge.definition(facility.applicationId());
        var generation = definition == null ? null : definition.generation(installed.sophistication());
        if (generation == null) return null;
        return commissionable(generation.recipe());
    }
    private static IndustryRecipeCatalog.Recipe commissionable(IndustryRecipeCatalog.Recipe recipe) {
        if (recipe == null) return null;
        var work = recipe.work();
        if (work == null && recipe.refineryProcess() != null && !recipe.refineryProcess().profiles().isEmpty())
            work = recipe.refineryProcess().profiles().getFirst().work();
        return work != null && work.populationInitiated() ? null : recipe;
    }
    public static boolean canOperate(GameState state, IndustrialFacility facility) {
        var installed = installation(facility);
        if (installed == null) return DevelopmentKnowledge.definition(facility.applicationId()) == null;
        var definition = DevelopmentKnowledge.definition(facility.applicationId());
        var generation = definition == null ? null : definition.generation(installed.sophistication());
        var size = generation == null ? null : generation.size(installed.size());
        if (generation == null || !generation.facility() || size == null) return false;
        if (installed.sophistication() > 0 && state.developmentKnowledge().level(state, facility.ownerEntityId(), facility.applicationId()) < installed.sophistication()) return false;
        return state.developmentKnowledge().meets(state, facility.ownerEntityId(), generation.productRequirements())
                && size.equipment().stream().allMatch(need -> installed.machinery().stream()
                .filter(m -> m.type().equals(need.type()) && m.level() >= need.minimumLevel())
                .mapToDouble(FactoryInstallation.Machine::kg).sum() + 1e-6 >= need.quantityKg() * equipmentPools(facility));
    }
    public static double equipmentPools(IndustrialFacility facility) {
        var installed = installation(facility);
        var generation = DevelopmentKnowledge.definition(facility.applicationId()).generation(installed.sophistication());
        return (double) facility.productionEquipment().parallelLines() * facility.productionEquipment().lineSize()
                / generation.equipmentTemplate(facility.applicationId()).effectiveLines();
    }
    public static Quote quote(GameState state, String owner, String body, String application, int level, int size,
                              IndustrialFacility existing) {
        try { return quote(state, owner, body, application, level, size, existing,
                DevelopmentKnowledge.definition(application), DataModelLoader.loadMaterials()); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }
    public static Quote quote(GameState state, String owner, String body, String application, int level, int size,
                              IndustrialFacility existing, DevelopmentDefinition definition, List<Material> catalog) {
        var generation = definition == null ? null : definition.generation(level);
        var targetSize = generation == null ? null : generation.size(size);
        if (generation == null || !generation.facility() || targetSize == null) return blocked(BlockerCode.UNSUPPORTED_GENERATION, "Unsupported factory generation or size level");
        String system = ConstructionMaterials.systemForBody(state, body);
        if (system == null) system = state.orbitalStations().stream().filter(s -> s.id().equals(body)).map(s -> s.systemId()).findFirst().orElse(null);
        if (system == null || !com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                .canConstruct(state, owner, system))
            return blocked(BlockerCode.SITE_NOT_CONTROLLED,
                    "Construction requires territorial access and a known site");
        var recipe = generation.recipe();
        if (level > 0 && state.developmentKnowledge().level(state, owner, application) < level) return blocked(BlockerCode.GENERATION_NOT_RESEARCHED, "Factory generation is not researched");
        if (!state.developmentKnowledge().meets(state, owner, generation.constructionRequirements())) return blocked(BlockerCode.SUPPORTING_LEVELS_MISSING, "Missing construction supporting levels");
        if (!CultivationSpace.canAccess(state, body, owner) || recipe != null && (!recipe.infrastructure().permitsSite(state, body)
                || !ProcessInput.environmentAvailable(state, body, recipe.inputSources()))
                || generation.powerPlant() != null && PowerGenerationProcessor.environmentFactor(state.solarSystems(),
                new IndustrialFacility("preview", body, application, owner, IndustrialFacility.PUBLIC_STATE, 1, 0,
                        generation.powerPlant().workerProfessionId(), false, 0), generation.powerPlant()) <= 0)
            return blocked(BlockerCode.SITE_UNAVAILABLE, "Construction site is unavailable");
        var prior = existing == null ? null : installation(existing);
        if (existing != null && (prior == null || !existing.ownerEntityId().equals(owner) || !existing.planetId().equals(body)
                || !existing.applicationId().equals(application) || existing.tier() < 1 || existing.isUndergoingExpansion()
                || state.expansionProjects().stream().anyMatch(p -> p.facilityId().equals(existing.id())))) return blocked(BlockerCode.EXISTING_FACILITY_UNAVAILABLE, "Existing facility is unavailable");
        boolean expand = prior != null && prior.sophistication() == level;
        if (prior != null && (level < prior.sophistication() || expand && size <= prior.size()
                || !expand && size != prior.size())) return blocked(BlockerCode.INVALID_EXPANSION, "Expansion adds size; sophistication upgrades retain size");
        var priorGeneration = prior == null ? null : definition.generation(prior.sophistication());
        var priorSize = priorGeneration == null ? null : priorGeneration.size(prior.size());
        if (prior != null && priorSize == null) return blocked(BlockerCode.SIZE_LEVEL_UNAVAILABLE, "Existing size level is no longer defined");
        if (existing != null && state.industryAccounts().stream().anyMatch(a -> a.facilityId().equals(existing.id())
                && a.farmingState().cultivatedBatches() > 0)) return blocked(BlockerCode.ACTIVE_CROPS, "Harvest active crops before changing installed equipment");
        double pools = existing == null ? 1 : equipmentPools(existing);
        var bill = new HashMap<String, Double>();
        var ownerType = ApplicationProduction.researchOwnerType(state, owner);
        String researchOwner = researchOwner(state, owner, ownerType);
        double costMultiplier = ApplicationProduction.modifiers(state, researchOwner, application, ownerType).costMultiplier();
        var embodiedIncrement = new HashMap<String, Double>();
        targetSize.materialsKg().forEach((id, kg) -> {
            double requiredKg = kg * costMultiplier * pools;
            double alreadyInstalledKg = prior == null ? 0 : prior.embodiedMaterialsKg().getOrDefault(id, 0.0);
            double constructionKg = Math.max(0, requiredKg - alreadyInstalledKg);
            if (constructionKg > 0) {
                bill.put(id, constructionKg);
                embodiedIncrement.put(id, constructionKg);
            }
        });
        var hub = existing == null
                ? state.commercialHubs().stream().filter(h -> h.entityId().equals(body)).findFirst().orElse(null)
                : FacilityMarketAccess.hub(state, existing);
        if (hub == null) return blocked(BlockerCode.NO_CONSTRUCTION_INVENTORY, "No construction inventory at the site");
        var acquisition = acquireEquipment(targetSize, prior, pools, catalog, hub, bill);
        if (!acquisition.valid()) return blocked(acquisition.blockerData(), acquisition.blocker());
        bill.putAll(acquisition.materialsKg());
        var acquired = acquisition.machines();
        var active = new ArrayList<FactoryInstallation.Machine>();
        var retired = new ArrayList<FactoryInstallation.Machine>();
        if (prior != null) {
            retired.addAll(prior.retiredMachinery());
            for (var machine : prior.machinery()) {
                boolean compatible = expand || targetSize.equipment().stream().anyMatch(need ->
                        need.type().equals(machine.type()) && machine.level() >= need.minimumLevel());
                (compatible ? active : retired).add(machine);
            }
        }
        active.addAll(acquired);
        var embodied = new HashMap<String, Double>();
        var recovery = new HashMap<String, Map<String, Double>>();
        var residualRecovery = new HashMap<String, Double>();
        if (prior != null) {
            embodied.putAll(prior.embodiedMaterialsKg());
            recovery.putAll(prior.constructionRecoveryOutputsKgPerInputKg());
            residualRecovery.putAll(prior.constructionRecoveryResidualKgPerInputKg());
        }
        embodiedIncrement.forEach((material, kg) -> embodied.merge(material, kg, Double::sum));
        EquipmentRecoveryCatalog.constructionRecoveryProfiles(generation, catalog).forEach((material, profile) -> {
            recovery.put(material, profile.outputsKgPerInputKg());
            residualRecovery.put(material, profile.residualKgPerInputKg());
        });
        var installed = new FactoryInstallation(level, size, active, retired, embodied, recovery, residualRecovery,
                prior == null ? Map.of() : prior.installedMaterialGradeMassKg(),
                prior == null ? Map.of() : prior.installedMaterialSourcesKg(),
                prior == null ? List.of() : prior.constructionMaterialReceipts());
        double work = constructionWork(expand, targetSize, priorSize, prior, bill);
        if (work <= 0) return blocked(BlockerCode.EXPANSION_WORK_UNDEFINED, "Application must declare increasing expansion work for larger size levels");
        var equipment = expand ? existing.productionEquipment() : generation.equipmentTemplate(application);
        if (!expand && existing != null) {
            double equivalentLines = equipment.parallelLines() * pools;
            int lines = Math.min(ProductionEquipment.MAX_PRODUCTION_LINES, Math.max(1, (int) Math.ceil(equivalentLines)));
            int lineSize = Math.max(1, (int) Math.ceil(equivalentLines / lines));
            equipment = new ProductionEquipment(equipment.id(), equipment.processType(), equipment.workUnitsPerDay(),
                    equipment.referenceOperators(), equipment.operatorProfession(), equipment.autonomousFraction(),
                    equipment.operatorSkill(), lines, null, lineSize, equipment.referenceWorkersByProfession());
        }
        equipment = equipment.withInstallation(installed);
        if (!FarmingDefinition.canInstall(state, application, body, existing == null ? "" : existing.id(), 1, equipment))
            return blocked(BlockerCode.CULTIVATION_SPACE_UNAVAILABLE, "Cultivation site or reserved space is unavailable");
        return new Quote("", bill, equipment, work * costMultiplier * pools);
    }

    private static double constructionWork(boolean expand, DevelopmentDefinition.SizeDefinition targetSize,
            DevelopmentDefinition.SizeDefinition priorSize, FactoryInstallation prior, Map<String, Double> bill) {
        if (expand) return targetSize.expansionWork() - priorSize.expansionWork();
        if (prior == null) return targetSize.constructionWork();
        double fullBuildMass = targetSize.materialsKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + targetSize.equipment().stream().mapToDouble(DevelopmentDefinition.EquipmentNeed::quantityKg).sum();
        double incrementalMass = bill.values().stream().mapToDouble(Double::doubleValue).sum();
        return targetSize.constructionWork() * Math.clamp(incrementalMass / Math.max(1, fullBuildMass), 0, 1);
    }

    private static EquipmentAcquisition acquireEquipment(DevelopmentDefinition.SizeDefinition targetSize,
            FactoryInstallation prior, double pools, List<Material> catalog, CommercialHub hub,
            Map<String, Double> constructionBill) {
        var acquired = new ArrayList<FactoryInstallation.Machine>();
        var additions = new HashMap<String, Double>();
        var used = new HashMap<>(constructionBill);
        var materials = catalog.stream().filter(material -> material.equipment() != null)
                .sorted(Comparator.comparingInt((Material material) -> material.equipment().level())
                        .thenComparing(Material::id)).toList();
        for (var need : targetSize.equipment()) {
            double retained = prior == null ? 0 : prior.machinery().stream().filter(machine -> machine.type().equals(need.type())
                    && machine.level() >= need.minimumLevel()).mapToDouble(FactoryInstallation.Machine::kg).sum();
            double remaining = Math.max(0, need.quantityKg() * pools - retained);
            for (var material : materials) {
                if (!material.equipment().type().equals(need.type()) || material.equipment().level() < need.minimumLevel()) continue;
                var order = hub.activeOrders().get(material.id());
                double available = Math.max(0, (order == null ? 0 : order.supplyKg()) - used.getOrDefault(material.id(), 0.0));
                double take = Math.min(remaining, available);
                if (take <= 0) continue;
                used.merge(material.id(), take, Double::sum); additions.merge(material.id(), take, Double::sum);
                acquired.add(new FactoryInstallation.Machine(material.id(), need.type(), material.equipment().level(), take,
                        EquipmentRecoveryCatalog.outputsKgPerInputKg(material.id())));
                remaining -= take;
            }
            if (remaining > 1e-6) return new EquipmentAcquisition(List.of(), Map.of(),
                    new BlockerData(BlockerCode.EQUIPMENT_MISSING, need.type(), need.minimumLevel(), remaining),
                    "Missing " + need.type() + " equipment at level " + need.minimumLevel() + ": " + remaining + " kg");
        }
        return new EquipmentAcquisition(acquired, additions, BlockerData.none(), "");
    }
    private static String researchOwner(GameState state, String owner,
                                        com.spaceconquest.engine.technology.ResearchOwnerType ownerType) {
        if (ownerType == com.spaceconquest.engine.technology.ResearchOwnerType.CORPORATION) return owner;
        return state.corporations().stream().filter(corporation -> corporation.id().equals(owner))
                .map(Corporation::empireId).filter(java.util.Objects::nonNull).findFirst().orElse(owner);
    }
    private static Quote blocked(BlockerCode code, String reason) {
        return new Quote(reason, Map.of(), null, 0, new BlockerData(code, "", 0, 0));
    }
    private static Quote blocked(BlockerData data, String reason) {
        return new Quote(reason, Map.of(), null, 0, data);
    }
}
