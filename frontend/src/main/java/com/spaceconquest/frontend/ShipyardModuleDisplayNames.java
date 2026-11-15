package com.spaceconquest.frontend;

import java.util.Locale;

/** Resolves shipyard module types to external locale fields. */
public final class ShipyardModuleDisplayNames {
    private ShipyardModuleDisplayNames() {}

    public static String name(String moduleType) {
        if (moduleType == null || moduleType.isBlank())
            return LocalizationCatalog.text("ui.industry.unknown_shipyard_module");
        return LocalizationCatalog.textOr(fieldId(moduleType), LocalizationCatalog.text("ui.industry.unknown_shipyard_module"));
    }

    public static String fieldId(String moduleType) {
        return "shipyard_module." + moduleType.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_") + ".name";
    }
}
