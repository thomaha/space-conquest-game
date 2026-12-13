package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import java.util.*;

/** Tick-owned daily mortality from assessed subsistence shortages, without aging or deleting possessions. */
public final class SubsistenceMortality {
    private SubsistenceMortality() {}
    public static GameState apply(GameState state) {
        var available = new HashMap<String, Long>(); var deaths = new HashMap<String, Long>();
        for (var system : state.solarSystems()) {
            for (var planet : system.planets()) {
                count(available, planet.id(), planet.populations());
                planet.moons().forEach(m -> count(available, m.id(), m.populations()));
            }
            system.asteroidBelts().forEach(b -> count(available, b.id(), b.populations()));
        }
        state.orbitalStations().forEach(s -> count(available, s.id(), s.populations()));
        var accounts = new ArrayList<HouseholdAccount>(); boolean changed = false;
        for (var account : state.householdAccounts()) {
            var previous = account.wellbeing().subsistence();
            if (previous.mortalityTurn() >= state.turn() || previous.assessedTurn() != state.turn()) { accounts.add(account); continue; }
            String key = account.bodyId() + "/" + account.raceId();
            long people = Math.min(account.headcount(), available.getOrDefault(key, 0L));
            var settled = previous.settleMortality(state.turn(), people);
            deaths.merge(key, settled.deathsToday(), Long::sum);
            available.merge(key, -settled.deathsToday(), Long::sum);
            accounts.add(account.withSubsistenceOutcome(settled)); changed = true;
        }
        if (!changed) return state;
        var systems = state.solarSystems().stream().map(s -> new SolarSystem(s.id(), s.name(), s.description(), s.x(), s.y(), s.z(),
                s.sunMass(), s.sunDiameter(), s.sunColor(), s.planets().stream().map(p -> planet(p, deaths)).toList(),
                s.asteroidBelts().stream().map(b -> new AsteroidBelt(b.id(), b.name(), b.description(), b.resources(),
                        groups(b.id(), b.populations(), deaths), b.distanceKm())).toList(), s.ageBillionsOfYears())).toList();
        var stations = state.orbitalStations().stream().map(s -> s.withPopulations(groups(s.id(), s.populations(), deaths))).toList();
        return state.toBuilder().solarSystems(systems).orbitalStations(stations).householdAccounts(accounts).build();
    }
    private static void count(Map<String, Long> counts, String body, List<Population> populations) {
        populations.forEach(p -> counts.merge(body + "/" + p.raceId(), p.totalCount(), Long::sum));
    }
    private static Planet planet(Planet p, Map<String, Long> deaths) {
        var moons = p.moons().stream().map(m -> new Moon(m.id(), m.name(), m.description(), m.mass(), m.gravity(), m.distance(),
                m.diameter(), m.atmosphere(), m.hasLiquidWater(), m.waterLevel(), m.resources(),
                groups(m.id(), m.populations(), deaths), m.geothermalPotentialIndex(), m.activeVolcanism())).toList();
        return new Planet(p.id(), p.name(), p.description(), p.mass(), p.gravity(), p.distance(), p.inclination(), p.diameter(),
                p.type(), p.atmosphere(), p.hasLiquidWater(), p.waterLevel(), p.resources(), moons,
                groups(p.id(), p.populations(), deaths), p.geothermalPotentialIndex(), p.activeVolcanism());
    }
    private static List<Population> groups(String body, List<Population> populations, Map<String, Long> deaths) {
        return populations.stream().map(p -> {
            String key = body + "/" + p.raceId();
            long lost = Math.min(p.totalCount(), deaths.getOrDefault(key, 0L));
            if (lost == 0) return p;
            deaths.merge(key, -lost, Long::sum);
            var removed = new TreeMap<Integer, Long>(); var fractions = new HashMap<Integer, Double>();
            for (var age : p.ageGroups().entrySet()) {
                double share = (double) lost * age.getValue() / p.totalCount();
                removed.put(age.getKey(), (long) Math.floor(share)); fractions.put(age.getKey(), share - Math.floor(share));
            }
            long remaining = lost - removed.values().stream().mapToLong(Long::longValue).sum();
            var order = p.ageGroups().keySet().stream().sorted(Comparator.<Integer>comparingDouble(fractions::get).reversed()
                    .thenComparingInt(Integer::intValue)).toList();
            for (int age : order) if (remaining > 0 && removed.get(age) < p.ageGroups().get(age)) { removed.merge(age, 1L, Long::sum); remaining--; }
            var survivors = new TreeMap<Integer, Long>();
            var disabledSurvivors = new TreeMap<Integer, Long>();
            p.ageGroups().forEach((age, count) -> { long alive = count - removed.get(age); if (alive > 0) survivors.put(age, alive); });
            p.disabledAgeGroups().forEach((age, disabled) -> {
                long original = p.ageGroups().getOrDefault(age, 0L);
                long lostAtAge = removed.getOrDefault(age, 0L);
                long lostDisabled = original == 0 ? 0 : Math.min(disabled,
                        Math.round(disabled * (double) lostAtAge / original));
                long aliveDisabled = disabled - lostDisabled;
                if (aliveDisabled > 0) disabledSurvivors.put(age, aliveDisabled);
            });
            return new Population(p.raceId(), survivors, disabledSurvivors);
        }).toList();
    }
}
