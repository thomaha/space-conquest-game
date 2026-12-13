package com.spaceconquest.control;

import com.spaceconquest.control.command.SetFleetStanceCommand;
import com.spaceconquest.control.command.CancelShipyardTravelIntentCommand;
import com.spaceconquest.control.command.ResolveArrivedShipyardRefitCommand;
import com.spaceconquest.control.command.QueueShipRefitCommand;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandLinkOrderTest {
    @Test
    void autonomousShipOrderNeedsAnInhabitedStationCommandLink() {
        var fleet = autonomousFleet();
        var command = new SetFleetStanceCommand(fleet.id(), "AGGRESSIVE");

        assertFalse(command.validate(world(fleet, null)));
        assertFalse(command.validate(world(fleet, station(false))));
        assertTrue(command.validate(world(fleet, station(true))));
    }

    @Test
    void disconnectedShipsCannotChangeFleetMembershipThroughDirectApply() {
        var source = autonomousFleet();
        var first = source.ships().getFirst();
        var second = new ShipInstance("probe-2", first.designId(), first.ownerEntityId(), 100, 0, 100, Map.of());
        var third = new ShipInstance("probe-3", first.designId(), first.ownerEntityId(), 100, 0, 100, Map.of());
        var fourth = new ShipInstance("probe-4", first.designId(), first.ownerEntityId(), 100, 0, 100, Map.of());
        source = source.withShips(List.of(first, second));
        var target = new Fleet("target", "Target", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(third), source.location());
        var independent = new IndependentShip(fourth, "sol", 0, 0, source.location(), "ALL");
        var state = world(source, null).withFleets(List.of(source, target)).withIndependentShips(List.of(independent));

        var merge = new com.spaceconquest.control.command.MergeFleetsCommand("owner", source.id(), target.id());
        var split = new com.spaceconquest.control.command.SplitFleetCommand("owner", source.id(),
                List.of(first.id()), "split", "Split fleet");
        var transfer = new com.spaceconquest.control.command.TransferFleetShipsCommand("owner", source.id(),
                target.id(), List.of(second.id()));
        var attach = new com.spaceconquest.control.command.AttachIndependentShipCommand("owner", fourth.id(), target.id());
        var detach = new com.spaceconquest.control.command.DetachIndependentShipsCommand("owner", source.id(), List.of(first.id()));

        assertFalse(merge.validate(state));
        assertFalse(split.validate(state));
        assertFalse(transfer.validate(state));
        assertFalse(attach.validate(state));
        assertFalse(detach.validate(state));
        assertEquals(state.fleets(), merge.apply(state).fleets());
        assertEquals(state.fleets(), split.apply(state).fleets());
        assertEquals(state.fleets(), transfer.apply(state).fleets());
        assertEquals(state.fleets(), attach.apply(state).fleets());
        assertEquals(state.independentShips(), attach.apply(state).independentShips());
        assertEquals(state.fleets(), detach.apply(state).fleets());
        assertEquals(state.independentShips(), detach.apply(state).independentShips());
    }

    @Test
    void autonomousRefitPlanCancellationNeedsCommandLink() {
        var fleet = autonomousFleet();
        var intent = new ShipyardTravelIntent("owner", fleet.id(), "sol", FleetLocation.Kind.DOCKED,
                "yard", fleet.ships().getFirst().id(), "advanced-design", false,
                ShipyardTravelIntent.RefitPolicy.BEST_AVAILABLE);
        var disconnected = world(fleet, null).toBuilder()
                .shipyardLedger(com.spaceconquest.engine.ship.ShipyardLedger.empty().travelIntent(fleet.id(), intent))
                .build();
        var command = new CancelShipyardTravelIntentCommand("owner", fleet.id());

        assertFalse(command.validate(disconnected));
        assertEquals(intent, command.apply(disconnected).shipyardLedger().travelIntents().get(fleet.id()));

        var travelOnly = new ShipyardTravelIntent("owner", fleet.id(), "sol", FleetLocation.Kind.DOCKED, "yard");
        var cancellableTrip = disconnected.toBuilder().shipyardLedger(
                com.spaceconquest.engine.ship.ShipyardLedger.empty().travelIntent(fleet.id(), travelOnly)).build();
        assertFalse(new CancelShipyardTravelIntentCommand("owner", fleet.id()).validate(cancellableTrip));
        var linkedTrip = cancellableTrip.toBuilder().orbitalStations(List.of(station(true))).build();
        var cancelTrip = new CancelShipyardTravelIntentCommand("owner", fleet.id());
        assertTrue(cancelTrip.validate(linkedTrip));
        assertFalse(cancelTrip.apply(linkedTrip).shipyardLedger().travelIntents().containsKey(fleet.id()));

        var arrivedFleet = fleet.withLocation(FleetLocation.at(FleetLocation.Site.docked("yard")));
        var dock = new StationModule("dock", "Docking port", StationModule.TYPE_DOCKING_PORT,
                1, 0, 0, 0, Map.of(), "", 0, true);
        var yard = new OrbitalStation("yard", "Yard", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 1, List.of(dock), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var atYard = disconnected.toBuilder().fleets(List.of(arrivedFleet)).orbitalStations(List.of(yard)).build();
        var resolve = new ResolveArrivedShipyardRefitCommand("owner", fleet.id(),
                fleet.ships().getFirst().id(), "advanced-design", false,
                QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE);
        assertFalse(resolve.validate(atYard));
        assertTrue(resolve.apply(atYard).shipConstructionOrders().isEmpty());
    }

    @Test
    void savedShipyardJourneyCanStartItsLocalApproachWithoutCommandLink() {
        var fleet = autonomousFleet().withLocation(FleetLocation.at(FleetLocation.Site.orbit("earth", 500)));
        var port = new StationModule("dock", "Docking port", StationModule.TYPE_DOCKING_PORT,
                1, 0, 0, 0, Map.of(), "", 0, true);
        var yard = new OrbitalStation("yard", "Yard", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 1, List.of(port), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var intent = new ShipyardTravelIntent("owner", fleet.id(), "sol", FleetLocation.Kind.DOCKED,
                "yard", fleet.ships().getFirst().id(), "advanced-design", false,
                ShipyardTravelIntent.RefitPolicy.BEST_AVAILABLE);
        var state = world(fleet, null).toBuilder().solarSystems(List.of()).orbitalStations(List.of(yard))
                .shipyardLedger(com.spaceconquest.engine.ship.ShipyardLedger.empty().travelIntent(fleet.id(), intent))
                .build();
        var approach = new com.spaceconquest.control.command.MoveFleetLocalCommand(fleet.id(),
                FleetLocation.Kind.DOCKED, "yard");

        assertFalse(com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, fleet));
        assertTrue(approach.validate(state));

        var ship = fleet.ships().getFirst();
        var independent = new IndependentShip(ship, fleet.currentSystemId(), fleet.coordinateX(), fleet.coordinateY(),
                fleet.location(), fleet.combatTargetSubsystem(), fleet.fuelPolicy());
        String proxyId = IndependentShip.FLEET_PROXY_PREFIX + ship.id();
        var independentIntent = new ShipyardTravelIntent("owner", proxyId, "sol", FleetLocation.Kind.DOCKED,
                "yard", ship.id(), "advanced-design", false, ShipyardTravelIntent.RefitPolicy.BEST_AVAILABLE);
        var independentState = state.toBuilder().fleets(List.of()).independentShips(List.of(independent))
                .shipyardLedger(com.spaceconquest.engine.ship.ShipyardLedger.empty()
                        .travelIntent(proxyId, independentIntent)).build();
        var independentApproach = new com.spaceconquest.control.command.MoveIndependentShipLocalCommand(
                "owner", ship.id(), FleetLocation.Kind.DOCKED, "yard", false, null);
        assertFalse(com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(independentState, ship.id()));
        assertTrue(independentApproach.validate(independentState));
    }

    @Test
    void losingTheLinkBlocksNewOrdersButExistingTravelKeepsAdvancing() {
        var parked = autonomousFleet();
        var linked = world(parked, station(true));
        var stance = new SetFleetStanceCommand(parked.id(), "AGGRESSIVE");
        assertTrue(stance.validate(linked));
        var accepted = stance.apply(linked);
        var moving = accepted.fleets().getFirst().withLocation(FleetLocation.at(FleetLocation.Site.orbit("earth", 500))
                .depart(FleetLocation.Site.deepSpace(), 2));
        var launched = accepted.withFleets(List.of(moving));

        var disconnected = launched.toBuilder().orbitalStations(List.of()).build();
        assertFalse(stance.validate(disconnected));
        var advanced = new FleetProcessor().processFleetMovements(disconnected.fleets(), List.of(), List.of())
                .getFirst();

        assertEquals(FleetLocation.Site.deepSpace(), advanced.location().destination());
        assertTrue(advanced.location().progress() > 0);
        assertEquals("AGGRESSIVE", advanced.fleetStance());
    }

    private GameState world(Fleet fleet, OrbitalStation station) {
        var earth = new Planet("earth", "Earth", "", 5.97e24, 9.81, 149_600_000,
                0, 12_742, "rock", "", false, 0, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30,
                1_392_700, "yellow", List.of(earth), List.of());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1000, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var builder = GameState.builder().solarSystems(List.of(system)).empires(List.of(owner))
                .shipDesigns(List.of(autonomousDesign())).fleets(List.of(fleet));
        if (station != null) builder.orbitalStations(List.of(station));
        return builder.build();
    }

    private ShipDesign autonomousDesign() {
        return new ShipDesign("autonomous", "Autonomous probe", "owner", ShipRole.EXPLORER,
                "steel", List.of("mod_uncrewed_control_module"), "steel", 0,
                1000, 0, 1000, 0, 1, 0, 0, false, false);
    }

    private Fleet autonomousFleet() {
        var ship = new ShipInstance("probe", "autonomous", "owner", 100, 0, 100, Map.of());
        return new Fleet("probe-fleet", "Probe", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.orbit("earth", 500)));
    }

    private OrbitalStation station(boolean inhabited) {
        var control = new StationModule("command", "Command core", StationModule.TYPE_CONTROL,
                1, 100, 1, 0, Map.of(), "bureaucrat", 1, true, 1, 0);
        var radio = SensorModuleCatalog.stationModule(SensorModuleCatalog.BASIC);
        var population = inhabited ? List.of(new Population("human", Map.of(20, 10L))) : List.<Population>of();
        return new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 12, List.of(control, radio), Map.of(),
                10, 2, 0, 0, 1000, 1000, "steel", 1, true, population);
    }
}
