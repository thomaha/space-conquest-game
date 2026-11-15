package com.spaceconquest.frontend;

import com.spaceconquest.engine.ship.ShipApplicationProduction;
import com.spaceconquest.engine.ship.ShipModule;

/** Resolves installed ship-module choices through locale fields. */
final class ShipModuleDisplayNames {
    private ShipModuleDisplayNames() {}

    static String name(ShipModule module) {
        if (module == null) return "";
        return name(module.id());
    }

    static String name(String moduleId) {
        if (moduleId == null || moduleId.isBlank()) return LocalizationCatalog.text("ui.ship_designer.unknown_module");
        String moduleName = LocalizationCatalog.textOr("ship_module." + moduleId + ".name", null);
        if (!moduleName.startsWith("⟦")) return moduleName;
        String applicationId = ShipApplicationProduction.applicationId(moduleId);
        if (applicationId != null) {
            String applicationName = LocalizationCatalog.textOr("application." + applicationId + ".name", null);
            if (!applicationName.startsWith("⟦")) return applicationName;
        }
        return LocalizationCatalog.text("ui.ship_designer.unknown_module");
    }
}
