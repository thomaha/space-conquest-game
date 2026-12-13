package com.spaceconquest.engine.ecology;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.biome.BiomeAdjacencyProcessor;
import com.spaceconquest.engine.biome.SurfaceTile;
import java.util.List;
import java.util.ArrayList;

/** Creates opening renewable fish and forest stocks only for inhabited bodies. */
public final class WildResourceStockSeeder {
    private WildResourceStockSeeder() {}

    public static GameState seed(GameState state) {
        var policy = WildResourceEcologyPolicy.load();
        GameState seeded = state;
        for (var system : state.solarSystems()) for (Planet planet : system.planets()) {
            if (!planet.populations().isEmpty()) {
                if (eligible(planet)) seeded = seedFish(seeded, planet.id(), planet.diameter(), planet.waterLevel(), policy);
                seeded = seedForest(seeded, planet, state.turn());
                seeded = seedWildlife(seeded, planet, state.turn());
            }
            for (Moon moon : planet.moons()) if (eligible(moon))
                seeded = seedFish(seeded, moon.id(), moon.diameter(), moon.waterLevel(), policy);
            for (Moon moon : planet.moons()) if (!moon.populations().isEmpty()) {
                Planet body = asPlanet(moon);
                seeded = seedForest(seeded, body, state.turn());
                seeded = seedWildlife(seeded, body, state.turn());
            }
        }
        return seeded;
    }

    /** Seeds one newly inhabited body without rebuilding stocks for other bodies. */
    public static GameState seedBody(GameState state, String bodyId) {
        if (state == null || bodyId == null || bodyId.isBlank()) return state;
        var policy = WildResourceEcologyPolicy.load();
        for (var system : state.solarSystems()) for (Planet planet : system.planets()) {
            if (bodyId.equals(planet.id())) {
                GameState seeded = eligible(planet) ? seedFish(state, planet.id(), planet.diameter(), planet.waterLevel(), policy) : state;
                if (planet.populations().isEmpty()) return seeded;
                return seedWildlife(seedForest(seeded, planet, state.turn()), planet, state.turn());
            }
            for (Moon moon : planet.moons()) if (bodyId.equals(moon.id())) {
                GameState seeded = eligible(moon) ? seedFish(state, moon.id(), moon.diameter(), moon.waterLevel(), policy) : state;
                if (moon.populations().isEmpty()) return seeded;
                Planet body = asPlanet(moon);
                return seedWildlife(seedForest(seeded, body, state.turn()), body, state.turn());
            }
        }
        return state;
    }

    private static GameState seedFish(GameState state, String bodyId, double diameterKm,
                                      double waterFraction, WildResourceEcologyPolicy policy) {
        var stocks = new ArrayList<>(state.wildResourceStocks());
        addStock(bodyId, diameterKm, waterFraction, stocks, policy, state.turn());
        return stocks.size() == state.wildResourceStocks().size() ? state
                : state.toBuilder().wildResourceStocks(stocks).build();
    }

    private static GameState seedForest(GameState state, Planet body, long turn) {
        var policy = ForestResourceEcologyPolicy.load();
        if (state.wildResourceStocks().stream().anyMatch(stock -> stock.bodyId().equals(body.id())
                && stock.resourceId().equals(policy.resourceId()))) return state;
        var biome = new BiomeAdjacencyProcessor();
        double forestFraction = biome.compatibleLandFraction(
                biome.generateDefaultGrid(body, List.of()), List.of(SurfaceTile.BIOME_FOREST));
        double forestAreaKm2 = Math.PI * body.diameter() * body.diameter()
                * (1 - Math.clamp(body.waterLevel(), 0, 1)) * forestFraction;
        double capacity = forestAreaKm2 * policy.biomassKgPerForestSquareKm();
        if (!Double.isFinite(capacity) || capacity <= 0) return state;
        var stocks = new ArrayList<>(state.wildResourceStocks());
        double biomass = capacity * policy.initialBiomassFraction();
        stocks.add(new WildResourceStock("wild:" + body.id() + ":" + policy.resourceId(), body.id(),
                policy.resourceId(), biomass, capacity, policy.dailyGrowthRate(),
                policy.dailyHarvestLimitFraction(), biomass * policy.dailyHarvestLimitFraction(), turn));
        return state.toBuilder().wildResourceStocks(stocks).build();
    }

    private static Planet asPlanet(Moon moon) {
        return new Planet(moon.id(), moon.name(), moon.description(), moon.mass(), moon.gravity(),
                moon.distance(), 0, moon.diameter(), "MOON", moon.atmosphere(), moon.hasLiquidWater(),
                moon.waterLevel(), moon.resources(), List.of(), moon.populations());
    }

    private static GameState seedWildlife(GameState state, Planet body, long turn) {
        var policy = WildlifeEcologyPolicy.load();
        if (!policy.permits(body.type(), body.atmosphere(), body.hasLiquidWater())
                || state.wildResourceStocks().stream().anyMatch(stock -> stock.bodyId().equals(body.id())
                && stock.resourceId().equals(policy.resourceId()))) return state;
        var biome = new BiomeAdjacencyProcessor();
        double habitatFraction = biome.compatibleLandFraction(
                biome.generateDefaultGrid(body, List.of()), policy.habitatBiomes());
        double habitatAreaKm2 = Math.PI * body.diameter() * body.diameter()
                * (1 - Math.clamp(body.waterLevel(), 0, 1)) * habitatFraction;
        double capacity = habitatAreaKm2 * policy.biomassKgPerHabitatSquareKm();
        if (!Double.isFinite(capacity) || capacity <= 0) return state;
        var stocks = new ArrayList<>(state.wildResourceStocks());
        double biomass = capacity * policy.initialBiomassFraction();
        stocks.add(new WildResourceStock("wild:" + body.id() + ":" + policy.resourceId(), body.id(),
                policy.resourceId(), biomass, capacity, policy.dailyGrowthRate(),
                policy.dailyHarvestLimitFraction(), biomass * policy.dailyHarvestLimitFraction(), turn));
        return state.toBuilder().wildResourceStocks(stocks).build();
    }

    private static void addStock(String bodyId, double diameterKm, double waterFraction,
            ArrayList<WildResourceStock> stocks, WildResourceEcologyPolicy policy, long turn) {
        if (stocks.stream().anyMatch(stock -> stock.bodyId().equals(bodyId)
                && stock.resourceId().equals(policy.aquaticResourceId()))) return;
        double waterArea = Math.PI * diameterKm * diameterKm * waterFraction;
        double capacity = waterArea * policy.biomassKgPerWaterSquareKm();
        if (!Double.isFinite(capacity) || capacity <= 0) return;
        stocks.add(new WildResourceStock("wild:" + bodyId + ":" + policy.aquaticResourceId(),
                bodyId, policy.aquaticResourceId(), capacity * policy.initialBiomassFraction(),
                capacity, policy.dailyGrowthRate(), policy.dailyHarvestLimitFraction(),
                capacity * policy.initialBiomassFraction() * policy.dailyHarvestLimitFraction(), turn,
                policy.artisanalFishingSeasonStartDay(), policy.artisanalFishingSeasonDays()));
    }

    private static boolean eligible(Planet planet) {
        String type = planet.type();
        return planet.hasLiquidWater() && planet.waterLevel() > 0 && !planet.populations().isEmpty()
                && type != null && ("terrestrial".equalsIgnoreCase(type) || "ocean".equalsIgnoreCase(type));
    }

    private static boolean eligible(Moon moon) {
        return moon.hasLiquidWater() && moon.waterLevel() > 0 && !moon.populations().isEmpty();
    }
}
