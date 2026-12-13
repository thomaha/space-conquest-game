package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.logistics.OrbitalFreightOrder;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.LocalTravel;
import com.spaceconquest.engine.ship.ShipPowerForecast;
import com.spaceconquest.engine.ship.ShipPowerState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StartOrbitalStationResupplyCommandTest {
    @Test
    void dockedShuttleCanRechargeFromStationBeforeReturningToThePlanet() throws Exception {
        var initial = new GalaxyGenerator().generateGameState(1, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        OrbitalStation station = initial.orbitalStations().getFirst();
        var fleet = initial.fleets().stream().filter(item -> item.ownerEntityId().equals(station.ownerEntityId())
                && item.location().stationaryAt(FleetLocation.Site.docked(station.id())))
                .findFirst().orElseThrow();
        var original = fleet.ships().getFirst();
        var depleted = original.withPowerState(new ShipPowerState(java.util.Map.of(), "rp1", "uranium",
                0, false, 1, 1, 0, 0, 0, 0, 0));
        var preparedFleet = fleet.withShips(java.util.List.of(depleted));
        var prepared = initial.withFleets(initial.fleets().stream()
                .map(item -> item.id().equals(fleet.id()) ? preparedFleet : item).toList());
        var source = prepared.commercialHubs().stream()
                .filter(hub -> hub.entityId().equals(station.planetOrbitId())).findFirst().orElseThrow();
        var command = new StartOrbitalStationResupplyCommand(station.ownerEntityId(), depleted.id(), station.id(),
                source.id(), true, 30, 90);
        var engine = new SpaceConquestEngine();
        engine.reset(command.apply(prepared));

        engine.stepTurn();

        var state = engine.getGameState();
        var charged = state.fleets().stream().filter(item -> item.id().equals(fleet.id()))
                .findFirst().orElseThrow().ships().getFirst();
        var order = state.orbitalFreightOrders().stream().filter(item -> item.shipId().equals(depleted.id()))
                .findFirst().orElseThrow();
        assertTrue(charged.powerState().batteryChargeKwh() > 0,
                "The docked shuttle should receive stored station power when its own arrays are unavailable.");
        var afterFirstTickFleet = state.fleets().stream().filter(item -> item.id().equals(fleet.id()))
                .findFirst().orElseThrow();
        assertTrue(order.status().contains("Charging from the station grid")
                        || !afterFirstTickFleet.location().stationaryAt(FleetLocation.Site.docked(station.id())),
                "The shuttle should charge at the station before it departs. " + order.status());
        for (int day = 0; day < 10; day++) {
            var currentFleet = engine.getGameState().fleets().stream()
                    .filter(item -> item.id().equals(fleet.id())).findFirst().orElseThrow();
            if (!currentFleet.location().stationaryAt(FleetLocation.Site.docked(station.id()))) break;
            engine.stepTurn();
        }
        var finalState = engine.getGameState();
        var finalFleet = finalState.fleets().stream().filter(item -> item.id().equals(fleet.id()))
                .findFirst().orElseThrow();
        assertTrue(finalFleet.location().inTransit()
                        || finalFleet.location().stationaryAt(FleetLocation.Site.surface(source.entityId())),
                "Stored station electricity should eventually charge the shuttle enough to reach the planet. "
                        + finalFleet.location() + ", " + finalFleet.ships().getFirst().powerState()
                        + ", grid=" + finalState.powerGrids().stream()
                        .filter(item -> item.entityId().equals(station.id())).findFirst().orElse(null)
                        + ", order=" + finalState.orbitalFreightOrders().stream()
                        .filter(item -> item.shipId().equals(depleted.id())).findFirst().orElse(null));
    }

    @Test
    void dockedOpeningShuttleCanBeAssignedToReturnToPlanetForResupply() throws Exception {
        var state = new GalaxyGenerator().generateGameState(1, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        OrbitalStation station = state.orbitalStations().getFirst();
        var fleet = state.fleets().stream().filter(item -> item.ownerEntityId().equals(station.ownerEntityId())
                && item.location().stationaryAt(FleetLocation.Site.docked(station.id())))
                .findFirst().orElseThrow();
        var source = state.commercialHubs().stream()
                .filter(hub -> hub.entityId().equals(station.planetOrbitId())).findFirst().orElseThrow();
        var command = new StartOrbitalStationResupplyCommand(station.ownerEntityId(),
                fleet.ships().getFirst().id(), station.id(), source.id(), true, 30, 90);

        assertTrue(command.validate(state), "The shuttle has fuel and a local route to the surface market.");
        var ordered = command.apply(state);
        var order = ordered.orbitalFreightOrders().getFirst();
        assertEquals(OrbitalFreightOrder.Phase.TO_SOURCE, order.phase());
        assertEquals(station.id(), order.destinationStationId());
        assertEquals(source.id(), order.sourceHubId());
    }

    @Test
    @Timeout(90)
    void dockedShuttleAutomaticallySourcesDeliversAndReturnsWithoutOrbitalRefueling() throws Exception {
        var initial = new GalaxyGenerator().generateGameState(1, 0, GameStartScenario.PRE_SPACE_FLIGHT);
        OrbitalStation station = initial.orbitalStations().getFirst();
        var fleet = initial.fleets().stream().filter(item -> item.ownerEntityId().equals(station.ownerEntityId())
                && item.location().stationaryAt(FleetLocation.Site.docked(station.id())))
                .findFirst().orElseThrow();
        var source = initial.commercialHubs().stream()
                .filter(hub -> hub.entityId().equals(station.planetOrbitId())).findFirst().orElseThrow();
        var command = new StartOrbitalStationResupplyCommand(station.ownerEntityId(),
                fleet.ships().getFirst().id(), station.id(), source.id(), true, 30, 90);
        var ordered = command.apply(initial);
        assertTrue(command.validate(initial));

        var engine = new SpaceConquestEngine();
        engine.reset(ordered);
        boolean delivered = false;
        boolean returnedToSource = false;
        for (int day = 0; day < 90; day++) {
            engine.stepTurn();
            var state = engine.getGameState();
            var order = state.orbitalFreightOrders().stream()
                    .filter(item -> item.shipId().equals(fleet.ships().getFirst().id())).findFirst().orElse(null);
            var currentFleet = state.fleets().stream().filter(item -> item.id().equals(fleet.id()))
                    .findFirst().orElseThrow();
            if (order == null) continue;
            if (day == 0) {
                var power = currentFleet.ships().getFirst().powerState();
                assertEquals(0, power.unmetEssentialHours(), 1e-9,
                        "Port charging must happen before the shuttle's first daily power accounting");
                assertEquals(0, power.lastUnmetEssentialKwh(), 1e-9);
            }
            delivered |= order.phase() == OrbitalFreightOrder.Phase.RETURNING
                    || order.phase() == OrbitalFreightOrder.Phase.MONITORING
                    && order.status().contains("Returned to the source");
            returnedToSource |= delivered && order.phase() == OrbitalFreightOrder.Phase.MONITORING
                    && currentFleet.location().stationaryAt(FleetLocation.Site.surface(source.entityId()));
            if (returnedToSource) break;
            if (order.phase() == OrbitalFreightOrder.Phase.TO_SOURCE
                    && "Waiting for a valid powered travel plan.".equals(order.status())) break;
        }
        var finalState = engine.getGameState();
        var finalOrder = finalState.orbitalFreightOrders().stream()
                .filter(item -> item.shipId().equals(fleet.ships().getFirst().id())).findFirst().orElse(null);
        var finalFleet = finalState.fleets().stream().filter(item -> item.id().equals(fleet.id()))
                .findFirst().orElseThrow();
        var sourceSite = FleetLocation.Site.surface(source.entityId());
        var plan = LocalTravel.plan(finalState, finalFleet, sourceSite);
        var power = plan == null ? null : ShipPowerForecast.departure(finalState, finalFleet, sourceSite, plan, null);
        String diagnostics = "Current order: " + finalOrder + ", location=" + finalFleet.location()
                + ", fuelKg=" + finalFleet.ships().getFirst().currentFuelKg()
                + ", batteryKwh=" + finalFleet.ships().getFirst().powerState().batteryChargeKwh()
                + ", route=" + plan + ", power=" + power;
        assertTrue(delivered, "The shuttle should deliver station provisions before returning. " + diagnostics);
        assertTrue(returnedToSource, "The shuttle should automatically return to its source after delivery. " + diagnostics);
    }
}
