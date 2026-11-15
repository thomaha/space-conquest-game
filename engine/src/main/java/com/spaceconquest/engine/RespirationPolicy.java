package com.spaceconquest.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.util.*;

/** Data-defined respiration, separate from food and industrial gas consumption. */
public record RespirationPolicy(Map<String, Profile> profiles, Map<String, String> breathingProfiles) {
    public record Profile(Map<String, Double> gasesKgPerThousandDay, Set<String> compatibleAtmospheres,
                          String nativeAtmosphere, Map<String, Double> exhaustGasesKgPerThousandDay) {
        public Profile {
            gasesKgPerThousandDay = Map.copyOf(gasesKgPerThousandDay);
            compatibleAtmospheres = Set.copyOf(compatibleAtmospheres);
            exhaustGasesKgPerThousandDay = exhaustGasesKgPerThousandDay == null
                    ? Map.of() : Map.copyOf(exhaustGasesKgPerThousandDay);
            if (gasesKgPerThousandDay.values().stream().anyMatch(v -> !Double.isFinite(v) || v <= 0)
                    || exhaustGasesKgPerThousandDay.values().stream().anyMatch(v -> !Double.isFinite(v) || v <= 0)
                    || nativeAtmosphere == null || nativeAtmosphere.isBlank()
                    || !gasesKgPerThousandDay.isEmpty() && !compatibleAtmospheres.contains(normalize(nativeAtmosphere)))
                throw new IllegalArgumentException("Invalid respiration profile");
        }
        public Profile(Map<String, Double> gasesKgPerThousandDay, Set<String> compatibleAtmospheres, String nativeAtmosphere) {
            this(gasesKgPerThousandDay, compatibleAtmospheres, nativeAtmosphere, Map.of());
        }
        public Map<String, Double> requiredKg(long headcount) {
            var result = new TreeMap<String, Double>();
            gasesKgPerThousandDay.forEach((id, kg) -> result.put(id, kg * Math.max(0, headcount) / 1000.0));
            return Map.copyOf(result);
        }
        public boolean suppliedBy(String atmosphere) {
            return gasesKgPerThousandDay.isEmpty() || compatibleAtmospheres.contains(normalize(atmosphere));
        }
        public boolean matchesAtmosphere(String atmosphere) {
            return compatibleAtmospheres.contains(normalize(atmosphere));
        }
        public Map<String, Double> exhaustKg(long headcount) {
            var result = new TreeMap<String, Double>();
            exhaustGasesKgPerThousandDay.forEach((id, kg) -> result.put(id, kg * Math.max(0, headcount) / 1000.0));
            return Map.copyOf(result);
        }
    }
    public RespirationPolicy {
        profiles = Map.copyOf(profiles); breathingProfiles = Map.copyOf(breathingProfiles);
        if (profiles.isEmpty() || !profiles.keySet().containsAll(breathingProfiles.values()))
            throw new IllegalArgumentException("Unknown respiration profile");
    }
    public Profile forRace(Race race) {
        return profiles.get(profileIdForRace(race));
    }
    public String profileIdForRace(Race race) {
        String label = normalize(race.breathingAtmosphere());
        String id = breathingProfiles.get(label.isEmpty() ? "none" : label);
        if (id == null) throw new IllegalArgumentException("No respiration profile for " + race.id() + ": " + race.breathingAtmosphere());
        return id;
    }
    private static String normalize(String value) { return value == null ? "" : value.trim().toLowerCase(Locale.ROOT); }
    public static RespirationPolicy load() { return Loaded.VALUE; }
    private static final class Loaded {
        static final RespirationPolicy VALUE = read();
        private static RespirationPolicy read() {
            try (var input = RespirationPolicy.class.getResourceAsStream("/respiration_policy.json")) {
                if (input == null) throw new IOException("Missing respiration policy");
                return new ObjectMapper().readValue(input, RespirationPolicy.class);
            } catch (IOException failure) { throw new UncheckedIOException(failure); }
        }
    }
}
