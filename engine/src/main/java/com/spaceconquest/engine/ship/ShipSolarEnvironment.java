package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.SolarRadiation;

/** Conservative illumination envelopes until local orbital geometry is modeled. Distances are in km. */
public record ShipSolarEnvironment(double fluxRelativeToEarth, double lightHours, double darkHours,
                                   String descriptionId) {
    public static final double AU_KM = SolarRadiation.AU_KM;
    public static final ShipSolarEnvironment DARK = new ShipSolarEnvironment(0, 24, 0,
            "dark_unknown_or_transit");

    public ShipSolarEnvironment {
        if (!Double.isFinite(fluxRelativeToEarth) || fluxRelativeToEarth < 0
                || lightHours <= 0 || darkHours < 0 || !Double.isFinite(lightHours + darkHours))
            throw new IllegalArgumentException("Invalid illumination envelope");
    }

    public static ShipSolarEnvironment at(GameState state, Fleet fleet, FleetLocation.Site site) {
        if (fleet.isInterstellarTransit()) return DARK;
        SolarSystem system = state.solarSystems().stream().filter(item -> item.id().equals(fleet.currentSystemId()))
                .findFirst().orElse(null);
        if (system == null) return DARK;
        if (site.kind() == FleetLocation.Kind.DEEP_SPACE) {
            var deposit = state.geologicalDeposits().stream().filter(item -> site.entityId().equals(item.id()))
                    .findFirst().orElse(null);
            if (deposit != null) {
                var position = LocalSiteGeometry.position(state, system.id(), site);
                if (position == null) return DARK;
                double distance = Math.hypot(Math.hypot(position.xMeters(), position.yMeters()), position.zMeters()) / 1000;
                return new ShipSolarEnvironment(SolarRadiation.factor(system, distance), 24, 0,
                        "asteroid_fixed_position");
            }
            double bodyDistance = SolarRadiation.bodyDistanceKm(system, site.entityId());
            double distance = site.entityId().equals(system.id() + "_star") ? Math.max(1, system.sunDiameter())
                    : bodyDistance > 0 ? bodyDistance : SolarRadiation.systemSpaceDistanceKm(system);
            return new ShipSolarEnvironment(SolarRadiation.factor(system, distance), 24, 0,
                    "system_space_approximate_rendezvous");
        }
        String body = site.kind() == FleetLocation.Kind.DOCKED ? state.orbitalStations().stream()
                .filter(station -> station.id().equals(site.entityId()))
                .map(station -> station.planetOrbitId() == null ? "" : station.planetOrbitId())
                .findFirst().orElse("") : site.entityId();
        if (site.kind() == FleetLocation.Kind.DOCKED && body.isBlank()) {
            var position = LocalSiteGeometry.position(state, fleet.currentSystemId(), site);
            if (position == null) return DARK;
            double distance = Math.hypot(Math.hypot(position.xMeters(), position.yMeters()), position.zMeters()) / 1000;
            return new ShipSolarEnvironment(SolarRadiation.factor(system, distance), 24, 0,
                    "free_station_representative_position");
        }
        double distance = SolarRadiation.bodyDistanceKm(system, body);
        if (!Double.isFinite(distance) || distance <= 0) return DARK;
        double flux = SolarRadiation.factor(system, distance);
        return site.kind() == FleetLocation.Kind.SURFACE
                ? new ShipSolarEnvironment(flux, 12, 12, "surface_12_hour_night_weather_unmodeled")
                : new ShipSolarEnvironment(flux, 10, 2, "orbit_2_hour_eclipse_approximation");
    }

    public static ShipSolarEnvironment journey(GameState state, Fleet fleet, FleetLocation.Site destination) {
        if (atmosphericTravel(state, fleet, destination)) return new ShipSolarEnvironment(0, 24, 0,
                "arrays_unavailable_during_atmospheric_travel");
        ShipSolarEnvironment first = at(state, fleet, fleet.location().current());
        ShipSolarEnvironment last = at(state, fleet, destination);
        double dark = Math.max(first.darkHours(), last.darkHours());
        return new ShipSolarEnvironment(Math.min(first.fluxRelativeToEarth(), last.fluxRelativeToEarth()),
                dark >= 12 ? 12 : dark > 0 ? 10 : 24, dark,
                "conservative_local_transfer_envelope");
    }

    public static boolean atmosphericTravel(GameState state, Fleet fleet, FleetLocation.Site destination) {
        SolarSystem system = state.solarSystems().stream().filter(item -> item.id().equals(fleet.currentSystemId()))
                .findFirst().orElse(null);
        var origin = fleet.location().current();
        return origin.kind() == FleetLocation.Kind.SURFACE && SolarRadiation.hasAtmosphere(system, origin.entityId())
                || destination != null && destination.kind() == FleetLocation.Kind.SURFACE
                && SolarRadiation.hasAtmosphere(system, destination.entityId());
    }
}
