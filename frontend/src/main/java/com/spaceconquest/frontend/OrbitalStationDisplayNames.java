package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;

/** Formats orbital station locations and summaries from the current snapshot. */
public final class OrbitalStationDisplayNames {
    private OrbitalStationDisplayNames() {}

    public static String location(GameState state, OrbitalStation station) {
        if (station == null) return LocalizationCatalog.text("ui.fleets.unknown_site");
        if (station.planetOrbitId() != null && !station.planetOrbitId().isBlank())
            return FleetDisplayNames.body(state, station.planetOrbitId());
        return LocalizationCatalog.format("ui.stations.free_orbit",
                FleetDisplayNames.system(state, station.systemId()));
    }

    public static String summary(GameState state, OrbitalStation station) {
        if (station == null) return "";
        int modules = station.modules() == null ? 0 : station.modules().size();
        return LocalizationCatalog.format("ui.stations.system_entry", station.name(),
                location(state, station), modules);
    }
}
