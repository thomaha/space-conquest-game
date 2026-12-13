package com.spaceconquest.engine;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.random.RandomGenerator;

/** Data-defined age limits for generated star systems. */
public final class StellarAgePolicy {
    private static final StellarAgePolicy INSTANCE = loadPolicy();
    private final Definition definition;

    private StellarAgePolicy(Definition definition) {
        this.definition = definition;
    }

    public static StellarAgePolicy load() {
        return INSTANCE;
    }

    public double sampleAgeBillionsOfYears(StarProperty star, double massSolar, RandomGenerator random) {
        double maximumAge = definition.maximumUniverseAgeGyr();
        if (star != null && star.spectralType() != null
                && star.spectralType().contains("Main Sequence")) {
            maximumAge = Math.min(maximumAge, mainSequenceLifetimeGyr(massSolar));
        }
        maximumAge = Math.max(definition.minimumGeneratedAgeGyr(), maximumAge);
        return maximumAge == definition.minimumGeneratedAgeGyr()
                ? maximumAge : random.nextDouble(definition.minimumGeneratedAgeGyr(), maximumAge);
    }

    public double mainSequenceLifetimeGyr(double massSolar) {
        if (!Double.isFinite(massSolar) || massSolar <= 0) return definition.minimumGeneratedAgeGyr();
        return definition.solarMassMainSequenceLifetimeGyr()
                / Math.pow(massSolar, definition.mainSequenceLifetimeMassExponent());
    }

    private static StellarAgePolicy loadPolicy() {
        try (InputStream stream = StellarAgePolicy.class.getClassLoader()
                .getResourceAsStream("stellar_age_policy.json")) {
            if (stream == null) throw new IOException("stellar_age_policy.json not found");
            Definition definition = new ObjectMapper().readValue(stream, Definition.class);
            if (!Double.isFinite(definition.maximumUniverseAgeGyr())
                    || !Double.isFinite(definition.minimumGeneratedAgeGyr())
                    || !Double.isFinite(definition.solarMassMainSequenceLifetimeGyr())
                    || !Double.isFinite(definition.mainSequenceLifetimeMassExponent())
                    || definition.maximumUniverseAgeGyr() <= 0
                    || definition.minimumGeneratedAgeGyr() <= 0
                    || definition.minimumGeneratedAgeGyr() > definition.maximumUniverseAgeGyr()
                    || definition.solarMassMainSequenceLifetimeGyr() <= 0
                    || definition.mainSequenceLifetimeMassExponent() <= 0) {
                throw new IllegalStateException("Invalid stellar age policy");
            }
            return new StellarAgePolicy(definition);
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException("Unable to load stellar age policy", failure);
        }
    }

    private record Definition(double maximumUniverseAgeGyr, double minimumGeneratedAgeGyr,
                              double solarMassMainSequenceLifetimeGyr,
                              double mainSequenceLifetimeMassExponent) {}
}
