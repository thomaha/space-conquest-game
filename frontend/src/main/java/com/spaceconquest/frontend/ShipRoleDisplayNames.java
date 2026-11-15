package com.spaceconquest.frontend;

import java.util.Locale;

/** Resolves ship operational role IDs through the locale catalog. */
public final class ShipRoleDisplayNames {
    private ShipRoleDisplayNames() {}

    public static String name(String roleId) {
        if (roleId == null || roleId.isBlank()) return "";
        String key = roleId.toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        return LocalizationCatalog.textOr("ship_role." + key + ".name", LocalizationCatalog.text("ui.fleets.unknown_role"));
    }
}
