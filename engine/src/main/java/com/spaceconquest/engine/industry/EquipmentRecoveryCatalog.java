package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.technology.EquipmentRecoveryProfile;
import java.io.*;
import java.util.*;

/** Application-owned end-of-life routes for installed equipment and embodied factory construction materials. */
public final class EquipmentRecoveryCatalog {
    private EquipmentRecoveryCatalog() {}

    public static Map<String, Double> outputsKgPerInputKg(String equipmentMaterialId) {
        try {
            for (var technology : DataModelLoader.loadTechnologies()) {
                var profile = profile(technology.development(), equipmentMaterialId);
                if (profile != null) return profile.outputsKgPerInputKg();
                for (var application : technology.applications()) {
                    profile = profile(application.development(), equipmentMaterialId);
                    if (profile != null) return profile.outputsKgPerInputKg();
                }
            }
            return Map.of();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static void validate(List<Technology> technologies, List<Material> materials) {
        var catalog = new HashMap<String, Material>();
        materials.forEach(material -> catalog.put(material.id(), material));
        var declared = new HashMap<String, EquipmentRecoveryProfile>();
        var qualifyingByRequirement = new HashMap<String, List<String>>();
        for (var technology : technologies) {
            validate(technology.id(), technology.development(), catalog, declared, qualifyingByRequirement);
            for (var application : technology.applications())
                validate(application.id(), application.development(), catalog, declared, qualifyingByRequirement);
        }
    }

    private static void validate(String applicationId, com.spaceconquest.engine.technology.DevelopmentDefinition definition,
                                 Map<String, Material> materials, Map<String, EquipmentRecoveryProfile> declared,
                                 Map<String, List<String>> qualifyingByRequirement) {
        if (definition == null) return;
        for (var generation : definition.generations()) {
            requireCompleteConstructionRoutes(applicationId, generation);
            Set<String> eligibleConstructionSources = eligibleConstructionSources(generation, materials,
                    qualifyingByRequirement);
            var constructionProfiles = constructionRecoveryProfiles(generation, materials.values());
            for (var entry : constructionProfiles.entrySet()) {
                var source = materials.get(entry.getKey());
                if (source == null || !eligibleConstructionSources.contains(entry.getKey()))
                    throw new IllegalArgumentException("Construction recovery must cover an eligible construction material: " + applicationId);
                validateAssay(entry.getKey(), source, entry.getValue(), materials, applicationId);
            }
            requireCompleteResolvedConstructionRoutes(applicationId, eligibleConstructionSources,
                    constructionProfiles.keySet());
            for (var entry : generation.equipmentRecoveryProfiles().entrySet()) {
            var source = materials.get(entry.getKey());
            if (generation.recipe() == null || source == null || source.equipment() == null
                    || !generation.recipe().outputsKg().containsKey(entry.getKey()) || entry.getValue().residualKgPerInputKg() != 0)
                throw new IllegalArgumentException("Equipment recovery must be declared by its producer and have no untracked residue: " + applicationId);
            if (declared.putIfAbsent(entry.getKey(), entry.getValue()) != null)
                throw new IllegalArgumentException("Duplicate equipment recovery profile: " + entry.getKey());
            validateAssay(entry.getKey(), source, entry.getValue(), materials, applicationId);
            }
        }
    }

    /** Resolves declared recovery yields across qualifying grades without duplicating grade-specific JSON routes. */
    public static Map<String, EquipmentRecoveryProfile> constructionRecoveryProfiles(
            com.spaceconquest.engine.technology.DevelopmentDefinition.Generation generation,
            Collection<Material> catalog) {
        if (generation == null || catalog == null || catalog.isEmpty()) return Map.of();
        var materials = new HashMap<String, Material>();
        catalog.forEach(material -> materials.put(material.id(), material));
        var resolved = new HashMap<>(generation.constructionRecoveryProfiles());
        var requirements = generation.sizes().values().stream()
                .flatMap(size -> size.materialsKg().keySet().stream()).distinct()
                .sorted(Comparator.comparingInt((String id) -> MaterialGradePolicy.minimumGrade(id, catalog))
                        .reversed().thenComparing(Comparator.naturalOrder())).toList();
        for (String requiredId : requirements) {
            var requiredProfile = resolved.get(requiredId);
            if (requiredProfile == null) continue;
            var required = materials.get(requiredId);
            if (required == null) continue;
            for (String sourceId : MaterialGradePolicy.qualifyingMaterialIds(requiredId, catalog)) {
                if (resolved.containsKey(sourceId)) continue;
                var source = materials.get(sourceId);
                if (source == null) continue;
                resolved.put(sourceId, gradeRecoveryProfile(required, source, requiredProfile));
            }
        }
        return Map.copyOf(resolved);
    }

    private static EquipmentRecoveryProfile gradeRecoveryProfile(Material required, Material source,
                                                                  EquipmentRecoveryProfile baseProfile) {
        if (sameAssay(required, source)) return baseProfile;
        double recoveredKgPerInputKg = baseProfile.outputsKgPerInputKg().values().stream()
                .mapToDouble(Double::doubleValue).sum();
        Map<String, Double> outputs = recoveredKgPerInputKg <= 0
                ? Map.of() : Map.of(source.id(), recoveredKgPerInputKg);
        return new EquipmentRecoveryProfile(outputs, baseProfile.residualKgPerInputKg());
    }

    private static void requireCompleteResolvedConstructionRoutes(String applicationId,
            Set<String> eligibleSources, Set<String> resolvedSources) {
        var missing = new TreeSet<>(eligibleSources);
        missing.removeAll(resolvedSources);
        if (!missing.isEmpty())
            throw new IllegalArgumentException("Construction recovery is missing for eligible materials "
                    + missing + " in " + applicationId);
    }

    private static void requireCompleteConstructionRoutes(String applicationId,
            com.spaceconquest.engine.technology.DevelopmentDefinition.Generation generation) {
        if (!generation.facility()) return;
        var sizeOne = generation.size(1);
        if (sizeOne == null || !generation.constructionRecoveryProfiles().keySet().containsAll(sizeOne.materialsKg().keySet())) {
            var missing = sizeOne == null ? Set.of("size-one bill") : new TreeSet<>(sizeOne.materialsKg().keySet());
            if (sizeOne != null) missing.removeAll(generation.constructionRecoveryProfiles().keySet());
            throw new IllegalArgumentException("Construction recovery must cover every factory material in "
                    + applicationId + " level " + generation.level() + ": " + missing);
        }
    }

    private static Set<String> eligibleConstructionSources(
            com.spaceconquest.engine.technology.DevelopmentDefinition.Generation generation,
            Map<String, Material> materials, Map<String, List<String>> qualifyingByRequirement) {
        var eligible = new HashSet<String>();
        for (var size : generation.sizes().values()) {
            for (String requiredId : size.materialsKg().keySet())
                eligible.addAll(qualifyingMaterials(requiredId, materials, qualifyingByRequirement));
        }
        return eligible;
    }

    private static List<String> qualifyingMaterials(String requiredId, Map<String, Material> materials,
                                                     Map<String, List<String>> qualifyingByRequirement) {
        return qualifyingByRequirement.computeIfAbsent(requiredId,
                id -> MaterialGradePolicy.qualifyingMaterialIds(id, materials.values()));
    }

    private static boolean sameAssay(Material first, Material second) {
        var elements = new HashSet<>(first.composition().keySet());
        elements.addAll(second.composition().keySet());
        return elements.stream().allMatch(element -> Math.abs(first.composition().getOrDefault(element, 0.0)
                - second.composition().getOrDefault(element, 0.0)) <= 1e-8);
    }


    private static void validateAssay(String sourceId, Material source, EquipmentRecoveryProfile profile,
                                      Map<String, Material> materials, String applicationId) {
        var result = new HashMap<String, Double>();
        source.composition().forEach((element, fraction) -> result.merge(element, fraction * profile.residualKgPerInputKg(), Double::sum));
        profile.outputsKgPerInputKg().forEach((outputId, ratio) -> {
            var output = materials.get(outputId);
            if (output == null) throw new IllegalArgumentException("Undefined equipment scrap output " + outputId + " in " + applicationId);
            output.composition().forEach((element, percent) -> result.merge(element, percent * ratio, Double::sum));
        });
        var elements = new HashSet<>(source.composition().keySet());
        elements.addAll(result.keySet());
        if (elements.stream().anyMatch(element -> Math.abs(source.composition().getOrDefault(element, 0.0)
                - result.getOrDefault(element, 0.0)) > 1e-8))
            throw new IllegalArgumentException("Equipment scrap must conserve the source assay: " + sourceId);
    }

    private static EquipmentRecoveryProfile profile(com.spaceconquest.engine.technology.DevelopmentDefinition definition,
                                                     String materialId) {
        if (definition == null) return null;
        return definition.generations().stream().map(generation -> generation.equipmentRecoveryProfiles().get(materialId))
                .filter(Objects::nonNull).findFirst().orElse(null);
    }
}
