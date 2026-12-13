package com.spaceconquest.engine.ecology;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/** Data-defined habitat footprint and replenishment for terrestrial wild-game stocks. */
public record WildlifeEcologyPolicy(String resourceId, double biomassKgPerHabitatSquareKm,
        double initialBiomassFraction, double dailyGrowthRate, double dailyHarvestLimitFraction,
        List<String> bodyTypes, List<String> atmospheres, List<String> habitatBiomes) {
    public WildlifeEcologyPolicy {
        bodyTypes = bodyTypes == null ? List.of() : List.copyOf(bodyTypes);
        atmospheres = atmospheres == null ? List.of() : List.copyOf(atmospheres);
        habitatBiomes = habitatBiomes == null ? List.of() : List.copyOf(habitatBiomes);
        if (resourceId == null || resourceId.isBlank()
                || !positive(biomassKgPerHabitatSquareKm) || !fraction(initialBiomassFraction)
                || initialBiomassFraction <= 0 || !fraction(dailyGrowthRate)
                || !fraction(dailyHarvestLimitFraction) || bodyTypes.isEmpty()
                || atmospheres.isEmpty() || habitatBiomes.isEmpty())
            throw new IllegalArgumentException("Invalid wildlife ecology policy");
    }

    public boolean permits(String bodyType, String atmosphere, boolean liquidWater) {
        return liquidWater && matches(bodyTypes, bodyType) && matches(atmospheres, atmosphere);
    }

    public static WildlifeEcologyPolicy load() { return Loaded.VALUE; }

    private static boolean matches(List<String> values, String selected) {
        return selected != null && values.stream().anyMatch(value -> value.equalsIgnoreCase(selected));
    }
    private static boolean positive(double value) { return Double.isFinite(value) && value > 0; }
    private static boolean fraction(double value) { return Double.isFinite(value) && value >= 0 && value <= 1; }

    private static final class Loaded {
        private static final WildlifeEcologyPolicy VALUE = read();
        private static WildlifeEcologyPolicy read() {
            try (var input = WildlifeEcologyPolicy.class.getResourceAsStream("/wildlife_ecology.json")) {
                if (input == null) throw new IOException("Missing wildlife ecology policy");
                return new ObjectMapper().readValue(input, WildlifeEcologyPolicy.class);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}
