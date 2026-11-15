package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Population;

/** Counts residents whose public services and budget are accounted to a system. */
public final class SystemEconomyPopulation {
    private SystemEconomyPopulation() {}

    public static long count(GameState state, String systemId) {
        if (state == null || systemId == null) return 0;
        long total = 0;
        for (var system : state.solarSystems()) {
            if (!systemId.equals(system.id())) continue;
            for (var planet : system.planets()) {
                total += count(planet.populations());
                for (var moon : planet.moons()) total += count(moon.populations());
            }
            for (var belt : system.asteroidBelts()) total += count(belt.populations());
        }
        for (var station : state.orbitalStations())
            if (systemId.equals(station.systemId())) total += count(station.populations());
        return total;
    }

    private static long count(java.util.List<Population> populations) {
        return populations == null ? 0 : populations.stream().mapToLong(Population::totalCount).sum();
    }
}
