package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.habitation.PassengerStasis;
import com.spaceconquest.engine.technology.ApplicationProduction;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;

import java.util.List;
import java.util.Map;
import java.util.HashMap;

/** Applies researched development paths to recognized blueprint components. */
public final class ShipApplicationProduction {
    private record TechnologyCatalog(Map<String, ShipModule> modulesById,
                                     Map<String, String> applicationByModuleId,
                                     Map<String, List<String>> moduleIdsByApplication,
                                     Map<String, List<String>> requiredTechnologiesByApplication) {}
    private static volatile TechnologyCatalog technologyCatalog;

    private ShipApplicationProduction() {}

    public static List<String> moduleIdsForApplication(String applicationId) {
        var ids = new java.util.ArrayList<>(technologyModules(applicationId));
        ids.addAll(ShipMiningModuleCatalog.ids().stream().filter(id -> ShipMiningModuleCatalog.application(id).id().equals(applicationId)).toList());
        return ids.stream().distinct().toList();
    }

    public static String highestResearchedModule(String applicationId, GameState state, String ownerId) {
        if (applicationId == null || state == null || ownerId == null) return null;
        int researchedGrade = Math.max(1, state.developmentKnowledge().level(state, ownerId, applicationId));
        return moduleIdsForApplication(applicationId).stream()
                .map(ShipApplicationProduction::technologyModule)
                .filter(java.util.Objects::nonNull)
                .filter(module -> module.manufacturingGrade() <= researchedGrade)
                .filter(module -> moduleRequirementsMet(state, ownerId, List.of(module.id())))
                .max(java.util.Comparator.comparingInt(ShipModule::manufacturingGrade))
                .map(ShipModule::id).orElse(null);
    }

    /** Returns the lowest-grade module representing the same equipment family as the selected variant. */
    public static String blueprintModuleId(String moduleId) {
        ShipModule selected = technologyModule(moduleId);
        String applicationId = applicationId(moduleId);
        if (selected == null || applicationId == null) return moduleId;
        String family = moduleFamily(moduleId);
        return moduleIdsForApplication(applicationId).stream().map(ShipApplicationProduction::technologyModule)
                .filter(java.util.Objects::nonNull)
                .filter(candidate -> family.equals(moduleFamily(candidate.id())))
                .min(java.util.Comparator.comparingInt(ShipModule::manufacturingGrade))
                .map(ShipModule::id).orElse(moduleId);
    }

    /** Resolves a blueprint family to the best researched compatible production grade. */
    public static String highestResearchedVariant(GameState state, String ownerId, String moduleId) {
        ShipModule selected = technologyModule(moduleId);
        String applicationId = applicationId(moduleId);
        if (selected == null || applicationId == null) return moduleId;
        int researchedGrade = Math.max(1, state.developmentKnowledge().level(state, ownerId, applicationId));
        String family = moduleFamily(moduleId);
        return moduleIdsForApplication(applicationId).stream().map(ShipApplicationProduction::technologyModule)
                .filter(java.util.Objects::nonNull)
                .filter(candidate -> family.equals(moduleFamily(candidate.id())))
                .filter(candidate -> candidate.manufacturingGrade() <= researchedGrade)
                .filter(candidate -> moduleRequirementsMet(state, ownerId, List.of(candidate.id())))
                .max(java.util.Comparator.comparingInt(ShipModule::manufacturingGrade))
                .map(ShipModule::id).orElse(moduleId);
    }

    /** Returns researched grades for one selected equipment family, newest first. */
    public static List<String> researchedVariants(GameState state, String ownerId, String moduleId) {
        if (state == null || ownerId == null || moduleId == null) return List.of();
        String applicationId = applicationId(moduleId);
        if (applicationId == null) return List.of(moduleId);
        int researchedGrade = Math.max(1, state.developmentKnowledge().level(state, ownerId, applicationId));
        String family = moduleFamily(moduleId);
        return moduleIdsForApplication(applicationId).stream().map(ShipApplicationProduction::technologyModule)
                .filter(java.util.Objects::nonNull)
                .filter(candidate -> family.equals(moduleFamily(candidate.id())))
                .filter(candidate -> candidate.manufacturingGrade() <= researchedGrade)
                .filter(candidate -> moduleRequirementsMet(state, ownerId, List.of(candidate.id())))
                .sorted(java.util.Comparator.comparingInt(ShipModule::manufacturingGrade).reversed())
                .map(ShipModule::id).toList();
    }

    private static String moduleFamily(String moduleId) {
        return moduleId == null ? "" : moduleId.replaceFirst("_l\\d+$", "");
    }

    public static String applicationId(String moduleId) {
        var mining = ShipMiningModuleCatalog.application(moduleId);
        if (mining != null) return mining.id();
        var combat = CombatModuleCatalog.application(moduleId);
        if (combat != null) return combat.id();
        return technologyApplication(moduleId);
    }

    public static List<String> applicationsProducingMaterials(java.util.Collection<String> materialIds) {
        if (materialIds == null || materialIds.isEmpty()) return List.of();
        var requested = materialIds.stream().filter(id -> id != null && !id.isBlank())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        if (requested.isEmpty()) return List.of();
        return com.spaceconquest.engine.industry.IndustryRecipeCatalog.allDefinedRecipes().stream()
                .filter(recipe -> recipe.outputsKg().keySet().stream().anyMatch(requested::contains))
                .map(com.spaceconquest.engine.industry.IndustryRecipeCatalog.Recipe::applicationId)
                .distinct().sorted().toList();
    }

    public static List<String> moduleRequiredTechnologies(String moduleId) {
        String applicationId = applicationId(moduleId);
        if (applicationId == null) return List.of();
        return technologyCatalog().requiredTechnologiesByApplication().getOrDefault(applicationId, List.of());
    }

    private static String technologyApplication(String moduleId) {
        return moduleId == null ? null : technologyCatalog().applicationByModuleId().get(moduleId);
    }

    public static ShipModule technologyModule(String moduleId) {
        return moduleId == null ? null : technologyCatalog().modulesById().get(moduleId);
    }

    public static List<String> technologyModuleIds() {
        return technologyCatalog().modulesById().keySet().stream().sorted().toList();
    }

    private static TechnologyCatalog technologyCatalog() {
        TechnologyCatalog loaded = technologyCatalog;
        if (loaded != null) return loaded;
        synchronized (ShipApplicationProduction.class) {
            loaded = technologyCatalog;
            if (loaded == null) technologyCatalog = loaded = loadTechnologyCatalog();
        }
        return loaded;
    }

    private static TechnologyCatalog loadTechnologyCatalog() {
        try {
            var applications = DataModelLoader.loadTechnologies().stream()
                    .flatMap(technology -> technology.applications().stream()).toList();
            var materials = DataModelLoader.loadMaterials();
            var modules = new HashMap<String, ShipModule>();
            var applicationByModule = new HashMap<String, String>();
            var modulesByApplication = new HashMap<String, List<String>>();
            var requiredTechnologiesByApplication = new HashMap<String, List<String>>();
            for (var application : applications) {
                var ids = applicationModuleIds(application);
                modulesByApplication.put(application.id(), ids);
                requiredTechnologiesByApplication.put(application.id(), application.requiredTechnologies());
                for (String id : ids) {
                    applicationByModule.putIfAbsent(id, application.id());
                    ShipModule module = technologyModule(application, id, materials);
                    if (module != null) modules.putIfAbsent(id, module);
                }
            }
            return new TechnologyCatalog(Map.copyOf(modules), Map.copyOf(applicationByModule),
                    Map.copyOf(modulesByApplication), Map.copyOf(requiredTechnologiesByApplication));
        } catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }

    private static List<String> applicationModuleIds(com.spaceconquest.engine.TechnicalApplication application) {
        var ids = new java.util.ArrayList<String>(application.shipComponentMaterialsKg().keySet());
        if (application.shipModule() != null) ids.add(application.shipModule().id());
        if (application.combatModule() != null) ids.add(application.combatModule().id());
        if (application.miningModule() != null) ids.add(application.miningModule().id());
        if (application.shipDriveCapability() != null) ids.add(application.shipDriveCapability().moduleId());
        return ids.stream().distinct().sorted().toList();
    }

    private static ShipModule technologyModule(com.spaceconquest.engine.TechnicalApplication application,
                                               String moduleId, List<com.spaceconquest.engine.Material> materials) {
        ShipModule template = moduleTemplate(application);
        if (template == null) return null;
        if (template.id().equals(moduleId)) return template;
        Map<String, Double> bill = application.shipComponentMaterialsKg().get(moduleId);
        if (bill == null) return null;
        var templateMaterial = materials.stream().filter(material -> material.id().equals(template.id())).findFirst().orElse(null);
        var product = materials.stream().filter(material -> material.id().equals(moduleId)).findFirst().orElse(null);
        if (templateMaterial == null || product == null || templateMaterial.gradeFamily() == null
                || !templateMaterial.gradeFamily().equals(product.gradeFamily())
                || product.grade() <= template.manufacturingGrade()
                || Math.abs(bill.values().stream().mapToDouble(Double::doubleValue).sum() - template.dryMassKg()) > 1e-6)
            return null;
        return new ShipModule(moduleId, product.name(), template.slotSize(), template.slotCost(), template.dryMassKg(),
                template.powerDrawKw(), template.powerOutputKw(), template.thrustOutputN(), template.complexityLevel(),
                bill, template.operationalStats(), template.ammunitionId(), product.grade(), template.retirementFeedstockId(),
                template.powerOutputMaterialGradeFamilyId(), template.powerOutputKwByMaterialGrade(),
                template.habitationAtmosphereProfileId(), template.habitationCapacityResidents(),
                template.lifeSupportAtmosphereProfileId(), template.lifeSupportCapacityResidents());
    }

    private static ShipModule moduleTemplate(com.spaceconquest.engine.TechnicalApplication application) {
        if (application.shipModule() != null) return application.shipModule();
        if (application.combatModule() != null) return application.combatModule();
        var drive = application.shipDriveCapability();
        if (drive == null || drive.module() == null) return null;
        var profile = drive.module();
        var stats = new HashMap<>(profile.operationalStats());
        stats.put("driveThrust", profile.thrustOutputN());
        return new ShipModule(drive.moduleId(), profile.name(), profile.slotSize(), profile.slotCost(),
                profile.dryMassKg(), profile.powerDrawKw(), profile.powerOutputKw(), profile.thrustOutputN(),
                profile.complexityLevel(), profile.materialCostsKg(), stats, "", 1);
    }

    /** Control-system choices are identified by application-defined module capability data. */
    public static List<String> controlModuleIds() {
        try {
            var materials = DataModelLoader.loadMaterials();
            return DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                    .flatMap(application -> java.util.stream.Stream.concat(
                                    application.shipModule() == null ? java.util.stream.Stream.empty()
                                            : java.util.stream.Stream.of(application.shipModule().id()),
                                    application.shipComponentMaterialsKg().keySet().stream())
                            .map(id -> technologyModule(application, id, materials)))
                    .filter(module -> module != null
                            && module.operationalStats().getOrDefault("controlModule", 0.0) > 0)
                    .map(ShipModule::id).distinct().sorted().toList();
        } catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }

    public static ShipTankCapability tankCapability(String moduleId) {
        if (moduleId == null) return null;
        try {
            return DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                    .filter(application -> application.shipModule() != null
                            && (application.shipModule().id().equals(moduleId)
                            || application.shipComponentMaterialsKg().containsKey(moduleId)))
                    .map(com.spaceconquest.engine.TechnicalApplication::shipTankCapability)
                    .filter(java.util.Objects::nonNull).findFirst().orElse(null);
        } catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }

    public static List<ShipTankCapability> tankCapabilities() {
        try {
            return DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                    .map(com.spaceconquest.engine.TechnicalApplication::shipTankCapability)
                    .filter(java.util.Objects::nonNull).toList();
        } catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }

    public static String tankModuleForPropellants(java.util.Collection<String> propellantIds) {
        if (propellantIds == null || propellantIds.isEmpty()) return null;
        try {
            return DataModelLoader.loadTechnologies().stream().flatMap(technology -> technology.applications().stream())
                    .filter(application -> application.shipModule() != null && application.shipTankCapability() != null)
                    .filter(application -> application.shipTankCapability().acceptsAll(propellantIds))
                    .map(application -> application.shipModule().id()).findFirst().orElse(null);
        } catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }

    private static List<String> technologyModules(String applicationId) {
        if (applicationId == null || applicationId.isBlank()) return List.of();
        return technologyCatalog().moduleIdsByApplication().getOrDefault(applicationId, List.of());
    }

    /** Checks generation-one product requirements before installing application-backed ship hardware. */
    public static boolean requirementsMet(GameState state, String ownerId, String applicationId) {
        return requirementsMet(state, ownerId, applicationId, 1);
    }

    private static boolean requirementsMet(GameState state, String ownerId, String applicationId, int grade) {
        if (state == null || ownerId == null || applicationId == null) return false;
        var definition = DevelopmentKnowledge.definition(applicationId);
        if (definition == null) return true;
        var generation = definition.generation(Math.max(1, grade));
        return generation != null && state.developmentKnowledge().meets(state, ownerId, generation.productRequirements());
    }

    public static boolean moduleRequirementsMet(GameState state, String ownerId, List<String> moduleIds) {
        if (moduleIds == null) return false;
        return moduleIds.stream().allMatch(moduleId -> {
            String applicationId = applicationId(moduleId);
            if (applicationId == null) return true;
            ShipModule module = technologyModule(moduleId);
            int grade = module == null ? 1 : Math.max(1, module.manufacturingGrade());
            return requirementsMet(state, ownerId, applicationId, grade);
        });
    }

    public static ShipModule optimize(GameState state, String ownerId, ShipModule module) {
        String applicationId = applicationId(module.id());
        if (state == null || applicationId == null) return module;
        var modifiers = ApplicationProduction.modifiersForOwner(state, ownerId, applicationId);
        if (modifiers.effectMultiplier() == 1.0 && modifiers.costMultiplier() == 1.0
                && modifiers.complexityShift() == 0) return module;
        var materialCosts = componentMaterials(applicationId, module);
        Map<String, Double> stats = module.operationalStats();
        var combat = CombatModuleCatalog.application(module.id());
        if (combat == null) combat = ShipMiningModuleCatalog.application(module.id());
        if (combat != null) {
            stats = new HashMap<>(stats);
            for (String stat : combat.effectStats())
                stats.computeIfPresent(stat, (key, value) -> value * modifiers.effectMultiplier());
        }
        if (stats.containsKey("sensorRangeKm")) {
            stats = new HashMap<>(stats);
            stats.computeIfPresent("sensorRangeKm", (key, range) -> range * modifiers.effectMultiplier());
            stats.computeIfPresent("scanStrength", (key, strength) -> strength * modifiers.effectMultiplier());
        }
        if (stats.containsKey("thrusterEfficiency")) {
            stats = new HashMap<>(stats);
            stats.computeIfPresent("thrusterEfficiency", (key, efficiency) -> Math.clamp(efficiency * modifiers.effectMultiplier(), 0, 1));
        }
        if (PassengerStasis.MODULE_ID.equals(module.id()) || "pressurized_cargo_holds".equals(applicationId)) {
            stats = new HashMap<>(stats);
            if (PassengerStasis.MODULE_ID.equals(module.id()))
                stats.put("stasisCapacity", Math.floor(stats.getOrDefault("stasisCapacity",
                        (double) PassengerStasis.PASSENGERS_PER_POD) * modifiers.effectMultiplier() + 0.000001));
            else stats.computeIfPresent("cargoCapacityKg", (key, capacity) -> capacity * modifiers.effectMultiplier());
        }
        return new ShipModule(module.id(), module.name(), module.slotSize(), module.slotCost(),
                module.dryMassKg(), module.powerDrawKw(), module.powerOutputKw() * modifiers.effectMultiplier(),
                module.thrustOutputN() * modifiers.effectMultiplier(),
                Math.max(1, module.complexityLevel() + modifiers.complexityShift()),
                materialCosts, stats, module.ammunitionId(), module.manufacturingGrade(), module.retirementFeedstockId(),
                module.powerOutputMaterialGradeFamilyId(), module.powerOutputKwByMaterialGrade().entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey,
                        entry -> entry.getValue() * modifiers.effectMultiplier())),
                module.habitationAtmosphereProfileId(), module.habitationCapacityResidents(),
                module.lifeSupportAtmosphereProfileId(), module.lifeSupportCapacityResidents());
    }

    private static Map<String, Double> componentMaterials(String applicationId, ShipModule module) {
        try {
            var application = DataModelLoader.loadTechnologies().stream()
                    .flatMap(technology -> technology.applications().stream())
                    .filter(candidate -> candidate.id().equals(applicationId)).findFirst().orElse(null);
            if (application == null) return module.materialCostsKg();
            return application.shipComponentMaterialsKg().getOrDefault(module.id(), module.materialCostsKg());
        } catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }

    /** Returns the finished module product defined by its manufacturing application, if present. */
    public static Map<String, Double> finishedComponentProduct(String applicationId, String moduleId) {
        if (applicationId == null || moduleId == null) return Map.of();
        try {
            var application = DataModelLoader.loadTechnologies().stream()
                    .flatMap(technology -> technology.applications().stream())
                    .filter(candidate -> candidate.id().equals(applicationId)).findFirst().orElse(null);
            if (application == null) return Map.of();
            double quantity = application.productionRecipe() == null ? 0
                    : application.productionRecipe().outputsKg().getOrDefault(moduleId, 0.0);
            if (quantity <= 0 && application.development() != null)
                quantity = application.development().generations().stream()
                        .map(generation -> generation.recipe())
                        .filter(java.util.Objects::nonNull)
                        .mapToDouble(recipe -> recipe.outputsKg().getOrDefault(moduleId, 0.0)).max().orElse(0.0);
            return Double.isFinite(quantity) && quantity > 0 ? Map.of(moduleId, quantity) : Map.of();
        } catch (java.io.IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }

    /** Applies the cost change only to the linked modules' mass share of the provisional ship bill. */
    public static ShipManufacturingProfile profile(GameState state, String ownerId,
                                                   List<ShipModule> optimizedModules, double totalDryMassKg) {
        double costDeltaMass = 0.0;
        int complexity = 1;
        int stasisCapacity = 0;
        var captured = new HashMap<String, com.spaceconquest.engine.technology.ResearchVarianceResult>();
        for (ShipModule module : optimizedModules) {
            complexity = Math.max(complexity, module.complexityLevel());
            if (PassengerStasis.MODULE_ID.equals(module.id()))
                stasisCapacity += (int) Math.max(0, module.operationalStats()
                        .getOrDefault("stasisCapacity", (double) PassengerStasis.PASSENGERS_PER_POD).doubleValue());
            String applicationId = applicationId(module.id());
            if (state != null && applicationId != null) {
                captured.put(applicationId, ApplicationProduction.modifiersForOwner(state, ownerId, applicationId));
                costDeltaMass += module.dryMassKg()
                        * (ApplicationProduction.modifiersForOwner(state, ownerId, applicationId).costMultiplier() - 1.0);
            }
        }
        return new ShipManufacturingProfile(1.0 + costDeltaMass / Math.max(1.0, totalDryMassKg), complexity, stasisCapacity, captured);
    }

    public static boolean developmentChanged(GameState state, ShipDesign design) {
        if (design.hullFrame() != null && !java.util.Objects.equals(design.hullFrame(), HullTechnology.frame(state, design.ownerEntityId(),
                design.hullMaterialId(), design.hullFrame().totalSlots()))) return true;
        if (design.hullFrame() != null && !design.hullFrame().applicationId().isBlank()) {
            String app = design.hullFrame().applicationId();
            var current = ApplicationProduction.modifiersForOwner(state, design.ownerEntityId(), app);
            var previous = design.manufacturingProfile().applicationModifiers().get(app);
            if (current.effectMultiplier() != (previous == null ? 1 : previous.effectMultiplier())
                    || current.costMultiplier() != (previous == null ? 1 : previous.costMultiplier())
                    || current.complexityShift() != (previous == null ? 0 : previous.complexityShift())) return true;
        }
        for (String module : design.equippedModuleIds()) {
            String application = applicationId(module); if (application == null) continue;
            var current = ApplicationProduction.modifiersForOwner(state, design.ownerEntityId(), application);
            var previous = design.manufacturingProfile().applicationModifiers().get(application);
            double effect = previous == null ? 1 : previous.effectMultiplier(), cost = previous == null ? 1 : previous.costMultiplier();
            int complexity = previous == null ? 0 : previous.complexityShift();
            if (current.effectMultiplier() != effect || current.costMultiplier() != cost || current.complexityShift() != complexity) return true;
        }
        return false;
    }
}
