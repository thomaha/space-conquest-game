package com.spaceconquest.control;

import com.spaceconquest.control.command.SetFleetStanceCommand;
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
