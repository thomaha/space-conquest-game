package com.spaceconquest.engine;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;

/** Data-defined potential resources and richness for generated planetary bodies. */
public final class PlanetaryGeologyPolicy {
    private static final PlanetaryGeologyPolicy INSTANCE = loadPolicy();
    private final Definition definition;
    private final Set<String> naturalMaterialIds;

    private PlanetaryGeologyPolicy(Definition definition, Set<String> naturalMaterialIds) {
        this.definition = definition;
        this.naturalMaterialIds = naturalMaterialIds;
        validateResources();
    }

    public static PlanetaryGeologyPolicy load() {
        return INSTANCE;
    }

    public double geologyFactor(String type) {
        if (type == null) return definition.defaultGeologyFactor();
        return definition.geologyFactors().getOrDefault(type.toLowerCase(Locale.ROOT), definition.defaultGeologyFactor());
    }

    public double reserveMultiplier(String materialId) {
        return definition.reserveMultipliersByResource().getOrDefault(materialId, 1.0);
    }

    public List<String> generateResources(String type, RandomGenerator random) {
        String key = type == null ? "" : type.toLowerCase(Locale.ROOT);
        LinkedHashSet<String> selected = new LinkedHashSet<>(definition.resourceTagsByType().getOrDefault(key, List.of()));
        definition.minorResourceChanceByType().getOrDefault(key, Map.of())
                .forEach((material, chance) -> {
                    if (random.nextDouble() < chance) selected.add(material);
                });
        return selected.stream().filter(naturalMaterialIds::contains).toList();
    }

    private void validateResources() {
        List<String> unknown = new ArrayList<>();
        definition.resourceTagsByType().values().stream().flatMap(List::stream)
                .filter(id -> !naturalMaterialIds.contains(id)).forEach(unknown::add);
        definition.minorResourceChanceByType().values().stream().flatMap(map -> map.keySet().stream())
                .filter(id -> !naturalMaterialIds.contains(id)).forEach(unknown::add);
        if (!unknown.isEmpty()) throw new IllegalStateException("Planetary geology references non-natural materials: " + unknown);
    }

    private static PlanetaryGeologyPolicy loadPolicy() {
        try (InputStream stream = PlanetaryGeologyPolicy.class.getClassLoader().getResourceAsStream("planetary_geology.json")) {
            if (stream == null) throw new IOException("planetary_geology.json not found");
            Definition definition = new ObjectMapper().readValue(stream, Definition.class);
            Set<String> natural = DataModelLoader.loadMaterials().stream().filter(Material::foundInNature)
                    .map(Material::id).collect(java.util.stream.Collectors.toUnmodifiableSet());
            return new PlanetaryGeologyPolicy(definition, natural);
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException("Unable to load planetary geology policy", failure);
        }
    }

    private record Definition(double defaultGeologyFactor, Map<String, Double> geologyFactors,
                              Map<String, List<String>> resourceTagsByType,
                              Map<String, Map<String, Double>> minorResourceChanceByType,
                              Map<String, Double> reserveMultipliersByResource) {}
}
