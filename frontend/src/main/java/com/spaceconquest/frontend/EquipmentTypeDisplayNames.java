package com.spaceconquest.frontend;

import java.util.Locale;

/** Resolves equipment-family labels through the locale catalog. */
final class EquipmentTypeDisplayNames {
    private EquipmentTypeDisplayNames() {}

    static String name(String type) {
        if (type == null || type.isBlank()) return LocalizationCatalog.text("ui.industry.equipment.type.unknown");
        String key = type.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
        return LocalizationCatalog.textOr("ui.industry.equipment.type." + key,
                LocalizationCatalog.text("ui.industry.equipment.type.unknown"));
    }
}
