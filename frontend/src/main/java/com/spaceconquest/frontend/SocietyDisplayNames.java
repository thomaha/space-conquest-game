package com.spaceconquest.frontend;

/** Resolves the empire society alignment through a stable locale field ID. */
public final class SocietyDisplayNames {
    private SocietyDisplayNames() {}

    public static String name(String society) {
        if (society == null || society.isBlank()) return "";
        String key = society.toLowerCase(java.util.Locale.ROOT).replace('-', '_').replace(' ', '_');
        return LocalizationCatalog.textOr("society." + key + ".name", LocalizationCatalog.text("ui.economy.unknown_society"));
    }
}
