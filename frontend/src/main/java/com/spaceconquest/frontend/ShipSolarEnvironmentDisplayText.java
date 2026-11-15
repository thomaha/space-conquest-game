package com.spaceconquest.frontend;

import com.spaceconquest.engine.ship.ShipSolarEnvironment;

/** Localized presentation for the simulation's illumination-condition identifiers. */
final class ShipSolarEnvironmentDisplayText {
    private ShipSolarEnvironmentDisplayText() {}

    static String description(ShipSolarEnvironment environment) {
        if (environment == null || environment.descriptionId() == null || environment.descriptionId().isBlank())
            return LocalizationCatalog.text("ui.ship.power.solar_environment.unknown");
        return LocalizationCatalog.textOr("ui.ship.power.solar_environment." + environment.descriptionId(),
                LocalizationCatalog.text("ui.ship.power.solar_environment.unknown"));
    }
}
