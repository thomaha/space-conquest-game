package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.DataModelLoader;

import java.io.IOException;
import java.io.UncheckedIOException;

/** Shared inventory-cover targets for facility input restocking and scenario startup. */
public final class IndustryInputBufferPolicy {
    private static final IndustryInputBufferConfiguration CONFIG = loadConfiguration();

    private IndustryInputBufferPolicy() { }

    private static IndustryInputBufferConfiguration loadConfiguration() {
        try {
            var configuration = DataModelLoader.loadIndustryInputBufferConfiguration();
            var applications = DataModelLoader.loadTechnologies().stream()
                    .flatMap(technology -> technology.applications().stream())
                    .map(com.spaceconquest.engine.TechnicalApplication::id)
                    .collect(java.util.stream.Collectors.toSet());
            if (!applications.containsAll(configuration.bufferDaysByApplication().keySet()))
                throw new IllegalArgumentException("Industry input buffer policy references an unknown application");
            return configuration;
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    public static double bufferDays(String applicationId) {
        return CONFIG.bufferDays(applicationId);
    }

    public static double defaultBufferDays() {
        return CONFIG.defaultBufferDays();
    }
}
