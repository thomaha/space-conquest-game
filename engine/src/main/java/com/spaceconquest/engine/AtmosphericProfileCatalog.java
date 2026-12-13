package com.spaceconquest.engine;

import java.io.UncheckedIOException;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Immutable atmosphere profiles loaded from game data. */
public final class AtmosphericProfileCatalog {
    private static final Map<String, AtmosphericProfile> PROFILES = loadProfiles();

    private AtmosphericProfileCatalog() {}

    public static double partialPressureAtm(String atmosphereId, String gasMaterialId) {
        if (atmosphereId == null || gasMaterialId == null) return 0;
        var profile = PROFILES.get(atmosphereId.toLowerCase(java.util.Locale.ROOT));
        return profile == null ? 0 : profile.partialPressureAtm(gasMaterialId);
    }

    private static Map<String, AtmosphericProfile> loadProfiles() {
        try {
            return DataModelLoader.loadAtmosphericProfiles().stream().collect(Collectors.toUnmodifiableMap(
                    profile -> profile.id().toLowerCase(java.util.Locale.ROOT), Function.identity()));
        } catch (java.io.IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
