package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SaveGameManager;
import com.spaceconquest.engine.SolarRadiation;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import com.spaceconquest.engine.combat.SpaceDebrisField;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpaceDebrisRoutePlannerTest {
    @TempDir Path directory;

    @Test
    void sensorEquippedRouteAddsClearanceWaypointsAroundWreck() throws IOException {
        GameState state = stateWithSensorAndWreck();
        var fleet = state.fleets().getFirst();
        var start = new LocalSiteGeometry.Point(0, 0, 0);
        var end = new LocalSiteGeometry.Point(100_000, 0, 0);
        var wreck = new LocalSiteGeometry.Point(50_000, 0, 0);
        var direct = new LocalSiteGeometry.Leg(start, end, 100_000);
        var planned = SpaceDebrisRoutePlanner.avoidDetectedDebris(state, fleet, direct);

        assertEquals(2, planned.waypoints().size());
        assertTrue(planned.distanceMeters() > direct.distanceMeters());
        assertTrue(pathClears(planned, wreck, DataModelLoader.loadSpaceDebrisPolicy().collisionRadiusMeters()));
        assertTrue(distance(planned.positionAt(planned.distanceMeters() / 2), wreck)
                > DataModelLoader.loadSpaceDebrisPolicy().collisionRadiusMeters());
    }

    @Test
    void detourWaypointsSurviveSaveAndLoad() throws IOException {
        GameState state = stateWithSensorAndWreck();
        var fleet = state.fleets().getFirst();
        var planned = SpaceDebrisRoutePlanner.avoidDetectedDebris(state, fleet,
                new LocalSiteGeometry.Leg(new LocalSiteGeometry.Point(0, 0, 0),
                        new LocalSiteGeometry.Point(100_000, 0, 0), 100_000));
        var trajectory = new FlightMotion.Trajectory(0, 0, 1, 100, 100, 0, 100);
        var motion = trajectory.at(0);
        var flight = new LocalFlight(planned, motion, Map.of(), Map.of(), false, false);
        var location = new FleetLocation(fleet.location().current(), FleetLocation.Site.deepSpace(), 0, 1, flight);
        var traveling = fleet.withLocation(location);
        var withFlight = state.withFleets(List.of(traveling));
        var save = directory.resolve("debris-route.scsave");

        var manager = new SaveGameManager();
        manager.save(save.toFile(), withFlight, 1, "2026-10-26T00:00:00Z");
        var restored = manager.load(save.toFile()).fleets().getFirst().location().localFlight().geometry();

        assertEquals(planned, restored);
    }

    private static boolean pathClears(LocalSiteGeometry.Leg route, LocalSiteGeometry.Point wreck, double radius) {
        var points = route.points();
        for (int index = 1; index < points.size(); index++) {
            if (distanceToSegment(points.get(index - 1), points.get(index), wreck) <= radius) return false;
        }
        return true;
    }

    private static double distanceToSegment(LocalSiteGeometry.Point start, LocalSiteGeometry.Point end,
                                            LocalSiteGeometry.Point target) {
        var delta = subtract(end, start);
        double lengthSquared = dot(delta, delta);
        double fraction = Math.clamp(dot(subtract(target, start), delta) / lengthSquared, 0, 1);
        return distance(add(start, scale(delta, fraction)), target);
    }

    private static GameState stateWithSensorAndWreck() throws IOException {
        var sensor = new ShipSensorProfile(2_000, 1);
        var design = new ShipDesign("sensor-design", "Sensor ship", "owner", ShipRole.EXPLORER, "steel",
                List.of("mod_basic_sensors"), "steel", 0, 1000, 1000, 0, 0, 1000, 0, 0,
                false, false, ShipManufacturingProfile.baseline(), null, sensor);
        var ship = new ShipInstance("sensor-ship", design.id(), "owner", 1000, 0, 0, Map.of());
        var fleet = new Fleet("sensor-fleet", "Sensor fleet", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship)).withLocation(FleetLocation.at(FleetLocation.Site.orbit("earth")));
        var debris = new SpaceDebrisField("wreck:test", "enemy", "enemy-design", "sol", "DEEP_SPACE",
                "system_space", 1000, Map.of(), List.of(), 0, 100_000, new LocalSiteGeometry.Point(50_000, 0, 0));
        var battle = new FleetEngagementRecord(1, "sol", "DEEP_SPACE", "system_space", "a", "owner",
                "b", "enemy", "owner", List.of(), 1, null, List.of(), List.of(), List.of(), List.of(), List.of(debris));
        return GameState.builder().solarSystems(List.of(system())).shipDesigns(List.of(design)).fleets(List.of(fleet))
                .fleetEngagements(List.of(battle)).build();
    }

    private static SolarSystem system() {
        var earth = new Planet("earth", "Earth", "", 1, 9.81, SolarRadiation.AU_KM, 15, 12000,
                "terrestrial", "air", true, 0, List.of(), List.of(), List.of());
        return new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG,
                1392000, "yellow", List.of(earth), List.of());
    }

    private static LocalSiteGeometry.Point add(LocalSiteGeometry.Point a, LocalSiteGeometry.Point b) {
        return new LocalSiteGeometry.Point(a.xMeters() + b.xMeters(), a.yMeters() + b.yMeters(), a.zMeters() + b.zMeters());
    }
    private static LocalSiteGeometry.Point subtract(LocalSiteGeometry.Point a, LocalSiteGeometry.Point b) {
        return new LocalSiteGeometry.Point(a.xMeters() - b.xMeters(), a.yMeters() - b.yMeters(), a.zMeters() - b.zMeters());
    }
    private static LocalSiteGeometry.Point scale(LocalSiteGeometry.Point point, double factor) {
        return new LocalSiteGeometry.Point(point.xMeters() * factor, point.yMeters() * factor, point.zMeters() * factor);
    }
    private static double dot(LocalSiteGeometry.Point a, LocalSiteGeometry.Point b) {
        return a.xMeters() * b.xMeters() + a.yMeters() * b.yMeters() + a.zMeters() * b.zMeters();
    }
    private static double distance(LocalSiteGeometry.Point a, LocalSiteGeometry.Point b) {
        return Math.sqrt(dot(subtract(a, b), subtract(a, b)));
    }
}
