package com.spaceconquest.frontend;

import com.spaceconquest.engine.ship.ShipCapabilities;
import com.spaceconquest.engine.ship.ShipDesign;

import java.util.stream.Collectors;

/** Localized names for the capabilities supported by a ship's installed modules. */
public final class ShipCapabilityDisplayNames {
    private ShipCapabilityDisplayNames() {}

    public static String summary(ShipDesign design) {
        var capabilities = ShipCapabilities.missionCapabilities(design);
        if (capabilities.isEmpty()) return LocalizationCatalog.textOr("ui.ship_designer.no_specialized_capabilities", "General purpose");
        return capabilities.stream().map(ShipCapabilityDisplayNames::name).collect(Collectors.joining(", "));
    }

    public static String name(String id) {
        if (id == null || id.isBlank()) return LocalizationCatalog.text("ui.ship_designer.unknown_capability");
        return LocalizationCatalog.textOr("ship_capability." + id + ".name",
                LocalizationCatalog.text("ui.ship_designer.unknown_capability"));
    }
}
