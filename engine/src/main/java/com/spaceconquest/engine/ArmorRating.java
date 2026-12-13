package com.spaceconquest.engine;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Shared armor strength scale where one centimeter of steel has a rating of one. */
public final class ArmorRating {
    private static final Map<String, Material> MATERIALS = loadMaterials();
    private static final List<Technology> TECHNOLOGIES = loadTechnologies();
    private static final Map<String, ProductionUnlock> PRODUCTION_UNLOCKS = loadProductionUnlocks(TECHNOLOGIES);
    private static final double STEEL_STRENGTH = strengthOf("steel");
    private static final double STEEL_DENSITY = densityOf("steel");

    private ArmorRating() {}

    private record ProductionUnlock(String applicationId, int generation) {}

    public static double calculate(String materialId, double thicknessCm) {
        if (!Double.isFinite(thicknessCm) || thicknessCm < 0) return 0;
        return thicknessCm * strengthOf(materialId) / STEEL_STRENGTH;
    }

    /** Returns the selected material density relative to steel for equal armor volume. */
    public static double densityRatio(String materialId) {
        return densityOf(materialId) / STEEL_DENSITY;
    }

    /** Returns armor mass per square meter using catalog density in tonnes per cubic meter. */
    public static double massKgPerSquareMeter(String materialId, double thicknessCm) {
        if (!Double.isFinite(thicknessCm) || thicknessCm < 0) return 0;
        return densityOf(materialId) * 1000 * thicknessCm / 100;
    }

    public static boolean knownMaterial(String materialId) {
        return materialId != null && armorSuitable(MATERIALS.get(materialId));
    }

    /** Allows existing saved station and ship designs to retain material-based armor values. */
    public static boolean hasPhysicalArmorProperties(String materialId) {
        Material material = materialId == null ? null : MATERIALS.get(materialId);
        return material != null && Double.isFinite(material.strength()) && material.strength() > 0
                && Double.isFinite(material.weightPerUnit()) && material.weightPerUnit() > 0;
    }

    public static List<String> knownMaterialIds() {
        return MATERIALS.values().stream().filter(ArmorRating::armorSuitable)
                .sorted(java.util.Comparator.comparingDouble(ArmorRating::effectiveStrength).reversed()
                        .thenComparingInt(Material::grade)
                        .thenComparing(Material::id))
                .map(Material::id).toList();
    }

    /** Returns armor products whose application and required production generation are researched. */
    public static List<String> availableMaterialIds(GameState state, String ownerId) {
        return knownMaterialIds().stream().filter(id -> productionResearched(state, ownerId, id)).toList();
    }

    /** The explicitly selected baseline plate remains available as the opening armor option. */
    public static boolean productionResearched(GameState state, String ownerId, String materialId) {
        if (materialId != null && materialId.equals(defaultMaterialId())) return true;
        if (state == null || ownerId == null || ownerId.isBlank()) return false;
        ProductionUnlock unlock = PRODUCTION_UNLOCKS.get(materialId);
        var ownerType = com.spaceconquest.engine.technology.ApplicationProduction.researchOwnerType(state, ownerId);
        if (unlock == null || !com.spaceconquest.engine.technology.ApplicationProduction.canResearch(
                state, ownerId, ownerType, unlock.applicationId(), true, TECHNOLOGIES))
            return false;
        return unlock.generation() < 1 || state.developmentKnowledge().level(state, ownerId, unlock.applicationId())
                >= unlock.generation();
    }

    /** Resolves a selected plating family to its highest researched production grade. */
    public static String highestResearchedGrade(GameState state, String ownerId, String materialId) {
        Material selected = MATERIALS.get(materialId);
        if (selected == null || selected.gradeFamily() == null || state == null) return materialId;
        return MATERIALS.values().stream().filter(candidate -> selected.gradeFamily().equals(candidate.gradeFamily()))
                .filter(candidate -> productionResearched(state, ownerId, candidate.id()))
                .max(java.util.Comparator.comparingInt(Material::grade))
                .map(Material::id).orElse(materialId);
    }

    /** Maps a selected plating product to the grade-one product in its material family. */
    public static String blueprintGradeOne(String materialId) {
        Material selected = MATERIALS.get(materialId);
        if (selected == null || selected.gradeFamily() == null) return materialId;
        return MATERIALS.values().stream().filter(candidate -> selected.gradeFamily().equals(candidate.gradeFamily()))
                .filter(candidate -> candidate.grade() == 1).map(Material::id).findFirst().orElse(materialId);
    }

    /** Selects the plating explicitly marked as the default in material data. */
    public static String defaultMaterialId() {
        var defaults = MATERIALS.values().stream().filter(ArmorRating::armorSuitable)
                .filter(Material::defaultArmorPlating).map(Material::id).toList();
        if (defaults.size() != 1)
            throw new IllegalStateException("Exactly one default armor plating must be defined in material data");
        return defaults.getFirst();
    }

    private static double strengthOf(String materialId) {
        Material material = MATERIALS.get(materialId);
        if (material == null || material.strength() <= 0)
            throw new IllegalArgumentException("Unknown or unsuitable armor material: " + materialId);
        return effectiveStrength(material);
    }

    private static double effectiveStrength(Material material) {
        String baseMaterialId = material.armorBaseMaterialId();
        if (baseMaterialId == null || baseMaterialId.isBlank()) return material.strength();
        Material base = MATERIALS.get(baseMaterialId);
        Material gradeOne = MATERIALS.values().stream().filter(candidate -> candidate.armorEligible()
                        && candidate.gradeFamily() != null && candidate.gradeFamily().equals(material.gradeFamily())
                        && candidate.grade() == 1)
                .findFirst().orElse(null);
        if (base == null || gradeOne == null || gradeOne.strength() <= 0)
            throw new IllegalArgumentException("Armor plating references an invalid base material: " + material.id());
        return base.strength() * material.strength() / gradeOne.strength();
    }

    private static double densityOf(String materialId) {
        Material material = MATERIALS.get(materialId);
        if (material == null || !Double.isFinite(material.weightPerUnit()) || material.weightPerUnit() <= 0)
            throw new IllegalArgumentException("Unknown or unsuitable armor density: " + materialId);
        return material.weightPerUnit();
    }

    private static boolean armorSuitable(Material material) {
        return material != null && material.armorEligible()
                && Double.isFinite(material.strength()) && material.strength() > 0
                && Double.isFinite(material.weightPerUnit()) && material.weightPerUnit() > 0;
    }

    private static Map<String, Material> loadMaterials() {
        try {
            Map<String, Material> materials = DataModelLoader.loadMaterials().stream().collect(Collectors.toUnmodifiableMap(
                    Material::id, Function.identity(), (first, duplicate) -> first));
            validateArmorFamilies(materials);
            return materials;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load armor material data", exception);
        }
    }

    private static List<Technology> loadTechnologies() {
        try {
            return List.copyOf(DataModelLoader.loadTechnologies());
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load armor production application data", exception);
        }
    }

    private static Map<String, ProductionUnlock> loadProductionUnlocks(List<Technology> technologies) {
        var unlocks = new java.util.HashMap<String, ProductionUnlock>();
        for (var technology : technologies) for (var application : technology.applications()) {
            if (application.development() != null) for (var generation : application.development().generations()) {
                var recipe = generation.recipe();
                if (recipe != null) recipe.outputsKg().keySet().stream()
                        .filter(id -> MATERIALS.containsKey(id) && MATERIALS.get(id).armorEligible())
                        .forEach(id -> unlocks.putIfAbsent(id, new ProductionUnlock(application.id(), generation.level())));
            }
            var recipe = application.productionRecipe();
            if (recipe != null) recipe.outputsKg().keySet().stream()
                    .filter(id -> MATERIALS.containsKey(id) && MATERIALS.get(id).armorEligible())
                    .forEach(id -> unlocks.putIfAbsent(id, new ProductionUnlock(application.id(), 0)));
        }
        return Map.copyOf(unlocks);
    }

    private static void validateArmorFamilies(Map<String, Material> materials) {
        var armorProducts = materials.values().stream().filter(Material::armorEligible).toList();
        var families = armorProducts.stream().collect(Collectors.groupingBy(Material::gradeFamily));
        for (var familyEntry : families.entrySet()) {
            var family = familyEntry.getValue();
            var gradeOnes = family.stream().filter(material -> material.grade() == 1).toList();
            if (gradeOnes.size() != 1)
                throw new IllegalStateException("Armor family must define exactly one grade-one product: "
                        + familyEntry.getKey());
            String baseId = gradeOnes.getFirst().armorBaseMaterialId();
            Material base = materials.get(baseId);
            if (base == null || !Double.isFinite(base.strength()) || base.strength() <= 0)
                throw new IllegalStateException("Armor family has an invalid base material: " + familyEntry.getKey());
            for (Material product : family) {
                if (!baseId.equals(product.armorBaseMaterialId()))
                    throw new IllegalStateException("Armor family mixes base materials: " + familyEntry.getKey());
                if (family.stream().filter(candidate -> candidate.grade() == product.grade()).count() != 1)
                    throw new IllegalStateException("Armor family contains a duplicate grade: " + familyEntry.getKey());
            }
            if (Math.abs(gradeOnes.getFirst().strength() - base.strength()) > 1e-6)
                throw new IllegalStateException("Grade-one armor strength must match its base material: " + baseId);
        }
        long defaultCount = armorProducts.stream().filter(Material::defaultArmorPlating).count();
        if (defaultCount != 1)
            throw new IllegalStateException("Exactly one default armor plating must be defined in material data");
    }
}
