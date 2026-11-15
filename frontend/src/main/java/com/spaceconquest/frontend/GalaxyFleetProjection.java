package com.spaceconquest.frontend;

import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.IndependentShip;
import javafx.geometry.Point2D;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Read-only map coordinates for fleet and independent-ship markers. */
final class GalaxyFleetProjection {
    record Viewport(double width, double height, double panX, double panY, double zoom) {
        double centerX() { return width / 2.0 + panX; }
        double centerY() { return height / 2.0 + panY; }
    }

    record Positions(Viewport viewport, Map<String, Point2D> fleets, Map<String, Point2D> independentShips) {
        Positions {
            fleets = Map.copyOf(fleets);
            independentShips = Map.copyOf(independentShips);
        }
    }

    private GalaxyFleetProjection() {}

    static Positions project(List<SolarSystem> systems, List<Fleet> fleets,
                             List<IndependentShip> independentShips, List<OrbitalStation> stations,
                             Viewport viewport) {
        var systemsById = new HashMap<String, SolarSystem>();
        systems.forEach(system -> systemsById.put(system.id(), system));
        var stationsById = new HashMap<String, OrbitalStation>();
        stations.forEach(station -> stationsById.put(station.id(), station));
        var fleetPositions = new HashMap<String, Point2D>();
        fleets.forEach(fleet -> fleetPositions.put(fleet.id(), position(fleet, systemsById, stationsById, viewport)));
        var shipPositions = new HashMap<String, Point2D>();
        independentShips.forEach(ship -> shipPositions.put(ship.id(),
                position(ship.asFleetProxy(), systemsById, stationsById, viewport)));
        return new Positions(viewport, fleetPositions, shipPositions);
    }

    static Point2D position(Fleet fleet, List<SolarSystem> systems,
                             List<OrbitalStation> stations, Viewport viewport) {
        var systemsById = new HashMap<String, SolarSystem>();
        systems.forEach(system -> systemsById.put(system.id(), system));
        var stationsById = new HashMap<String, OrbitalStation>();
        stations.forEach(station -> stationsById.put(station.id(), station));
        return position(fleet, systemsById, stationsById, viewport);
    }

    private static Point2D position(Fleet fleet, Map<String, SolarSystem> systems,
                                    Map<String, OrbitalStation> stations, Viewport viewport) {
        SolarSystem system = systems.get(fleet.currentSystemId());
        if (system == null) return new Point2D(viewport.centerX() + fleet.coordinateX() * 1.5 * viewport.zoom(),
                viewport.centerY() + fleet.coordinateY() * 1.5 * viewport.zoom());
        Point2D origin = systemPixel(system, viewport);
        if (fleet.isInterstellarTransit()) {
            SolarSystem target = systems.get(fleet.targetSystemId());
            return target == null ? origin : between(origin, systemPixel(target, viewport), fleet.transitProgress());
        }
        FleetLocation location = fleet.location();
        Point2D current = sitePixel(system, location.current(), systems, stations, viewport);
        return location.inTransit() ? between(current,
                sitePixel(system, location.destination(), systems, stations, viewport), location.progress()) : current;
    }

    private static Point2D systemPixel(SolarSystem system, Viewport viewport) {
        return new Point2D(viewport.centerX() + system.x() * 1.5 * viewport.zoom(),
                viewport.centerY() + system.y() * 1.5 * viewport.zoom());
    }

    private static Point2D sitePixel(SolarSystem system, FleetLocation.Site site,
                                     Map<String, SolarSystem> systems,
                                     Map<String, OrbitalStation> stations, Viewport viewport) {
        Point2D center = systemPixel(system, viewport);
        String bodyId = site.entityId();
        if (site.kind() == FleetLocation.Kind.DOCKED) {
            OrbitalStation station = stations.get(site.entityId());
            if (station == null || station.planetOrbitId() == null) return center.add(14 * viewport.zoom(), 0);
            bodyId = station.planetOrbitId();
        }
        int index = 1;
        for (Planet planet : system.planets()) {
            double radius = (25.0 + index * 15.0) * viewport.zoom();
            Point2D planetPoint = center.add(Math.cos(index * 1.2) * radius, Math.sin(index * 1.2) * radius);
            if (bodyId.equals(planet.id())) return siteOffset(planetPoint, site.kind(), viewport.zoom());
            Point2D moonPoint = moonPixel(planet, bodyId, planetPoint, viewport.zoom());
            if (moonPoint != null) return siteOffset(moonPoint, site.kind(), viewport.zoom());
            index++;
        }
        return site.kind() == FleetLocation.Kind.DEEP_SPACE ? center : siteOffset(center, site.kind(), viewport.zoom());
    }

    private static Point2D moonPixel(Planet planet, String bodyId, Point2D planetPoint, double zoom) {
        int moonIndex = 1;
        for (var moon : planet.moons()) {
            if (bodyId.equals(moon.id())) return planetPoint.add(Math.cos(moonIndex * 1.4) * 10 * zoom,
                    Math.sin(moonIndex * 1.4) * 10 * zoom);
            moonIndex++;
        }
        return null;
    }

    private static Point2D siteOffset(Point2D point, FleetLocation.Kind kind, double zoom) {
        return kind == FleetLocation.Kind.SURFACE ? point
                : point.add(kind == FleetLocation.Kind.DOCKED ? 14 * zoom : 8 * zoom, 0);
    }

    private static Point2D between(Point2D from, Point2D to, double progress) {
        return new Point2D(from.getX() + (to.getX() - from.getX()) * progress,
                from.getY() + (to.getY() - from.getY()) * progress);
    }
}
