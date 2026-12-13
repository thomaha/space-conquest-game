package com.spaceconquest.engine.ecology;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;

/** Data-defined opening stock and recovery assumptions for renewable wild resources. */
public record WildResourceEcologyPolicy(String aquaticResourceId, double biomassKgPerWaterSquareKm,
                                       double initialBiomassFraction, double dailyGrowthRate,
                                       double dailyHarvestLimitFraction, int artisanalFishingSeasonStartDay,
                                       int artisanalFishingSeasonDays) {
    public WildResourceEcologyPolicy(String aquaticResourceId, double biomassKgPerWaterSquareKm,
            double initialBiomassFraction, double dailyGrowthRate, double dailyHarvestLimitFraction) {
        this(aquaticResourceId, biomassKgPerWaterSquareKm, initialBiomassFraction, dailyGrowthRate,
                dailyHarvestLimitFraction, 0, 365);
    }

    public WildResourceEcologyPolicy {
        if (aquaticResourceId == null || aquaticResourceId.isBlank()
                || !Double.isFinite(biomassKgPerWaterSquareKm) || biomassKgPerWaterSquareKm <= 0
                || !fraction(initialBiomassFraction) || initialBiomassFraction <= 0
                || !fraction(dailyGrowthRate) || !fraction(dailyHarvestLimitFraction)
                || artisanalFishingSeasonStartDay < 0 || artisanalFishingSeasonStartDay >= 365
                || artisanalFishingSeasonDays < 1 || artisanalFishingSeasonDays > 365)
            throw new IllegalArgumentException("Invalid wild resource ecology policy");
    }

    private static boolean fraction(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }

    public static WildResourceEcologyPolicy load() { return Loaded.VALUE; }

    private static final class Loaded {
        private static final WildResourceEcologyPolicy VALUE = read();

        private static WildResourceEcologyPolicy read() {
            try (var input = WildResourceEcologyPolicy.class.getResourceAsStream("/wild_resource_ecology.json")) {
                if (input == null) throw new IOException("Missing wild resource ecology policy");
                return new ObjectMapper().readValue(input, WildResourceEcologyPolicy.class);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}
