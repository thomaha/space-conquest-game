package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.biome.BiomeAdjacencyProcessor;
import java.util.List;
import java.util.Map;

/** Application-owned biological production on renewable land, separate from factory processing. */
public record FarmingDefinition(double hectaresPerLine, int growingDays, double usableLandFraction,
                                boolean requiresLiquidWater, List<String> allowedAtmospheres,
                                FactoryDefinition infrastructure, ControlledCultivation controlled,
                                int establishmentDays, List<String> allowedBodyTypes,
                                List<String> allowedSurfaceBiomes, Map<String, Double> yieldInputWeights,
                                double minimumYieldWithoutInputs) {
    public FarmingDefinition(double hectaresPerLine, int growingDays, double usableLandFraction,
                             boolean requiresLiquidWater, List<String> allowedAtmospheres, FactoryDefinition infrastructure) {
        this(hectaresPerLine, growingDays, usableLandFraction, requiresLiquidWater, allowedAtmospheres,
                infrastructure, null, 0, List.of(), List.of(), Map.of(), 1.0);
    }
    public FarmingDefinition(double hectaresPerLine, int growingDays, double usableLandFraction,
                             boolean requiresLiquidWater, List<String> allowedAtmospheres,
                             FactoryDefinition infrastructure, ControlledCultivation controlled) {
        this(hectaresPerLine, growingDays, usableLandFraction, requiresLiquidWater, allowedAtmospheres,
                infrastructure, controlled, 0, List.of(), List.of(), Map.of(), 1.0);
    }
    public FarmingDefinition(double hectaresPerLine, int growingDays, double usableLandFraction,
                             boolean requiresLiquidWater, List<String> allowedAtmospheres,
                             FactoryDefinition infrastructure, ControlledCultivation controlled, int establishmentDays) {
        this(hectaresPerLine, growingDays, usableLandFraction, requiresLiquidWater, allowedAtmospheres,
                infrastructure, controlled, establishmentDays, List.of(), List.of(), Map.of(), 1.0);
    }
    public FarmingDefinition(double hectaresPerLine, int growingDays, double usableLandFraction,
                             boolean requiresLiquidWater, List<String> allowedAtmospheres,
                             FactoryDefinition infrastructure, ControlledCultivation controlled,
                             int establishmentDays, List<String> allowedBodyTypes) {
        this(hectaresPerLine, growingDays, usableLandFraction, requiresLiquidWater, allowedAtmospheres,
                infrastructure, controlled, establishmentDays, allowedBodyTypes, List.of(), Map.of(), 1.0);
    }
    public FarmingDefinition {
        allowedAtmospheres = allowedAtmospheres == null ? List.of() : List.copyOf(allowedAtmospheres);
        allowedBodyTypes = allowedBodyTypes == null ? List.of() : List.copyOf(allowedBodyTypes);
        allowedSurfaceBiomes = allowedSurfaceBiomes == null ? List.of() : List.copyOf(allowedSurfaceBiomes);
        yieldInputWeights = yieldInputWeights == null ? Map.of() : Map.copyOf(yieldInputWeights);
        if (!Double.isFinite(hectaresPerLine) || hectaresPerLine <= 0 || growingDays <= 0
                || !Double.isFinite(usableLandFraction) || usableLandFraction <= 0 || usableLandFraction > 1
                || controlled == null && allowedAtmospheres.isEmpty() || infrastructure == null || establishmentDays < 0
                || !Double.isFinite(minimumYieldWithoutInputs) || minimumYieldWithoutInputs < 0
                || minimumYieldWithoutInputs > 1 || yieldInputWeights.values().stream().anyMatch(weight ->
                weight == null || !Double.isFinite(weight) || weight <= 0))
            throw new IllegalArgumentException("Invalid cultivation definition");
    }

    public double yieldMultiplier(Map<String, Double> recipeInputsKg, Map<String, Double> availableKg,
                                 double batches) {
        if (yieldInputWeights.isEmpty()) return 1.0;
        double totalWeight = yieldInputWeights.values().stream().mapToDouble(Double::doubleValue).sum();
        double coverage = yieldInputWeights.entrySet().stream().mapToDouble(entry -> {
            double required = recipeInputsKg.getOrDefault(entry.getKey(), 0.0) * batches;
            double fraction = required <= 0 ? 0 : Math.clamp(availableKg.getOrDefault(entry.getKey(), 0.0) / required, 0, 1);
            return fraction * entry.getValue();
        }).sum() / totalWeight;
        return minimumYieldWithoutInputs + (1 - minimumYieldWithoutInputs) * coverage;
    }

    public double availableHectares(GameState state, String body) {
        for (var system : state.solarSystems()) for (var planet : system.planets()) {
            if (planet.id().equals(body)) return !allowsBodyType(planet.type()) ? 0
                    : land(planet, planet.diameter(), planet.waterLevel(), planet.hasLiquidWater(), planet.atmosphere());
            for (var moon : planet.moons()) if (moon.id().equals(body))
                return !allowsBodyType("moon") ? 0
                        : land(new Planet(moon.id(), moon.name(), moon.description(), moon.mass(), moon.gravity(),
                        moon.distance(), 0, moon.diameter(), "MOON", moon.atmosphere(), moon.hasLiquidWater(),
                        moon.waterLevel(), moon.resources(), List.of(), moon.populations()), moon.diameter(),
                        moon.waterLevel(), moon.hasLiquidWater(), moon.atmosphere());
        }
        return 0;
    }

    private boolean allowsBodyType(String bodyType) {
        List<String> allowed = controlled == null ? allowedBodyTypes : controlled.allowedBodyTypes();
        return allowed.isEmpty() || allowed.contains(bodyType);
    }

    private double land(Planet body, double diameterKm, double waterLevel, boolean liquidWater, String atmosphere) {
        if (requiresLiquidWater && !liquidWater || controlled == null && !allowedAtmospheres.contains(atmosphere)
                || !Double.isFinite(diameterKm) || diameterKm <= 0 || !Double.isFinite(waterLevel)) return 0;
        double terrainFraction = 1;
        if (!allowedSurfaceBiomes.isEmpty()) {
            var biomes = new BiomeAdjacencyProcessor();
            terrainFraction = biomes.compatibleLandFraction(biomes.generateDefaultGrid(body, List.of()), allowedSurfaceBiomes);
        }
        return Math.PI * diameterKm * diameterKm * 100 * (1 - Math.clamp(waterLevel, 0, 1))
                * usableLandFraction * terrainFraction;
    }

    public double requiredHectares(IndustrialFacility facility) {
        return hectaresPerLine * facility.productionEquipment().effectiveLines()
                * Math.pow(infrastructure.tierCapacityMultiplier(), Math.max(0, facility.tier() - 1));
    }

    public double reservedHectares(GameState state, IndustrialFacility facility) {
        return (controlled == null ? hectaresPerLine : controlled.footprintHectaresPerLine()) * CultivationSpace.scale(state, facility);
    }

    public static boolean canInstall(GameState state, String application, String body, String id, int tier,
                                     ProductionEquipment equipment) {
        var recipe = IndustryRecipeCatalog.find(application);
        if (recipe == null || recipe.farming() == null) return true;
        return recipe.farming().permits(state, new IndustrialFacility(id, body, application, "", "", tier,
                0, recipe.work().equipment().operatorProfession(), false, 0, equipment));
    }

    /** Existing farms and pending construction reserve land before any daily work is quoted. */
    public boolean permits(GameState state, IndustrialFacility candidate) {
        var station = state.orbitalStations().stream().filter(s -> s.id().equals(candidate.planetId())).findFirst().orElse(null);
        if (station != null) return controlled != null && infrastructure.permitsSite(state, station.id())
                && CultivationSpace.permits(state, station, candidate);
        double available = availableHectares(state, candidate.planetId());
        if (available <= 0 || !infrastructure.permitsSite(state, candidate.planetId())) return false;
        double candidateArea = reservedHectares(state, candidate);
        if (candidateArea > available + 1e-6) return false;
        double occupiedHectares = candidateArea;
        for (var other : state.industrialFacilities()) {
            if (other.id().equals(candidate.id()) || !other.planetId().equals(candidate.planetId())) continue;
            var recipe = IndustryRecipeCatalog.find(other.applicationId());
            if (recipe == null || recipe.farming() == null
                    || !allowedSurfaceBiomes.equals(recipe.farming().allowedSurfaceBiomes())) continue;
            occupiedHectares += recipe.farming().reservedHectares(state, other);
        }
        double artisanLand = state.householdAccounts().stream()
                .filter(group -> candidate.planetId().equals(group.bodyId()))
                .mapToDouble(group -> group.artisanInventory().farmlandHectares()).sum();
        return occupiedHectares + artisanLand <= available + 1e-6;
    }
}
