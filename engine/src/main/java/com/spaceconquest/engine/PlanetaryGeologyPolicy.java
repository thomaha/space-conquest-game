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
    public record GeothermalProfile(double geothermalPotentialIndex, boolean activeVolcanism) {}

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

    /** Returns a type-conditioned geothermal site index at Earth mass and reference age. */
    public double geothermalPotentialIndex(String type, RandomGenerator random) {
        return geothermalPotentialIndex(type, definition.geothermalMassReferenceKg(), random);
    }

    /** Returns generated geothermal suitability relative to an Earth-reference index of 1. */
    public double geothermalPotentialIndex(String type, double massKg, RandomGenerator random) {
        return geothermalPotentialIndex(type, massKg, definition.geothermalAgeReferenceGyr(), random);
    }

    /** Returns geothermal suitability adjusted for body age, mass and type. */
    public double geothermalPotentialIndex(String type, double massKg, double ageBillionsOfYears,
                                           RandomGenerator random) {
        return geothermalProfile(type, massKg, ageBillionsOfYears, random).geothermalPotentialIndex();
    }

    public GeothermalProfile geothermalProfile(String type, double massKg, double ageBillionsOfYears,
                                               RandomGenerator random) {
        String key = type == null ? "" : type.toLowerCase(Locale.ROOT);
        var range = definition.geothermalPotentialIndexByType().get(key);
        if (range == null) return new GeothermalProfile(0.0, false);
        double ageFactor = ageFactor(ageBillionsOfYears, definition.geothermalAgeDecayPerGyr(),
                definition.minimumGeothermalAgeFactor(), definition.maximumGeothermalAgeFactor());
        double massFactor = massFactor(massKg);
        double activityChance = definition.volcanicActivityChanceByType().getOrDefault(key, 0.0)
                * massFactor * ageFactor;
        boolean active = activityChance > 0 && random.nextDouble() < Math.min(1.0, activityChance);
        double siteRoll = range.maximum() == range.minimum() ? 1.0 : random.nextDouble();
        double rawPotential = samplePotentialFromRoll(range, 1.0, siteRoll);
        if (active) rawPotential = Math.max(rawPotential, activeVolcanismPotentialFloor(range));
        double potential = rawPotential * ageFactor * massFactor;
        return new GeothermalProfile(potential, active);
    }

    public boolean hasActiveVolcanism(String type, double massKg, double ageBillionsOfYears,
                                      RandomGenerator random) {
        String key = type == null ? "" : type.toLowerCase(Locale.ROOT);
        double chance = definition.volcanicActivityChanceByType().getOrDefault(key, 0.0)
                * massFactor(massKg) * ageFactor(ageBillionsOfYears, definition.geothermalAgeDecayPerGyr(),
                definition.minimumGeothermalAgeFactor(), definition.maximumGeothermalAgeFactor());
        return random.nextDouble() < Math.min(1.0, chance);
    }

    /** Returns tidal-heated geothermal site potential for a moon based on host and orbit. */
    public double moonGeothermalPotentialIndex(String parentType, double parentMassKg, double parentDiameterKm,
                                               double moonOrbitDistanceKm, RandomGenerator random) {
        return moonGeothermalPotentialIndex(parentType, parentMassKg, parentDiameterKm, moonOrbitDistanceKm,
                definition.geothermalAgeReferenceGyr(), random);
    }

    /** Tidal heating is less age-sensitive than residual interior heat on an isolated rocky world. */
    public double moonGeothermalPotentialIndex(String parentType, double parentMassKg, double parentDiameterKm,
                                               double moonOrbitDistanceKm, double ageBillionsOfYears,
                                               RandomGenerator random) {
        return moonGeothermalProfile(parentType, parentMassKg, parentDiameterKm, moonOrbitDistanceKm,
                ageBillionsOfYears, random).geothermalPotentialIndex();
    }

    public GeothermalProfile moonGeothermalProfile(String parentType, double parentMassKg, double parentDiameterKm,
                                                  double moonOrbitDistanceKm, double ageBillionsOfYears,
                                                  RandomGenerator random) {
        String key = parentType == null ? "" : parentType.toLowerCase(Locale.ROOT);
        var range = definition.geothermalPotentialIndexByType().get("moon");
        if (range == null) return new GeothermalProfile(0.0, false);
        double proximity = tidalProximity(parentDiameterKm, moonOrbitDistanceKm);
        double ageFactor = ageFactor(ageBillionsOfYears, definition.tidalAgeDecayPerGyr(),
                definition.minimumTidalAgeFactor(), definition.maximumTidalAgeFactor());
        double massFactor = massFactor(parentMassKg);
        double activityChance = definition.tidalVolcanismChanceByParentType().getOrDefault(key, 0.0)
                * proximity * massFactor * ageFactor;
        boolean active = activityChance > 0 && random.nextDouble() < Math.min(1.0, activityChance);
        double siteRoll = proximity <= 0 || (proximity >= 1 && range.maximum() == range.minimum())
                ? 1.0 : random.nextDouble();
        double rawPotential = samplePotentialFromRoll(range, proximity, siteRoll);
        if (active) rawPotential = Math.max(rawPotential, activeVolcanismPotentialFloor(range));
        double potential = rawPotential * proximity * ageFactor * massFactor;
        return new GeothermalProfile(potential, active);
    }

    private double activeVolcanismPotentialFloor(GeothermalRange range) {
        return range.maximum() * definition.activeVolcanismMinimumPotentialFraction();
    }

    public boolean moonHasActiveVolcanism(String parentType, double parentMassKg, double parentDiameterKm,
                                          double moonOrbitDistanceKm, double ageBillionsOfYears,
                                          RandomGenerator random) {
        String key = parentType == null ? "" : parentType.toLowerCase(Locale.ROOT);
        double proximity = tidalProximity(parentDiameterKm, moonOrbitDistanceKm);
        double ageFactor = ageFactor(ageBillionsOfYears, definition.tidalAgeDecayPerGyr(),
                definition.minimumTidalAgeFactor(), definition.maximumTidalAgeFactor());
        double chance = definition.tidalVolcanismChanceByParentType().getOrDefault(key, 0.0)
                * proximity * massFactor(parentMassKg) * ageFactor;
        return random.nextDouble() < Math.min(1.0, chance);
    }

    private double tidalProximity(double parentDiameterKm, double moonOrbitDistanceKm) {
        double span = definition.tidalActivityFarOrbitParentDiameters()
                - definition.tidalActivityCloseOrbitParentDiameters();
        double orbitDiameters = moonOrbitDistanceKm / Math.max(1e-9, parentDiameterKm);
        return Math.clamp((definition.tidalActivityFarOrbitParentDiameters() - orbitDiameters) / span, 0, 1);
    }

    private double ageFactor(double ageGyr, double decayPerGyr, double minimum, double maximum) {
        if (!Double.isFinite(ageGyr) || ageGyr < 0) return minimum;
        double ageDelta = ageGyr - definition.geothermalAgeReferenceGyr();
        return Math.clamp(Math.exp(-decayPerGyr * ageDelta), minimum, maximum);
    }

    private double massFactor(double massKg) {
        double ratio = massKg / definition.geothermalMassReferenceKg();
        if (!Double.isFinite(ratio) || ratio <= 0) return definition.minimumGeothermalMassFactor();
        return Math.clamp(Math.pow(ratio, definition.geothermalMassExponent()),
                definition.minimumGeothermalMassFactor(), definition.maximumGeothermalMassFactor());
    }

    static double samplePotential(double minimum, double maximum, double activityChance, RandomGenerator random) {
        if (activityChance <= 0 || random.nextDouble() >= Math.min(1, activityChance)) return 0;
        if (maximum == minimum) return minimum;
        return random.nextDouble(minimum, maximum);
    }

    private double samplePotentialFromRoll(GeothermalRange range, double chance, double roll) {
        if (chance <= 0) return 0.0;
        if (chance >= 1 && range.maximum() == range.minimum()) return range.minimum();
        if (roll >= Math.min(1.0, chance)) return 0.0;
        if (range.maximum() == range.minimum()) return range.minimum();
        double normalizedRoll = roll / Math.min(1.0, chance);
        return range.minimum() + (range.maximum() - range.minimum()) * normalizedRoll;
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
            if (definition.volcanicActivityChanceByType().entrySet().stream().anyMatch(entry ->
                    !definition.geothermalPotentialIndexByType().containsKey(entry.getKey())
                            || !Double.isFinite(entry.getValue()) || entry.getValue() < 0 || entry.getValue() > 1))
                throw new IllegalStateException("Invalid volcanic activity chance by planet type");
            if (definition.tidalVolcanismChanceByParentType().values().stream().anyMatch(chance ->
                    !Double.isFinite(chance) || chance < 0 || chance > 1)
                    || definition.geothermalMassReferenceKg() <= 0 || definition.geothermalMassExponent() < 0
                    || definition.minimumGeothermalMassFactor() <= 0
                    || definition.maximumGeothermalMassFactor() < definition.minimumGeothermalMassFactor()
                    || definition.geothermalAgeReferenceGyr() < 0 || definition.geothermalAgeDecayPerGyr() < 0
                    || definition.minimumGeothermalAgeFactor() <= 0
                    || definition.maximumGeothermalAgeFactor() < definition.minimumGeothermalAgeFactor()
                    || definition.tidalAgeDecayPerGyr() < 0 || definition.minimumTidalAgeFactor() <= 0
                    || definition.maximumTidalAgeFactor() < definition.minimumTidalAgeFactor()
                    || definition.tidalActivityCloseOrbitParentDiameters() < 0
                    || definition.tidalActivityFarOrbitParentDiameters() <= definition.tidalActivityCloseOrbitParentDiameters()
                    || !Double.isFinite(definition.activeVolcanismMinimumPotentialFraction())
                    || definition.activeVolcanismMinimumPotentialFraction() <= 0
                    || definition.activeVolcanismMinimumPotentialFraction() > 1)
                throw new IllegalStateException("Invalid geothermal activity scaling");
            Set<String> natural = DataModelLoader.loadMaterials().stream().filter(Material::foundInNature)
                    .map(Material::id).collect(java.util.stream.Collectors.toUnmodifiableSet());
            return new PlanetaryGeologyPolicy(definition, natural);
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException("Unable to load planetary geology policy", failure);
        }
    }

    private record Definition(double defaultGeologyFactor, Map<String, Double> geologyFactors,
                              Map<String, Double> volcanicActivityChanceByType,
                              Map<String, Double> tidalVolcanismChanceByParentType,
                              double geothermalMassReferenceKg, double geothermalMassExponent,
                              double minimumGeothermalMassFactor, double maximumGeothermalMassFactor,
                              double geothermalAgeReferenceGyr, double geothermalAgeDecayPerGyr,
                              double minimumGeothermalAgeFactor, double maximumGeothermalAgeFactor,
                              double tidalAgeDecayPerGyr, double minimumTidalAgeFactor,
                              double maximumTidalAgeFactor,
                              double tidalActivityCloseOrbitParentDiameters,
                              double tidalActivityFarOrbitParentDiameters,
                              double activeVolcanismMinimumPotentialFraction,
                              Map<String, GeothermalRange> geothermalPotentialIndexByType,
                              Map<String, List<String>> resourceTagsByType,
                              Map<String, Map<String, Double>> minorResourceChanceByType,
                              Map<String, Double> reserveMultipliersByResource) {}

    private record GeothermalRange(double minimum, double maximum) {
        private GeothermalRange {
            if (!Double.isFinite(minimum) || !Double.isFinite(maximum) || minimum < 0 || maximum < minimum)
                throw new IllegalArgumentException("Invalid geothermal potential range");
        }
    }
}
