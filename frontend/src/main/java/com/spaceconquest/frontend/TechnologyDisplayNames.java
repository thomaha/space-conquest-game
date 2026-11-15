package com.spaceconquest.frontend;

import com.spaceconquest.engine.industry.IndustryRecipeCatalog;

/** Resolves technology and application names through their stable data IDs. */
public final class TechnologyDisplayNames {
    private TechnologyDisplayNames() {}

    public static String technology(String id, String sourceName) {
        return LocalizationCatalog.textOr("technology." + id + ".name", LocalizationCatalog.text("ui.technology.unknown"));
    }

    public static String technology(String id) {
        return LocalizationCatalog.textOr("technology." + id + ".name", LocalizationCatalog.text("ui.technology.unknown"));
    }

    public static String application(String id, String sourceName) {
        return LocalizationCatalog.textOr("application." + id + ".name", LocalizationCatalog.text("ui.technology.unknown_application"));
    }

    public static String application(String id) {
        return application(id, IndustryRecipeCatalog.applicationName(id));
    }
}
