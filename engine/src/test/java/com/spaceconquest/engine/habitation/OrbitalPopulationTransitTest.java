package com.spaceconquest.engine.habitation;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipRole;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalPopulationTransitTest {
    @Test
    void passengerArrivalSeedsWildFishOnNewlyInhabitedWetMoon() {
        Planet planet = new Planet("planet", "Planet", "", 1, 9.81, 0, 0, 10_000,
                "terrestrial", "none", false, 0, List.of(), List.of(
                new com.spaceconquest.engine.Moon("wet-moon", "Wet moon", "", 1, 1, 10, 1_000,
                        "oxygen-nitrogen", true, 0.2, List.of(), List.of())), List.of());
        SolarSystem system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1,
                "yellow", List.of(planet), List.of());
        ShipInstance ship = new ShipInstance("ship", "design", "emp", 100, 0, 0, Map.of(),
                2, "human", ShipInstance.MODE_CONSCIOUS, null, null);
        Fleet fleet = new Fleet("fleet", "Settler", "emp", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.surface("wet-moon")));
        var manifest = new PassengerManifest("ship", "planet", "wet-moon", "human", Map.of(25, 2L));
        GameState state = GameState.builder().solarSystems(List.of(system)).fleets(List.of(fleet))
                .passengerManifests(List.of(manifest)).build();

        GameState arrived = PassengerTransitProcessor.disembarkArrivals(state);

        assertEquals(2, arrived.solarSystems().getFirst().planets().getFirst().moons().getFirst()
                .populations().getFirst().totalCount());
        assertEquals(List.of("wet-moon"), arrived.wildResourceStocks().stream()
                .map(com.spaceconquest.engine.ecology.WildResourceStock::bodyId).toList());
    }

    @Test
    void bookedResidentsDisembarkIntoStationPopulationAndRespectHabitationCapacity() {
        Planet earth = new Planet("earth", "Earth", "", 1, 9.81, 0, 0, 1,
                "terrestrial", "breathable", true, 1, List.of(), List.of(),
                List.of(new Population("human", Map.of(25, 100L), Map.of(25, 100L))));
        SolarSystem system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1,
                "yellow", List.of(earth), List.of());
        StationModule habitation = new StationModule("hab", "Habitation", StationModule.TYPE_HABITATION,
                2, 4_000, 10, 0, Map.of(), "technician", 1, true)
                .withHabitationAtmosphereProfile("oxygen");
        StationModule lifeSupport = new StationModule("life", "Life support", StationModule.TYPE_LIFE_SUPPORT,
                2, 2_000, 5, 0, Map.of(), "technician", 1, true, 0, 0, 0, 0, 200)
                .withHabitationAtmosphereProfile("oxygen");
        StationModule docking = new StationModule("dock", "Docking port", StationModule.TYPE_DOCKING_PORT,
                1, 100, 0, 0, Map.of(), "", 0, true, 0, 0, 0, 0, 0);
        OrbitalStation station = new OrbitalStation("station", "Orbital home", "sol", "earth",
                "emp", OrbitalStation.OWNERSHIP_PUBLIC_STATE, 20, List.of(habitation, lifeSupport, docking),
                Map.of(), 0, 10, 0, 0, 100, 100, "steel", 1, true);
        Fleet fleet = new Fleet("fleet", "Passenger ship", "emp", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(new ShipInstance("ship", "design", "emp",
                100, 0, 0, Map.of("nitrogen_gas", 600.0, "oxygen_gas", 160.0))),
                FleetLocation.at(FleetLocation.Site.surface("earth")));
        Empire empire = new Empire("emp", "Empire", "human", "Individualist", 1_000,
                0.1, List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        ShipDesign passengerDesign = new ShipDesign("design", "Passenger ship", "emp",
                ShipRole.CARGO_TRANSPORT, "steel",
                java.util.stream.IntStream.range(0, 10)
                        .mapToObj(index -> List.of("mod_pressurized_accommodation",
                                "mod_ship_life_support_oxygen"))
                        .flatMap(List::stream).toList(),
                "steel", 0, 40_000, 20_000, 0, 0, 0, 0, 0, true, false);
        GameState state = GameState.builder().solarSystems(List.of(system)).empires(List.of(empire))
                .shipDesigns(List.of(passengerDesign))
                .orbitalStations(List.of(station)).fleets(List.of(fleet)).build();

        assertTrue(PassengerTransitProcessor.canBoard(state, "ship", "human", 40, "station"));
        GameState boarded = PassengerTransitProcessor.board(state, "ship", "human", 40,
                "station", ShipInstance.MODE_CONSCIOUS);
        assertEquals(60, boarded.solarSystems().getFirst().planets().getFirst()
                .populations().getFirst().totalCount());
        assertEquals(60, boarded.solarSystems().getFirst().planets().getFirst()
                .populations().getFirst().disabledCount());
        assertFalse(PassengerTransitProcessor.canBoard(boarded, "ship", "human", 161, "station"));

        Fleet docked = boarded.fleets().getFirst().withLocation(
                FleetLocation.at(FleetLocation.Site.docked("station")));
        Fleet berthOccupant = new Fleet("berth_occupant", "Berth occupant", "emp", "sol", "",
                0, 0, 0, false, "PASSIVE", List.of(new ShipInstance("occupying_ship", "design", "emp",
                100, 0, 0, Map.of())), FleetLocation.at(FleetLocation.Site.docked("station")));
        GameState queueTurnZero = boarded.withTurn(0).withFleets(List.of(docked, berthOccupant));
        assertFalse(com.spaceconquest.engine.ship.StationDockingCapacity.canDockAt(
                queueTurnZero, "station", docked));
        assertTrue(com.spaceconquest.engine.ship.StationDockingCapacity.hasAnyBerth(
                queueTurnZero, station, docked));
        assertTrue(com.spaceconquest.engine.ship.StationDockingCapacity.shipHasStationBerth(
                queueTurnZero, berthOccupant, "occupying_ship", "station"));
        GameState queueTurnOne = queueTurnZero.withTurn(1);
        assertTrue(com.spaceconquest.engine.ship.StationDockingCapacity.shipHasStationBerth(
                queueTurnOne, docked, "ship", "station"));
        var inaccessible = station.withCombatState(station.currentHullHealth(), station.currentShieldHealth(),
                station.storedCargoKg(), station.modules().stream().filter(module ->
                        !StationModule.TYPE_DOCKING_PORT.equalsIgnoreCase(module.type())).toList());
        var blockedArrival = PassengerTransitProcessor.disembarkArrivals(
                boarded.withOrbitalStations(List.of(inaccessible)).withFleets(List.of(docked)));
        assertEquals(40, blockedArrival.fleets().getFirst().ships().getFirst().passengerCount());
        var occupiedArrival = PassengerTransitProcessor.disembarkArrivals(
                queueTurnZero);
        assertEquals(40, occupiedArrival.fleets().getFirst().ships().getFirst().passengerCount());
        assertTrue(occupiedArrival.orbitalStations().getFirst().populations().isEmpty());
        var servicedArrival = PassengerTransitProcessor.disembarkArrivals(queueTurnOne);
        assertEquals(0, servicedArrival.fleets().getFirst().ships().getFirst().passengerCount());
        assertEquals(40, servicedArrival.orbitalStations().getFirst().populations().getFirst().totalCount());
        GameState arrived = PassengerTransitProcessor.disembarkArrivals(
                boarded.withFleets(List.of(docked)));
        assertEquals(40, arrived.orbitalStations().getFirst().populations().getFirst().totalCount());
        assertEquals(40, arrived.orbitalStations().getFirst().populations().getFirst().disabledCount());
        assertEquals(0, arrived.fleets().getFirst().ships().getFirst().passengerCount());
    }
}
