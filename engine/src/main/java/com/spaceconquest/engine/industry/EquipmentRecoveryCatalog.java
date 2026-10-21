package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.technology.EquipmentRecoveryProfile;
import java.io.*;
import java.util.*;

/** Application-owned end-of-life routes for installed equipment materials. */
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
        for (var technology : technologies) {
            validate(technology.id(), technology.development(), catalog, declared);
            for (var application : technology.applications())
                validate(application.id(), application.development(), catalog, declared);
        }
    }

    private static void validate(String applicationId, com.spaceconquest.engine.technology.DevelopmentDefinition definition,
                                 Map<String, Material> materials, Map<String, EquipmentRecoveryProfile> declared) {
        if (definition == null) return;
        for (var generation : definition.generations()) for (var entry : generation.equipmentRecoveryProfiles().entrySet()) {
            var source = materials.get(entry.getKey());
            if (generation.recipe() == null || source == null || source.equipment() == null
                    || !generation.recipe().outputsKg().containsKey(entry.getKey()))
                throw new IllegalArgumentException("Equipment recovery must be declared by the equipment-producing application: " + applicationId);
            if (declared.putIfAbsent(entry.getKey(), entry.getValue()) != null)
                throw new IllegalArgumentException("Duplicate equipment recovery profile: " + entry.getKey());
            validateAssay(entry.getKey(), source, entry.getValue(), materials, applicationId);
        }
    }

    private static void validateAssay(String sourceId, Material source, EquipmentRecoveryProfile profile,
                                      Map<String, Material> materials, String applicationId) {
        var result = new HashMap<String, Double>();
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
