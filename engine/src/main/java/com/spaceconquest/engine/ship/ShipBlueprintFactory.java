package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Material;
import com.spaceconquest.engine.habitation.PassengerStasis;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Builds a freely sized blueprint from choices and the owner's structural research and yard capacity. */
public final class ShipBlueprintFactory {
    public record Evaluation(ShipDesign design, ShipDesignValidator.ValidationResult physics, List<String> errors) {
        public Evaluation { errors = List.copyOf(errors); }
        public boolean valid() { return design != null && errors.isEmpty(); }
    }

    private ShipBlueprintFactory() {}

    public static Evaluation evaluate(GameState state, ShipDesignSpecification specification) {
        return evaluate(state, specification, true, -1);
    }

    /** Resolves a blueprint's equipment and armor families to the best researched grades for a build order. */
    public static Evaluation resolveForConstruction(GameState state, ShipDesign blueprint, String realizedDesignId) {
        return resolveGrades(state, blueprint, realizedDesignId, -1);
    }

    private static Evaluation resolveGrades(GameState state, ShipDesign blueprint, String realizedDesignId,
                                            int complexityLimitOverride) {
        return resolveGrades(state, blueprint, realizedDesignId, complexityLimitOverride, null);
    }

    private static Evaluation resolveGrades(GameState state, ShipDesign blueprint, String realizedDesignId,
                                            int complexityLimitOverride, List<String> selectedModules) {
        if (blueprint == null || realizedDesignId == null || realizedDesignId.isBlank())
            return invalid("A blueprint and realized design ID are required");
        ShipDesignSpecification base = new ShipDesignSpecification(blueprint.id(), blueprint.name(),
                blueprint.ownerEntityId(), blueprint.role(), blueprint.hullMaterialId(),
                blueprint.equippedModuleIds(), blueprint.armorMaterialId(), blueprint.armorThicknessCm(),
                blueprint.hullFrame() == null ? null : blueprint.hullFrame().totalSlots(),
                blueprint.assembly() == null ? List.of() : blueprint.assembly().identities(),
                blueprint.missionProfile(), blueprint.returnProtectionMaterialId(), blueprint.hullGeometry(), blueprint.designation());
        List<String> modules = selectedModules == null ? base.moduleIds().stream()
                .map(id -> ShipApplicationProduction.highestResearchedVariant(state, base.ownerEntityId(), id)).toList()
                : List.copyOf(selectedModules);
        String armor = com.spaceconquest.engine.ArmorRating.highestResearchedGrade(state, base.ownerEntityId(), base.armorMaterialId());
        var resolved = new ShipDesignSpecification(realizedDesignId, base.name(), base.ownerEntityId(), base.role(),
                base.hullMaterialId(), modules, armor, base.armorThicknessCm(), base.hullCapacity(),
                base.installationIds(), base.missionProfile(), base.returnProtectionMaterialId(), base.hullGeometry(), base.designation());
        return evaluate(state, resolved, false, complexityLimitOverride);
    }

    /** Resolves upgrade grades without requiring a refit hangar to meet new-build complexity limits. */
    public static Evaluation resolveForRefit(GameState state, ShipDesign blueprint, String realizedDesignId) {
        return resolveGrades(state, blueprint, realizedDesignId, Integer.MAX_VALUE);
    }

    /** Resolves the requested blueprint with a caller-selected researched grade for each module. */
    public static Evaluation resolveForRefit(GameState state, ShipDesign blueprint, String realizedDesignId,
                                               List<String> selectedModules) {
        if (blueprint == null || selectedModules == null
                || selectedModules.size() != blueprint.equippedModuleIds().size())
            return invalid("Selected refit equipment must match the blueprint module list");
        for (int index = 0; index < selectedModules.size(); index++) {
            if (!java.util.Objects.equals(ShipApplicationProduction.blueprintModuleId(selectedModules.get(index)),
                    ShipApplicationProduction.blueprintModuleId(blueprint.equippedModuleIds().get(index))))
                return invalid("Selected refit equipment must use the blueprint's module families");
        }
        return resolveGrades(state, blueprint, realizedDesignId, Integer.MAX_VALUE, selectedModules);
    }

    private static Evaluation evaluate(GameState state, ShipDesignSpecification specification,
                                       boolean normalizeGrades, int complexityLimitOverride) {
        List<String> errors = new ArrayList<>();
        if (state == null || specification == null) return invalid("A game state and design specification are required");
        if (blank(specification.id()) || blank(specification.name()) || blank(specification.ownerEntityId()))
            return invalid("A blueprint ID, name and owner are required");
        if (!specification.installationIds().isEmpty() && (specification.installationIds().size() != specification.moduleIds().size()
                || specification.installationIds().stream().anyMatch(ShipBlueprintFactory::blank)
                || specification.installationIds().stream().distinct().count() != specification.installationIds().size())) return invalid("Component installation identities must be unique and match the module list");
        String ownerId = specification.ownerEntityId();
        var owner = com.spaceconquest.engine.economy.EconomicOwnership.empireFor(state, ownerId);
        var corporation = state.corporations().stream().filter(corp -> ownerId.equals(corp.id())).findFirst().orElse(null);
        boolean corporate = corporation != null;
        boolean independentNation = corporation != null && corporation.isIndependentNation();
        if (owner == null && !independentNation || owner != null && corporate
                && !com.spaceconquest.engine.economy.EconomicOwnership.corporationsAllowed(owner))
            return invalid("Blueprints require an empire or an affiliated corporation in a compatible society");
        List<String> known = state.developmentKnowledge().knownIds(state, ownerId).stream().toList();
        if (!Double.isFinite(specification.armorThicknessCm()) || specification.armorThicknessCm() < 0)
            return invalid("Armor thickness must be a nonnegative finite value");
        List<String> moduleIds = normalizeGrades ? specification.moduleIds().stream()
                .map(ShipApplicationProduction::blueprintModuleId).toList() : specification.moduleIds();
        String armorMaterialId = normalizeGrades
                ? com.spaceconquest.engine.ArmorRating.blueprintGradeOne(specification.armorMaterialId())
                : specification.armorMaterialId();
        ShipDesignSpecification blueprint = new ShipDesignSpecification(specification.id(), specification.name(),
                specification.ownerEntityId(), specification.role(), specification.hullMaterialId(), moduleIds,
                armorMaterialId, specification.armorThicknessCm(), specification.hullCapacity(),
                specification.installationIds(), specification.missionProfile(),
                specification.returnProtectionMaterialId(), specification.hullGeometry(), specification.designation());
        List<ShipModule> modules = new ArrayList<>();
        for (String id : moduleIds) {
            ShipModule module = ShipComponentCatalog.module(id);
            if (module == null) errors.add("Unknown component: " + id);
            else modules.add(ShipApplicationProduction.optimize(state, ownerId, module));
        }
        if (!errors.isEmpty()) return new Evaluation(null, null, errors);
        if (moduleIds.stream().filter(PropulsionCatalog::isMainDrive).count() != 1)
            errors.add("A new blueprint requires exactly one recognized main drive");
        if (!PropulsionCatalog.researched(moduleIds, known))
            errors.add("The selected propulsion drive has not been researched");
        if (!ShipComponentCatalog.powerResearched(moduleIds, known))
            errors.add("The selected electrical source has not been researched");
        if (!SensorModuleCatalog.researched(moduleIds, known))
            errors.add("The selected sensor module has not been researched");
        if (!CombatModuleCatalog.researched(moduleIds, known))
            errors.add("The selected combat module has not been researched");
        if (!ShipRepairModuleCatalog.researched(moduleIds, known))
            errors.add("Ship repair workshops require electricity, industrial production and robotics research");
        if (!ShipMiningModuleCatalog.researched(moduleIds, known))
            errors.add("Mining equipment requires its technological application and prerequisites");
        if (!ShipApplicationProduction.moduleRequirementsMet(state, ownerId, moduleIds))
            errors.add("Selected ship equipment requires higher Electronics or Computer development");
        if (!ChemicalFreighterCatalog.researched(moduleIds, known))
            errors.add("Compact freighter equipment requires electricity and industrial production research");
        if (!ChemicalFreighterCatalog.compatible(moduleIds))
            errors.add("The conditioned long-range tank requires a supported chemical mixture within its volume limit");
        if (moduleIds.stream().anyMatch(id -> ShipSupplyCatalog.STORAGE_IDS.contains(id)
                || ShipSupplyCatalog.TRANSFER_PUMP.equals(id)) && !known.contains("electricity"))
            errors.add("Dedicated supply storage and transfer equipment require electricity research");
        if (moduleIds.contains(PassengerStasis.MODULE_ID)
                && !known.contains(PassengerStasis.TECHNOLOGY_ID))
            errors.add("Cryogenic stasis has not been researched");
        Material hull;
        Material armor;
        List<Material> materials;
        try {
            materials = DataModelLoader.loadMaterials();
            hull = material(materials, specification.hullMaterialId());
            armor = material(materials, armorMaterialId);
        } catch (IOException e) {
            return invalid("Cannot load structural materials");
        }
        if (hull == null || armor == null) return invalid("Hull and armor must use known structural materials");
        if (!com.spaceconquest.engine.ArmorRating.productionResearched(state, ownerId, armor.id()))
            errors.add("The selected armor plate production application has not been researched");
        var environment = launchEnvironment(state, owner != null ? owner.controlledSystemIds()
                : corporation.controlledSystemIds());
        int capacity = specification.hullCapacity() == null ? HullTechnology.initialCapacity() : specification.hullCapacity();
        int maxCapacity = HullTechnology.maximumCapacity(state, ownerId);
        if (capacity > maxCapacity)
            return invalid("Hull capacity exceeds researched structural engineering limit of " + maxCapacity);
        if (!HullTechnology.supportsStructuralMaterial(state, ownerId, hull.id(), capacity))
            return invalid("Selected structural stock is not available for this hull design");
        var frame = HullTechnology.frame(state, ownerId, hull.id(), capacity);
        if (frame == null) return invalid("Hull capacity exceeds researched structural engineering limit of " + HullTechnology.maximumCapacity(state, ownerId));
        double maximumArmorThicknessCm = HullTechnology.maximumArmorThicknessCm(frame);
        if (specification.armorThicknessCm() > maximumArmorThicknessCm)
            return invalid("Armor thickness exceeds the selected hull technology limit of " + maximumArmorThicknessCm + " cm");
        hull = material(materials, frame.structuralMaterialId());
        if (hull == null) return invalid("The researched frame recipe references an unknown structural stock material");
        var hullGeometry = specification.hullGeometry() == null ? HullTechnology.defaultGeometry(frame) : specification.hullGeometry();
        if (hullGeometry == null || !HullTechnology.geometryFits(frame, hullGeometry))
            return invalid("Hull geometry does not provide the minimum interior volume for this frame capacity");
        var returnProtection = returnProtection(state, ownerId, known, specification, materials, frame, hullGeometry);
        if (returnProtection.error() != null) return invalid(returnProtection.error());
        if (!frame.applicationId().isBlank()
                && !ShipApplicationProduction.requirementsMet(state, ownerId, frame.applicationId()))
            return invalid("The selected hull frame requires higher Electronics or Computer development");
        var physics = new ShipDesignValidator().validate(ShipRole.GENERAL_PURPOSE, frame,
                modules, hull, armor, specification.armorThicknessCm(), environment.gravity(), environment.pressure(),
                complexityLimitOverride < 0 ? ShipManufacturingCapacity.forOwner(state, ownerId) : complexityLimitOverride,
                returnProtection.massKg(), hullGeometry);
        if (!environment.surface()) physics = new ShipDesignValidator.ValidationResult(physics.isValid(), false,
                physics.structuralIntegrity(), physics.powerBalanceKw(), physics.totalDryMassKg(),
                physics.maxCargoMassKg(), physics.fuelCapacityKg(), physics.totalThrustN(), 0,
                physics.validationErrors());
        errors.addAll(physics.validationErrors());
        if (!ShipDesignPolicy.current().allowsDesign(specification.designation(), moduleIds))
            errors.add("Civilian designs may install at most "
                    + ShipDesignPolicy.current().maximumCivilianWeaponModules() + " weapon modules");
        errors.addAll(missionProfileErrors(specification.missionProfile(), physics.maxCargoMassKg(), physics.fuelCapacityKg()));
        if (!errors.isEmpty()) return new Evaluation(null, physics, errors);
        ShipDesign design = new ShipDesign(specification.id(), specification.name(), ownerId, ShipRole.GENERAL_PURPOSE,
                hull.id(), moduleIds, armor.id(), specification.armorThicknessCm(),
                physics.totalDryMassKg(), physics.maxCargoMassKg(), physics.fuelCapacityKg(), physics.powerBalanceKw(),
                physics.structuralIntegrity(), environment.surface() ? physics.minLaunchThrustRequiredN() : 0,
                physics.totalThrustN(), environment.surface() && physics.isLaunchCapable(), corporate,
                ShipBlueprintAssembly.manufacturingProfile(state, ownerId, modules, physics.totalDryMassKg(), frame),
                ShipPowerProfile.capture(state, ownerId, modules), ShipSensorProfile.capture(modules), CombatModuleCatalog.capture(modules), frame,
                ShipBlueprintAssembly.capture(state, blueprint, frame, physics.totalDryMassKg(), modules, hullGeometry),
                specification.missionProfile(), specification.returnProtectionMaterialId(), hullGeometry, specification.designation());
        return new Evaluation(design, physics, errors);
    }

    private record ReturnProtection(double massKg, java.util.Map<String, Double> materialsKg, String error) {}

    private static ReturnProtection returnProtection(GameState state, String ownerId, List<String> known,
            ShipDesignSpecification specification, List<Material> materials, ShipHullFrame frame,
            ShipHullGeometry geometry) {
        String materialId = specification.returnProtectionMaterialId();
        if (materialId == null) return new ReturnProtection(0, java.util.Map.of(), null);
        var policy = HullTechnology.assemblyTechnology(frame);
        Material stock = materialById(materials, materialId);
        if (stock == null || policy.returnProtectionMaterialFamily() == null
                || !policy.returnProtectionMaterialFamily().equals(stock.gradeFamily()))
            return new ReturnProtection(0, java.util.Map.of(), "Selected whole-vehicle return protection stock is not available for this hull design");
        String applicationId = policy.returnProtectionApplicationId();
        if (!known.contains(applicationId))
            return new ReturnProtection(0, java.util.Map.of(), "Whole-vehicle return protection production has not been researched");
        if (!com.spaceconquest.engine.technology.ApplicationProduction.isAvailable(state, ownerId,
                com.spaceconquest.engine.technology.ApplicationProduction.researchOwnerType(state, ownerId), applicationId))
            return new ReturnProtection(0, java.util.Map.of(), "Whole-vehicle return protection application prerequisites are not met");
        if (policy.returnProtectionKgPerSquareMeter() <= 0)
            return new ReturnProtection(0, java.util.Map.of(), "This hull application does not define whole-vehicle return protection coverage");
        double requiredTileStockKg = geometry.externalSurfaceAreaM2() * policy.returnProtectionKgPerSquareMeter();
        var materialsKg = new java.util.HashMap<String, Double>();
        materialsKg.put(materialId, requiredTileStockKg);
        double attachmentMassKg = 0;
        for (var entry : policy.returnProtectionAttachmentMaterialsKgPerSquareMeter().entrySet()) {
            String application = policy.returnProtectionAttachmentApplicationIds().get(entry.getKey());
            if (materialById(materials, entry.getKey()) == null
                    || !known.contains(application)
                    || !com.spaceconquest.engine.technology.ApplicationProduction.isAvailable(state, ownerId,
                    com.spaceconquest.engine.technology.ApplicationProduction.researchOwnerType(state, ownerId), application))
                return new ReturnProtection(0, java.util.Map.of(), "Whole-vehicle return-protection attachment production is unavailable");
            double amount = geometry.externalSurfaceAreaM2() * entry.getValue();
            materialsKg.put(entry.getKey(), amount);
            attachmentMassKg += amount;
        }
        return new ReturnProtection(requiredTileStockKg + attachmentMassKg, java.util.Map.copyOf(materialsKg), null);
    }

    private static List<String> missionProfileErrors(ShipMissionProfile profile, double cargoCapacityKg,
                                                     double fuelCapacityKg) {
        if (profile == ShipMissionProfile.GENERAL_PURPOSE) return List.of();
        List<String> errors = new ArrayList<>();
        if (cargoCapacityKg <= 0)
            errors.add("Orbital launcher and freight shuttle profiles require a payload or cargo hold");
        if (fuelCapacityKg <= 0)
            errors.add("Orbital launcher and freight shuttle profiles require propulsion fuel capacity");
        return errors;
    }

    private record LaunchEnvironment(double gravity, double pressure, boolean surface) {}

    private static LaunchEnvironment launchEnvironment(GameState state, List<String> controlledSystems) {
        for (var system : state.solarSystems()) {
            if (!controlledSystems.contains(system.id())) continue;
            for (var planet : system.planets()) {
                if ("gas_giant".equals(planet.type()) || !Double.isFinite(planet.gravity()) || planet.gravity() <= 0) continue;
                return new LaunchEnvironment(planet.gravity(), "none".equalsIgnoreCase(planet.atmosphere()) ? 0 : 1, true);
            }
        }
        return new LaunchEnvironment(0.1, 0, false);
    }

    private static Material material(List<Material> materials, String id) {
        return materials.stream().filter(material -> material.id().equals(id) && material.strength() > 0)
                .findFirst().orElse(null);
    }

    private static Material materialById(List<Material> materials, String id) {
        return materials.stream().filter(material -> material.id().equals(id)).findFirst().orElse(null);
    }

    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static Evaluation invalid(String error) { return new Evaluation(null, null, List.of(error)); }
}
