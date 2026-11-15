package com.spaceconquest.frontend;

import com.spaceconquest.engine.macrostructure.StationModule;

import java.util.Locale;

/** Resolves orbital module names and types through locale fields. */
public final class StationModuleDisplayNames {
    private StationModuleDisplayNames() {}

    public static String type(StationModule module) {
        return module == null ? unknown() : type(module.type());
    }

    public static String type(String typeId) {
        if (typeId == null || typeId.isBlank()) return unknown();
        String key = "station_module.type." + typeId.toLowerCase(Locale.ROOT) + ".name";
        return LocalizationCatalog.textOr(key, unknown());
    }

    public static String name(StationModule module) {
        if (module == null) return unknown();
        String applicationId = module.productionApplicationId();
        if (applicationId != null && !applicationId.isBlank())
            return TechnologyDisplayNames.application(applicationId);
        String typeKey = "station_module.type." + module.type().toLowerCase(Locale.ROOT) + ".name";
        String localizedType = LocalizationCatalog.text(typeKey);
        if (!localizedType.startsWith("⟦")) return localizedType;
        String componentName = ShipModuleDisplayNames.name(module.type());
        return componentName.equals(LocalizationCatalog.text("ui.ship_designer.unknown_module"))
                ? unknown() : componentName;
    }

    private static String unknown() {
        return LocalizationCatalog.text("ui.stations.module.unknown");
    }
}
