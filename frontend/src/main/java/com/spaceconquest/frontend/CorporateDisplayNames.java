package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;

/** Resolves corporate location identifiers into localized display names. */
public final class CorporateDisplayNames {
    private CorporateDisplayNames() {}

    public static String headquarters(GameState state, String entityId) {
        if (state == null || entityId == null || entityId.isBlank())
            return LocalizationCatalog.text("ui.corporations.unknown_headquarters");
        for (var system : state.solarSystems()) {
            for (var planet : system.planets()) {
                if (entityId.equals(planet.id())) return LocalizationCatalog.textOr("body." + planet.id() + ".name", planet.name());
                for (var moon : planet.moons()) {
                    if (entityId.equals(moon.id())) return LocalizationCatalog.textOr("body." + moon.id() + ".name", moon.name());
                }
            }
        }
        for (var station : state.orbitalStations())
            if (entityId.equals(station.id())) return station.name();
        String localizedBodyName = LocalizationCatalog.text("body." + entityId + ".name");
        if (!localizedBodyName.startsWith("⟦")) return localizedBodyName;
        return LocalizationCatalog.text("ui.corporations.unknown_headquarters");
    }
}
