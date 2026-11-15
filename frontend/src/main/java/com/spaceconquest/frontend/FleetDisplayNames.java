package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipInstance;

/** Resolves fleet and independent ship identifiers for presentation. */
public final class FleetDisplayNames {
    private FleetDisplayNames() {}

    public static String ship(GameState state, String shipId) {
        if (state == null || shipId == null) return LocalizationCatalog.text("ui.fleets.unknown_ship");
        var ships = java.util.stream.Stream.concat(state.fleets().stream().flatMap(fleet -> fleet.ships().stream()),
                state.independentShips().stream().map(item -> item.ship())).toList();
        var selected = ships.stream().filter(ship -> ship.id().equals(shipId)).findFirst().orElse(null);
        if (selected == null) return LocalizationCatalog.text("ui.fleets.unknown_ship");
        String designName = state.shipDesigns().stream().filter(design -> design.id().equals(selected.designId()))
                .map(design -> design.name()).findFirst().orElse(LocalizationCatalog.text("ui.fleets.unknown_ship"));
        var sameDesign = ships.stream().filter(ship -> ship.ownerEntityId().equals(selected.ownerEntityId())
                && ship.designId().equals(selected.designId())).toList();
        if (sameDesign.size() < 2) return designName;
        int ordinal = 1;
        for (var ship : sameDesign) {
            if (ship.id().equals(shipId)) break;
            ordinal++;
        }
        return LocalizationCatalog.format("ui.fleets.ship_instance", designName, ordinal);
    }

    static String system(GameState state, String systemId) {
        if (state == null || systemId == null) return LocalizationCatalog.text("ui.fleets.unknown_system");
        return state.solarSystems().stream().filter(system -> system.id().equals(systemId))
                .map(system -> LocalizationCatalog.textOr("system." + system.id() + ".name", system.name()))
                .findFirst().orElse(LocalizationCatalog.text("ui.fleets.unknown_system"));
    }

    static String body(GameState state, String bodyId) {
        if (state == null || bodyId == null) return LocalizationCatalog.text("ui.fleets.unknown_site");
        for (var system : state.solarSystems()) {
            for (var planet : system.planets()) {
                if (planet.id().equals(bodyId)) return LocalizationCatalog.textOr("body." + bodyId + ".name", planet.name());
                for (var moon : planet.moons())
                    if (moon.id().equals(bodyId)) return LocalizationCatalog.textOr("body." + bodyId + ".name", moon.name());
            }
        }
        return state.orbitalStations().stream().filter(station -> station.id().equals(bodyId))
                .map(station -> station.name()).findFirst().orElse(LocalizationCatalog.text("ui.fleets.unknown_site"));
    }

    static String site(GameState state, FleetLocation.Site site) {
        if (site == null) return LocalizationCatalog.text("ui.fleets.unknown_site");
        String location = switch (site.kind()) {
            case SURFACE, ORBIT -> body(state, site.entityId());
            case DOCKED -> body(state, site.entityId());
            case DEEP_SPACE -> deepSpace(state, site.entityId());
        };
        String kind = LocalizationCatalog.text("ui.fleets.site_kind." + site.kind().name().toLowerCase(java.util.Locale.ROOT));
        return LocalizationCatalog.format("ui.fleets.site_location", kind, location);
    }

    private static String deepSpace(GameState state, String entityId) {
        if (state != null && entityId != null) {
            var belt = state.solarSystems().stream().flatMap(system -> system.asteroidBelts().stream())
                    .filter(item -> item.id().equals(entityId)).findFirst().orElse(null);
            if (belt != null) return AsteroidBeltDisplayNames.name(belt);
            if (state.asteroidMiningBases().stream().anyMatch(base -> base.beltId().equals(entityId)))
                return state.asteroidMiningBases().stream().filter(base -> base.beltId().equals(entityId))
                        .map(base -> base.name()).findFirst().orElse(LocalizationCatalog.text("ui.fleets.deep_space"));
        }
        return LocalizationCatalog.text("ui.fleets.deep_space");
    }
}
