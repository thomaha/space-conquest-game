package com.spaceconquest.engine;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** Reads profession wage rates from the shared profession catalog. */
final class ProfessionWagePolicy {
    private ProfessionWagePolicy() {}

    static double creditsPerTurn(String professionId) {
        if (professionId == null) return 0.0;
        return Catalog.WAGES.getOrDefault(professionId.toLowerCase(Locale.ROOT), 0.0);
    }

    private static Map<String, Double> loadWages() {
        try {
            return DataModelLoader.loadProfessions().stream().collect(Collectors.toUnmodifiableMap(
                    profession -> profession.id().toLowerCase(Locale.ROOT),
                    Profession::baseWageCreditsPerTurn));
        } catch (IOException failure) {
            throw new UncheckedIOException("Unable to load profession wage data", failure);
        }
    }

    private static final class Catalog {
        private static final Map<String, Double> WAGES = loadWages();
    }
}
