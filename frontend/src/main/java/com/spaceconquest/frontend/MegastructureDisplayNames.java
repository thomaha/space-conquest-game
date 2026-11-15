package com.spaceconquest.frontend;

import java.util.Locale;

/** Resolves megastructure type IDs through the locale catalog. */
public final class MegastructureDisplayNames {
    private MegastructureDisplayNames() {}

    public static String type(String typeId) {
        if (typeId == null || typeId.isBlank()) return "";
        String key = typeId.toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return LocalizationCatalog.textOr("megastructure.type." + key + ".name",
                LocalizationCatalog.text("ui.megastructure.unknown_type"));
    }
}
