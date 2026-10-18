package com.spaceconquest.engine.ship;

import org.junit.jupiter.api.Test;
import static com.spaceconquest.engine.ship.VectorFlight.*;
import static org.junit.jupiter.api.Assertions.*;

class TwoBodyCoastTest {
    private static final double MU = 3.98589196e14;
    private static final LocalSiteGeometry.Point TINY = new LocalSiteGeometry.Point(1e-30, 0, 0);
    private final TwoBodyFlight.Gravity gravity = new TwoBodyFlight.Gravity(MU, 6371000, null, 1e9);
    private LocalSiteGeometry.Point tilted(double x, double y) {
        return new LocalSiteGeometry.Point(x, y * Math.cos(.7), y * Math.sin(.7));
    }
    @Test void circularCoastingRetainsPositionAndVelocityAcrossManyRevolutions() {
        double radius = 7e6, speed = Math.sqrt(MU / radius), period = 2 * Math.PI * radius / speed;
        var result = TwoBodyCoast.advance(new LocalSiteGeometry.Point(radius, 0, 0),
                new LocalSiteGeometry.Point(0, speed, 0), gravity, period * 123.25);
        assertNotNull(result);
        assertEquals(0, norm(subtract(new LocalSiteGeometry.Point(0, radius, 0), result.position())), .001);
        assertEquals(0, norm(subtract(new LocalSiteGeometry.Point(-speed, 0, 0), result.velocity())), 1e-6);
    }
    @Test void inclinedEllipticCoastingMatchesTheIndependentKeplerEphemeris() {
        var orbit = new HohmannCoast(MU, 7e6, 14e6, .3);
        var initial = orbit.at(0);
        for (double time : new double[]{1, 120, 3600, 86400, 7 * 86400}) {
            var result = TwoBodyCoast.advance(tilted(initial.xMeters(), initial.yMeters()),
                    tilted(initial.vxMps(), initial.vyMps()), gravity, time);
            var expected = orbit.at(time);
            assertNotNull(result);
            assertEquals(0, norm(subtract(tilted(expected.xMeters(), expected.yMeters()), result.position())), .001);
            assertEquals(0, norm(subtract(tilted(expected.vxMps(), expected.vyMps()), result.velocity())), 1e-6);
            var trajectory = new VectorFlight.Trajectory(tilted(initial.xMeters(), initial.yMeters()),
                    tilted(initial.vxMps(), initial.vyMps()), TINY, TINY, 1, 7 * 86400, gravity);
            assertEquals(0, norm(subtract(tilted(expected.xMeters(), expected.yMeters()), trajectory.at(time).position())), .001);
        }
    }
    @Test void unsafeAndUnboundOrbitsRetainNumericalDomainChecks() {
        var position = new LocalSiteGeometry.Point(7e6, 0, 0);
        assertNull(TwoBodyCoast.advance(position, new LocalSiteGeometry.Point(0, Math.sqrt(2 * MU / 7e6) * 1.1, 0), gravity, 100));
        var boundary = new TwoBodyFlight.Gravity(MU, 6371000, null, 1e7);
        var orbit = new HohmannCoast(MU, 7e6, 14e6, 0); var initial = orbit.at(0);
        var velocity = new LocalSiteGeometry.Point(initial.vxMps(), initial.vyMps(), 0);
        assertNull(TwoBodyCoast.advance(position, velocity, boundary, 100));
        var trajectory = new VectorFlight.Trajectory(position, velocity, TINY, TINY, 1, orbit.coastSeconds(), boundary);
        assertThrows(IllegalArgumentException.class, () -> trajectory.at(orbit.coastSeconds()));
        var lowOrbit = new HohmannCoast(MU, 6e6, 14e6, 0); var apoapsis = lowOrbit.at(lowOrbit.coastSeconds());
        assertNull(TwoBodyCoast.advance(new LocalSiteGeometry.Point(apoapsis.xMeters(), apoapsis.yMeters(), 0),
                new LocalSiteGeometry.Point(apoapsis.vxMps(), apoapsis.vyMps(), 0), gravity, 1));
    }
}
