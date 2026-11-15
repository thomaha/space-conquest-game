package com.spaceconquest.frontend;

import java.util.Locale;

/** Resolves ministry portfolio IDs through the locale catalog. */
public final class MinistryDisplayNames {
    private MinistryDisplayNames() {}

    public static String name(String portfolioId) {
        if (portfolioId == null || portfolioId.isBlank()) return "";
        String key = portfolioId.toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return LocalizationCatalog.textOr("ministry." + key + ".name",
                LocalizationCatalog.text("ui.economy.unknown_ministry"));
    }
}
