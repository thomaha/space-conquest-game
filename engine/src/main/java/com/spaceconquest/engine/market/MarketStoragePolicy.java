package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Race;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.stream.Collectors;

/** Determines where a hub needs finite physical inventory storage. */
public final class MarketStoragePolicy {
    private static final Map<String, Race> RACES = loadRaces();

    private MarketStoragePolicy() {}

    public static double availableKg(GameState state, CommercialHub hub) {
        if (!capacityLimited(state, hub.entityId())) return Double.MAX_VALUE;
        return Math.max(0.0, hub.storageCapacityKg() - hub.currentStoredWeightKg());
    }

    public static boolean capacityLimited(GameState state, String entityId) {
        if (state.orbitalStations().stream().anyMatch(station -> station.id().equals(entityId))) return true;
        if (state.solarSystems().stream().anyMatch(system -> system.asteroidBelts().stream()
                .anyMatch(belt -> belt.id().equals(entityId)))) return true;
        for (var system : state.solarSystems()) for (Planet planet : system.planets()) {
            if (planet.id().equals(entityId)) return requiresArtificialHousing(planet.populations(), planet.atmosphere());
            for (Moon moon : planet.moons()) if (moon.id().equals(entityId))
                return requiresArtificialHousing(moon.populations(), moon.atmosphere());
        }
        return true;
    }

    /** Native surface water is treated as a daily flow and should not create a warehouse target. */
    public static boolean surfaceWaterOnDemand(GameState state, String entityId) {
        for (var system : state.solarSystems()) for (Planet planet : system.planets()) {
            if (planet.id().equals(entityId)) return planet.hasLiquidWater();
            for (Moon moon : planet.moons()) if (moon.id().equals(entityId)) return moon.hasLiquidWater();
        }
        return false;
    }

    private static boolean requiresArtificialHousing(java.util.List<com.spaceconquest.engine.Population> populations,
                                                       String atmosphere) {
        if (populations == null || populations.isEmpty()) return false;
        var respiration = com.spaceconquest.engine.RespirationPolicy.load();
        return populations.stream().map(population -> RACES.get(population.raceId()))
                .filter(java.util.Objects::nonNull)
                .map(respiration::forRace)
                .anyMatch(profile -> !profile.matchesAtmosphere(atmosphere));
    }

    private static Map<String, Race> loadRaces() {
        try { return DataModelLoader.loadRaces().stream().collect(Collectors.toUnmodifiableMap(Race::id, race -> race)); }
        catch (IOException failure) { throw new UncheckedIOException(failure); }
    }
}
