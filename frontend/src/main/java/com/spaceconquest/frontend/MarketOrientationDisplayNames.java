package com.spaceconquest.frontend;

/** Resolves corporation market orientations through stable locale field IDs. */
public final class MarketOrientationDisplayNames {
    private MarketOrientationDisplayNames() {}

    public static String name(String orientation) {
        if (orientation == null || orientation.isBlank()) return "";
        String key = orientation.toLowerCase(java.util.Locale.ROOT).replace('-', '_').replace(' ', '_');
        return LocalizationCatalog.textOr("market_orientation." + key + ".name",
                LocalizationCatalog.text("ui.corporations.unknown_market_orientation"));
    }
}
