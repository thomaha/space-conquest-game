package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.SpaceDebrisField;
import com.spaceconquest.engine.combat.SpaceDebrisPolicy;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Adds data-configured clearance waypoints around debris detectable by the fleet. */
final class SpaceDebrisRoutePlanner {
    private SpaceDebrisRoutePlanner() {}

    static LocalSiteGeometry.Leg avoidDetectedDebris(GameState state, Fleet fleet, LocalSiteGeometry.Leg direct) {
        if (state == null || fleet == null || direct == null) return direct;
        double rangeMeters = sensorRangeMeters(state, fleet);
        if (rangeMeters <= 0) return direct;
        SpaceDebrisPolicy policy = loadPolicy();
        if (rangeMeters < policy.collisionRadiusMeters()) return direct;
        var route = new ArrayList<>(direct.points());
        var fields = state.fleetEngagements().stream().flatMap(battle -> battle.debrisFields().stream())
                .filter(field -> field.systemId().equals(fleet.currentSystemId()) && field.origin() != null
                        && field.hazardMassKg() > 0 && distance(route.getFirst(), field.origin()) <= rangeMeters)
                .sorted(Comparator.comparing(SpaceDebrisField::id)).toList();
        for (SpaceDebrisField field : fields) addDetour(route, field.origin(), policy);
        return route.size() == 2 ? direct : direct.withWaypoints(route.subList(1, route.size() - 1));
    }

    private static void addDetour(List<LocalSiteGeometry.Point> route, LocalSiteGeometry.Point origin,
                                  SpaceDebrisPolicy policy) {
        for (int index = 1; index < route.size(); index++) {
            var start = route.get(index - 1);
            var end = route.get(index);
            var detour = detour(start, end, origin, policy);
            if (detour.isEmpty()) continue;
            route.addAll(index, detour);
            return;
        }
    }

    private static List<LocalSiteGeometry.Point> detour(LocalSiteGeometry.Point start,
            LocalSiteGeometry.Point end, LocalSiteGeometry.Point origin, SpaceDebrisPolicy policy) {
        var direction = normalize(subtract(end, start));
        double length = norm(subtract(end, start));
        if (direction == null || length <= 0) return List.of();
        double projection = dot(subtract(origin, start), direction);
        double clamped = Math.clamp(projection, 0, length);
        var foot = add(start, scale(direction, clamped));
        var away = normalize(subtract(foot, origin));
        if (away == null) away = perpendicular(direction);
        if (away == null || distance(foot, origin) > policy.collisionRadiusMeters()
                || clamped < policy.collisionRadiusMeters() + policy.avoidanceLongitudinalClearanceMeters()
                || length - clamped < policy.collisionRadiusMeters() + policy.avoidanceLongitudinalClearanceMeters())
            return List.of();
        double along = policy.collisionRadiusMeters() + policy.avoidanceLongitudinalClearanceMeters();
        double lateral = policy.collisionRadiusMeters() + policy.avoidanceLateralClearanceMeters();
        return List.of(add(add(foot, scale(direction, -along)), scale(away, lateral)),
                add(add(foot, scale(direction, along)), scale(away, lateral)));
    }

    private static double sensorRangeMeters(GameState state, Fleet fleet) {
        return fleet.ships().stream().map(ship -> state.shipDesigns().stream()
                        .filter(design -> design.id().equals(ship.designId())).findFirst()
                        .map(design -> SensorModuleCatalog.profile(design, ship).rangeKm() * 1000).orElse(0.0))
                .mapToDouble(Double::doubleValue).max().orElse(0.0);
    }

    private static LocalSiteGeometry.Point perpendicular(LocalSiteGeometry.Point direction) {
        var first = normalize(new LocalSiteGeometry.Point(-direction.yMeters(), direction.xMeters(), 0));
        return first != null ? first : normalize(new LocalSiteGeometry.Point(0, -direction.zMeters(), direction.yMeters()));
    }

    private static SpaceDebrisPolicy loadPolicy() {
        try { return DataModelLoader.loadSpaceDebrisPolicy(); }
        catch (IOException exception) { throw new java.io.UncheckedIOException(exception); }
    }

    private static LocalSiteGeometry.Point normalize(LocalSiteGeometry.Point point) {
        double length = norm(point);
        return length <= 1e-9 ? null : scale(point, 1 / length);
    }
    private static LocalSiteGeometry.Point add(LocalSiteGeometry.Point a, LocalSiteGeometry.Point b) {
        return new LocalSiteGeometry.Point(a.xMeters() + b.xMeters(), a.yMeters() + b.yMeters(), a.zMeters() + b.zMeters());
    }
    private static LocalSiteGeometry.Point subtract(LocalSiteGeometry.Point a, LocalSiteGeometry.Point b) {
        return new LocalSiteGeometry.Point(a.xMeters() - b.xMeters(), a.yMeters() - b.yMeters(), a.zMeters() - b.zMeters());
    }
    private static LocalSiteGeometry.Point scale(LocalSiteGeometry.Point point, double amount) {
        return new LocalSiteGeometry.Point(point.xMeters() * amount, point.yMeters() * amount, point.zMeters() * amount);
    }
    private static double dot(LocalSiteGeometry.Point a, LocalSiteGeometry.Point b) {
        return a.xMeters() * b.xMeters() + a.yMeters() * b.yMeters() + a.zMeters() * b.zMeters();
    }
    private static double norm(LocalSiteGeometry.Point point) { return Math.sqrt(dot(point, point)); }
    private static double distance(LocalSiteGeometry.Point a, LocalSiteGeometry.Point b) { return norm(subtract(a, b)); }
}
