package com.spaceconquest.engine.industry;

import java.util.Map;

/** Data-defined carried-input inventory cover targets for production applications. */
public record IndustryInputBufferConfiguration(double defaultBufferDays,
                                               Map<String, Double> bufferDaysByApplication) {
    public IndustryInputBufferConfiguration {
        bufferDaysByApplication = bufferDaysByApplication == null
                ? Map.of() : Map.copyOf(bufferDaysByApplication);
        if (!Double.isFinite(defaultBufferDays) || defaultBufferDays <= 1.0
                || bufferDaysByApplication.entrySet().stream().anyMatch(entry ->
                entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null
                        || !Double.isFinite(entry.getValue()) || entry.getValue() <= 1.0))
            throw new IllegalArgumentException("Invalid industry input buffer configuration");
    }

    public double bufferDays(String applicationId) {
        return applicationId == null ? defaultBufferDays
                : bufferDaysByApplication.getOrDefault(applicationId, defaultBufferDays);
    }
}
