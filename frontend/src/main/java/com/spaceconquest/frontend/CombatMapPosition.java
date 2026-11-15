package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.galaxy.SensorPosition;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.LocalSiteGeometry;

/** Resolves combatant locations for system-map presentation. */
final class CombatMapPosition {
    private CombatMapPosition() {}

    static LocalSiteGeometry.Point independentShip(GameState state, String systemId, String shipId) {
        if (state == null || systemId == null || shipId == null) return null;
        IndependentShip ship = state.independentShips().stream()
                .filter(item -> item.id().equals(shipId) && systemId.equals(item.systemId()))
                .findFirst().orElse(null);
        return ship == null ? null : location(state, systemId, ship.location());
    }

    static LocalSiteGeometry.Point location(GameState state, String systemId, FleetLocation location) {
        if (isStationarySurfaceLocation(location)) {
            var bodyOrbit = FleetLocation.at(FleetLocation.Site.orbit(location.current().entityId(), 0.001));
            return SensorPosition.at(state, systemId, bodyOrbit);
        }
        LocalSiteGeometry.Point physicalPosition = SensorPosition.at(state, systemId, location);
        if (physicalPosition != null || !canInterpolate(location)) return physicalPosition;
        LocalSiteGeometry.Leg leg = LocalSiteGeometry.resolve(state, systemId,
                location.current(), location.destination());
        return leg == null ? null : interpolate(leg, location.progress());
    }

    private static boolean canInterpolate(FleetLocation location) {
        return location != null && location.inTransit()
                && location.localFlight() == null && location.orbitalFlight() == null;
    }

    private static boolean isStationarySurfaceLocation(FleetLocation location) {
        return location != null && !location.inTransit()
                && location.current().kind() == FleetLocation.Kind.SURFACE;
    }

    private static LocalSiteGeometry.Point interpolate(LocalSiteGeometry.Leg leg, double progress) {
        var from = leg.origin();
        var to = leg.destination();
        return new LocalSiteGeometry.Point(from.xMeters() + (to.xMeters() - from.xMeters()) * progress,
                from.yMeters() + (to.yMeters() - from.yMeters()) * progress,
                from.zMeters() + (to.zMeters() - from.zMeters()) * progress);
    }
}
