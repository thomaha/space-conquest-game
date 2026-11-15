package com.spaceconquest.frontend;

import com.spaceconquest.engine.ship.ShipMissionProfile;

/** Resolves mission profile constants through locale field IDs. */
final class ShipMissionProfileDisplayNames {
    private ShipMissionProfileDisplayNames() {}

    static String name(ShipMissionProfile profile) {
        if (profile == null) return "";
        return LocalizationCatalog.text("ship_mission_profile." + profile.name().toLowerCase(java.util.Locale.ROOT) + ".name");
    }
}
