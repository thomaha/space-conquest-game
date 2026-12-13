package com.spaceconquest.engine.biome;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.Planet;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/** Data-defined habitat variation applied to the procedural surface template. */
public record SurfaceBiomeGenerationPolicy(List<ForestProfile> forestProfiles) {
    public record ForestProfile(List<String> bodyTypes, List<String> atmospheres,
                                boolean requiresLiquidWater, double minimumWaterFraction,
                                double shareOfTemperateLand) {
        public ForestProfile {
            bodyTypes = bodyTypes == null ? List.of() : List.copyOf(bodyTypes);
            atmospheres = atmospheres == null ? List.of() : List.copyOf(atmospheres);
            if (bodyTypes.isEmpty() || atmospheres.isEmpty() || !fraction(minimumWaterFraction)
                    || !fraction(shareOfTemperateLand))
                throw new IllegalArgumentException("Invalid forest habitat profile");
        }

        private boolean matches(Planet body) {
            return bodyTypes.stream().anyMatch(type -> type.equalsIgnoreCase(body.type()))
                    && atmospheres.stream().anyMatch(atmosphere -> atmosphere.equalsIgnoreCase(body.atmosphere()))
                    && (!requiresLiquidWater || body.hasLiquidWater())
                    && body.waterLevel() >= minimumWaterFraction;
        }
    }

    public SurfaceBiomeGenerationPolicy {
        forestProfiles = forestProfiles == null ? List.of() : List.copyOf(forestProfiles);
    }

    public static SurfaceBiomeGenerationPolicy load() { return Loaded.VALUE; }

    public String biomeFor(Planet body, int tileIndex, String defaultBiome) {
        if (body == null || !SurfaceTile.BIOME_TEMPERATE_PLAINS.equals(defaultBiome)) return defaultBiome;
        double share = forestProfiles.stream().filter(profile -> profile.matches(body))
                .mapToDouble(ForestProfile::shareOfTemperateLand).max().orElse(0);
        if (share <= 0) return defaultBiome;
        int mixed = body.id().hashCode() + tileIndex * 0x9E3779B9;
        mixed ^= mixed >>> 16;
        mixed *= 0x85EBCA6B;
        mixed ^= mixed >>> 13;
        int sample = Math.floorMod(mixed, 10_000);
        return sample < share * 10_000 ? SurfaceTile.BIOME_FOREST : defaultBiome;
    }

    private static boolean fraction(double value) { return Double.isFinite(value) && value >= 0 && value <= 1; }

    private static final class Loaded {
        private static final SurfaceBiomeGenerationPolicy VALUE = read();

        private static SurfaceBiomeGenerationPolicy read() {
            try (var input = SurfaceBiomeGenerationPolicy.class.getResourceAsStream("/surface_biome_generation.json")) {
                if (input == null) throw new IOException("Missing surface biome generation policy");
                return new ObjectMapper().readValue(input, SurfaceBiomeGenerationPolicy.class);
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }
}
