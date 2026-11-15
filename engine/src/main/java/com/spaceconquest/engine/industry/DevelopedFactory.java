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
    private DevelopedFactory() {}
    public static FactoryInstallation installation(IndustrialFacility facility) {
        return facility.productionEquipment() == null ? null : facility.productionEquipment().installation();
    }
    public static IndustryRecipeCatalog.Recipe recipe(IndustrialFacility facility) {
        var installed = installation(facility);
        if (installed == null) return IndustryRecipeCatalog.find(facility.applicationId());
        var definition = DevelopmentKnowledge.definition(facility.applicationId());
        var generation = definition == null ? null : definition.generation(installed.sophistication());
        return generation == null ? null : generation.recipe();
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
        return (double) facility.productionEquipment().parallelLines() / generation.equipmentTemplate(facility.applicationId()).parallelLines();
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
        String affiliation = state.corporations().stream().filter(c -> c.id().equals(owner)).map(Corporation::empireId).findFirst().orElse(owner);
        String system = ConstructionMaterials.systemForBody(state, body);
        if (system == null) system = state.orbitalStations().stream().filter(s -> s.id().equals(body)).map(s -> s.systemId()).findFirst().orElse(null);
        String siteSystem = system;
        if (siteSystem == null || state.empires().stream().noneMatch(e -> e.id().equals(affiliation) && e.controlledSystemIds().contains(siteSystem)))
            return blocked(BlockerCode.SITE_NOT_CONTROLLED, "Construction requires a controlled system and a known site");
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
        var priorSize = expand ? generation.size(prior.size()) : null;
        if (expand && priorSize == null) return blocked(BlockerCode.SIZE_LEVEL_UNAVAILABLE, "Existing size level is no longer defined");
        if (existing != null && state.industryAccounts().stream().anyMatch(a -> a.facilityId().equals(existing.id())
                && a.farmingState().cultivatedBatches() > 0)) return blocked(BlockerCode.ACTIVE_CROPS, "Harvest active crops before changing installed equipment");
        double pools = existing == null ? 1 : equipmentPools(existing);
        var bill = new HashMap<String, Double>();
        String empireId = state.corporations().stream().filter(c -> c.id().equals(owner)).map(Corporation::empireId).findFirst().orElse(owner);
        double costMultiplier = ApplicationProduction.modifiers(state, empireId, application, level).costMultiplier();
        var embodiedIncrement = new HashMap<String, Double>();
        targetSize.materialsKg().forEach((id, kg) -> {
            double additional = Math.max(0, kg - (priorSize == null ? 0 : priorSize.materialsKg().getOrDefault(id, 0.0)));
            if (additional > 0) {
                double constructionKg = additional * costMultiplier * pools;
                bill.put(id, constructionKg);
                embodiedIncrement.put(id, constructionKg);
            }
        });
        var acquired = new ArrayList<FactoryInstallation.Machine>();
        var hub = existing == null
                ? state.commercialHubs().stream().filter(h -> h.entityId().equals(body)).findFirst().orElse(null)
                : FacilityMarketAccess.hub(state, existing);
        if (hub == null) return blocked(BlockerCode.NO_CONSTRUCTION_INVENTORY, "No construction inventory at the site");
            var materials = catalog.stream().filter(m -> m.equipment() != null)
                    .sorted(Comparator.comparingInt((Material m) -> m.equipment().level()).thenComparing(Material::id)).toList();
            for (var need : targetSize.equipment()) {
                double retained = !expand ? 0 : prior.machinery().stream().filter(m -> m.type().equals(need.type())
                        && m.level() >= need.minimumLevel()).mapToDouble(FactoryInstallation.Machine::kg).sum();
                double remaining = Math.max(0, need.quantityKg() * pools - retained);
                for (var material : materials) {
                    if (!material.equipment().type().equals(need.type()) || material.equipment().level() < need.minimumLevel()) continue;
                    var order = hub.activeOrders().get(material.id());
                    double take = Math.min(remaining, Math.max(0, (order == null ? 0 : order.supplyKg()) - bill.getOrDefault(material.id(), 0.0)));
                    if (take > 0) {
                        bill.merge(material.id(), take, Double::sum);
                        acquired.add(new FactoryInstallation.Machine(material.id(), need.type(), material.equipment().level(), take,
                                EquipmentRecoveryCatalog.outputsKgPerInputKg(material.id())));
                        remaining -= take;
                    }
                }
                if (remaining > 1e-6) return blocked(new BlockerData(BlockerCode.EQUIPMENT_MISSING,
                        need.type(), need.minimumLevel(), remaining), "Missing " + need.type() + " equipment at level "
                        + need.minimumLevel() + ": " + remaining + " kg");
            }
        var active = new ArrayList<FactoryInstallation.Machine>();
        var retired = new ArrayList<FactoryInstallation.Machine>();
        if (prior != null) { retired.addAll(prior.retiredMachinery()); if (expand) active.addAll(prior.machinery()); else retired.addAll(prior.machinery()); }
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
        generation.constructionRecoveryProfiles().forEach((material, profile) -> {
            recovery.put(material, profile.outputsKgPerInputKg());
            residualRecovery.put(material, profile.residualKgPerInputKg());
        });
        var installed = new FactoryInstallation(level, size, active, retired, embodied, recovery, residualRecovery,
                prior == null ? Map.of() : prior.installedMaterialGradeMassKg(),
                prior == null ? Map.of() : prior.installedMaterialSourcesKg(),
                prior == null ? List.of() : prior.constructionMaterialReceipts());
        double work = expand ? targetSize.expansionWork() - priorSize.expansionWork() : targetSize.constructionWork();
        if (work <= 0) return blocked(BlockerCode.EXPANSION_WORK_UNDEFINED, "Application must declare increasing expansion work for larger size levels");
        var equipment = expand ? existing.productionEquipment() : generation.equipmentTemplate(application);
        if (!expand && existing != null) equipment = new ProductionEquipment(equipment.id(), equipment.processType(), equipment.workUnitsPerDay(),
                equipment.referenceOperators(), equipment.operatorProfession(), equipment.autonomousFraction(), equipment.operatorSkill(),
                Math.toIntExact(Math.round(equipment.parallelLines() * pools)), null);
        equipment = equipment.withInstallation(installed);
        if (!FarmingDefinition.canInstall(state, application, body, existing == null ? "" : existing.id(), 1, equipment))
            return blocked(BlockerCode.CULTIVATION_SPACE_UNAVAILABLE, "Cultivation site or reserved space is unavailable");
        return new Quote("", bill, equipment, work * costMultiplier * pools);
    }
    private static Quote blocked(BlockerCode code, String reason) {
        return new Quote(reason, Map.of(), null, 0, new BlockerData(code, "", 0, 0));
    }
    private static Quote blocked(BlockerData data, String reason) {
        return new Quote(reason, Map.of(), null, 0, data);
    }
}
