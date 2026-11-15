package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.galaxy.SensorPosition;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.LocalSiteGeometry;
import com.spaceconquest.engine.ship.ShipInstance;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class CombatMapPositionTest {
    @Test
    void resolvesIndependentCombatantPositionFromItsCurrentLocation() {
        var location = FleetLocation.at(FleetLocation.Site.deepSpace("sol_star"));
        var ship = new ShipInstance("freighter-1", "cargo-design", "civilian", 100, 0, 0, Map.of());
        var independent = new IndependentShip(ship, "sol", 0, 0, location, "ALL");
        var state = state(List.of(independent));

        assertEquals(SensorPosition.at(state, "sol", location),
                CombatMapPosition.independentShip(state, "sol", "freighter-1"));
        assertNull(CombatMapPosition.independentShip(state, "alpha", "freighter-1"));
    }

    @Test
    void interpolatesGenericTransitForMapPresentation() {
        var from = FleetLocation.Site.deepSpace();
        var to = FleetLocation.Site.deepSpace("sol_star");
        var location = new FleetLocation(from, to, .25, 4);
        var state = state(List.of());
        var leg = LocalSiteGeometry.resolve(state, "sol", from, to);
        var expected = new LocalSiteGeometry.Point(leg.origin().xMeters()
                + (leg.destination().xMeters() - leg.origin().xMeters()) * .25,
                leg.origin().yMeters() + (leg.destination().yMeters() - leg.origin().yMeters()) * .25,
                leg.origin().zMeters() + (leg.destination().zMeters() - leg.origin().zMeters()) * .25);

        assertEquals(expected, CombatMapPosition.location(state, "sol", location));
    }

    @Test
    void resolvesSurfaceDefensePositionAtTheDefendedBody() {
        var earth = new Planet("earth", "Earth", "", 5.97e24, 9.81, 149_600_000, 0,
                12_742, "terrestrial", "", true, 0, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0,
                1.989e30, 1_392_700, "yellow", List.of(earth), List.of());
        var state = GameState.builder().solarSystems(List.of(system)).build();
        var surface = FleetLocation.at(FleetLocation.Site.surface("earth"));
        var expected = SensorPosition.at(state, "sol", FleetLocation.at(FleetLocation.Site.orbit("earth", 0.001)));

        assertEquals(expected, CombatMapPosition.location(state, "sol", surface));
    }

    private GameState state(List<IndependentShip> independentShips) {
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0,
                1.989e30, 1_392_700, "yellow", List.of(), List.of());
        return GameState.builder().solarSystems(List.of(system)).independentShips(independentShips).build();
    }
}
