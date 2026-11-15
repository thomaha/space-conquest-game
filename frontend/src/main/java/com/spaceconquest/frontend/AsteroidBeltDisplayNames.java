package com.spaceconquest.frontend;

import com.spaceconquest.engine.AsteroidBelt;

/** Resolves generated asteroid-belt labels from locale data. */
final class AsteroidBeltDisplayNames {
    private AsteroidBeltDisplayNames() {}

    static String name(AsteroidBelt belt) {
        if (belt == null) return LocalizationCatalog.text("ui.asteroid_belt.unknown");
        String fallback = belt.name() == null || belt.name().isBlank()
                ? LocalizationCatalog.text("ui.asteroid_belt.unknown") : belt.name();
        String category = belt.id() != null && belt.id().endsWith("_outer_belt") ? "outer" :
                belt.id() != null && belt.id().endsWith("_inner_belt") ? "inner" : null;
        String categoryName = category == null ? fallback
                : LocalizationCatalog.textOr("ui.asteroid_belt." + category + ".name", fallback);
        return LocalizationCatalog.textOr("asteroid_belt." + belt.id() + ".name", categoryName);
    }
}
