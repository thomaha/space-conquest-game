package com.spaceconquest.engine.galaxy;

import com.spaceconquest.engine.ship.LocalSiteGeometry;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.macrostructure.*;
import com.spaceconquest.engine.ship.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandLinkCoverageTest {
    private static final double RADIO_RANGE_KM = 2_000_000;

    @Test void relaysExtendControlRangeAcrossFriendlyShips() {
        var station = node("manned-station", 0, true);
        var relay = node("relay-ship", 1_500_000_000.0, false);
        var receiver = node("autonomous-ship", 3_000_000_000.0, false);

        assertFalse(CommandLinkCoverage.connected(receiver, List.of(station, receiver)));
        assertTrue(CommandLinkCoverage.connected(receiver, List.of(station, relay, receiver)));
    }

    @Test void everyRelayHopMustFitBothEndpointsCommunicationRange() {
        var station = node("manned-station", 0, true);
        var firstRelay = node("first-relay", 1_500_000_000.0, false);
        var secondRelay = node("second-relay", 3_000_000_000.0, false);
        var receiver = node("autonomous-ship", 4_500_000_000.0, false);

        assertTrue(CommandLinkCoverage.connected(receiver,
                List.of(station, firstRelay, secondRelay, receiver)));
        assertFalse(CommandLinkCoverage.connected(receiver, List.of(station, secondRelay, receiver)));
    }

    @Test void diagnosisFindsDisabledRelayThatWouldRestoreThePath() {
        var station = node("manned-station", 0, true);
        var receiver = node("autonomous-ship", 3_000_000_000.0, false);
        var brokenRelay = node("broken-relay", 1_500_000_000.0, false);
        var activeNetwork = List.of(station, receiver);
        var disabled = new CommandLinkCoverage.DisabledRelay(brokenRelay,
                CommandLinkCoverage.FailureReason.UNPOWERED_RELAY, "Broken relay");

        assertFalse(CommandLinkCoverage.connected(receiver, activeNetwork));
        assertTrue(CommandLinkCoverage.firstConnectingRelayFailure(receiver, activeNetwork, List.of(disabled))
                == CommandLinkCoverage.FailureReason.UNPOWERED_RELAY);
        assertTrue(CommandLinkCoverage.diagnoseRelayPath(receiver, activeNetwork, List.of(disabled))
                .relays().contains("Broken relay"));

        var unrelated = node("unrelated-relay", 10_000_000_000.0, false);
        var unrelatedDisabled = new CommandLinkCoverage.DisabledRelay(unrelated,
                CommandLinkCoverage.FailureReason.DAMAGED_RELAY, "Unrelated relay");
        assertTrue(CommandLinkCoverage.firstConnectingRelayFailure(receiver, activeNetwork,
                List.of(unrelatedDisabled)) == CommandLinkCoverage.FailureReason.NO_PATH);

        var stationRelay = new CommandLinkCoverage.DisabledRelay(
                node("offline-station", 1_500_000_000.0, true),
                CommandLinkCoverage.FailureReason.STATION_RELAY_OFFLINE, "Offline station");
        assertTrue(CommandLinkCoverage.firstConnectingRelayFailure(receiver, activeNetwork, List.of(stationRelay))
                == CommandLinkCoverage.FailureReason.STATION_RELAY_OFFLINE);

        var first = new CommandLinkCoverage.DisabledRelay(node("first-broken", 1_500_000_000.0, false),
                CommandLinkCoverage.FailureReason.UNPOWERED_RELAY, "First relay");
        var second = new CommandLinkCoverage.DisabledRelay(node("second-broken", 3_000_000_000.0, false),
                CommandLinkCoverage.FailureReason.DAMAGED_RELAY, "Second relay");
        var distantReceiver = node("distant-ship", 4_500_000_000.0, false);
        assertTrue(CommandLinkCoverage.firstConnectingRelayFailure(distantReceiver,
                List.of(station, distantReceiver), List.of(first, second))
                == CommandLinkCoverage.FailureReason.MULTIPLE_RELAYS_OFFLINE);
        assertTrue(CommandLinkCoverage.diagnoseRelayPath(distantReceiver, List.of(station, distantReceiver),
                List.of(first, second)).relays().containsAll(List.of("First relay", "Second relay")));
    }

    @Test void damagedOrUnpoweredShipCannotServeAsARelay() {
        var design = new ShipDesign("relay-design", "Relay probe", "owner", ShipRole.EXPLORER,
                "steel", List.of("mod_uncrewed_control_module"), "steel", 0,
                1000, 0, 1000, 0, 1, 0, 0, false, false);
        var ship = new ShipInstance("relay", design.id(), "owner", 100, 0, 0, Map.of());
        var state = world().toBuilder().shipDesigns(List.of(design)).build();

        assertTrue(CommandLinkCoverage.shipRangeKm(state, ship) > 0);

        var damaged = ship.withModuleDamage(new ShipModuleDamage(Map.of(0, ShipModuleDamage.DURABILITY)));
        assertFalse(CommandLinkCoverage.shipRangeKm(state, damaged) > 0);

        var unpowered = ship.withPowerState(new ShipPowerState(Map.of(), "rp1", "uranium", 0,
                true, 1, 1, 0, 0, 0, 1, 0));
        assertFalse(CommandLinkCoverage.shipRangeKm(state, unpowered) > 0);
    }

    @Test void failedReceiverRadioReportsDamageAndPowerSeparately() {
        var design = design();
        var healthy = fleet();
        var state = world().toBuilder().shipDesigns(List.of(design)).fleets(List.of(healthy)).build();
        var damagedShip = healthy.ships().getFirst().withModuleDamage(
                new ShipModuleDamage(Map.of(0, ShipModuleDamage.DURABILITY)));
        var damagedFleet = healthy.withShips(List.of(damagedShip));
        var damagedState = state.toBuilder().fleets(List.of(damagedFleet)).build();
        assertTrue(CommandLinkCoverage.failureReason(damagedState, damagedFleet)
                == CommandLinkCoverage.FailureReason.RADIO_DAMAGED);

        var unpoweredShip = healthy.ships().getFirst().withPowerState(new ShipPowerState(Map.of(), "rp1",
                "uranium", 0, true, 1, 1, 0, 0, 0, 1, 0));
        var unpoweredFleet = healthy.withShips(List.of(unpoweredShip));
        var unpoweredState = state.toBuilder().fleets(List.of(unpoweredFleet)).build();
        assertTrue(CommandLinkCoverage.failureReason(unpoweredState, unpoweredFleet)
                == CommandLinkCoverage.FailureReason.RADIO_UNPOWERED);
    }

    @Test void onlyAnInhabitedOperationalStationCanOriginateACommandLink() {
        var target = fleet();
        var station = station(true);
        var state = world().toBuilder().shipDesigns(List.of(design())).fleets(List.of(target))
                .orbitalStations(List.of(station)).build();
        assertTrue(CommandLinkCoverage.canReceiveOrders(state, target));

        state = state.toBuilder().orbitalStations(List.of(station(false))).build();
        assertFalse(CommandLinkCoverage.canReceiveOrders(state, target));
        assertTrue(CommandLinkCoverage.failureReason(state, target)
                == CommandLinkCoverage.FailureReason.NO_INHABITED_COMMAND_ORIGIN);
    }

    @Test void automatedStationsAlsoRequireACommandLinkToReceiveNewOrders() {
        var source = station(true);
        var target = automatedStation();
        var state = world().toBuilder().orbitalStations(List.of(source, target)).build();
        assertTrue(CommandLinkCoverage.canReceiveStationOrders(state, target));

        state = state.toBuilder().orbitalStations(List.of(target)).build();
        assertFalse(CommandLinkCoverage.canReceiveStationOrders(state, target));
    }

    @Test void offlineStationRadioIsIdentifiedWhenItIsTheOnlyCommandOrigin() {
        var target = fleet();
        var offlineStation = station(true, false);
        var state = world().toBuilder().shipDesigns(List.of(design())).fleets(List.of(target))
                .orbitalStations(List.of(offlineStation)).build();

        assertTrue(CommandLinkCoverage.failureReason(state, target)
                == CommandLinkCoverage.FailureReason.STATION_RELAY_OFFLINE);
        assertTrue(CommandLinkCoverage.diagnoseFailure(state, target).relays().contains(offlineStation.name()));
    }

    private GameState world() {
        var planet = new Planet("earth", "Earth", "", 5.97e24, 9.81, 149_600_000,
                0, 12_742, "rock", "", false, 0, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30,
                1_392_700, "yellow", List.of(planet), List.of());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1000, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        return GameState.builder().solarSystems(List.of(system)).empires(List.of(owner)).build();
    }

    private ShipDesign design() {
        return new ShipDesign("auto", "Autonomous probe", "owner", ShipRole.EXPLORER,
                "steel", List.of("mod_uncrewed_control_module"), "steel", 0,
                1000, 0, 1000, 0, 1, 0, 0, false, false);
    }

    private Fleet fleet() {
        var ship = new ShipInstance("probe", "auto", "owner", 100, 0, 100,
                Map.of());
        return new Fleet("probe-fleet", "Probe", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.orbit("earth", 500)));
    }

    private OrbitalStation station(boolean staffed) {
        return station(staffed, true);
    }

    private OrbitalStation station(boolean staffed, boolean radioOnline) {
        var control = new StationModule("command", "Command core", StationModule.TYPE_CONTROL,
                1, 100, 1, 0, Map.of(), "bureaucrat", 1, true, 1, 0);
        var radio = SensorModuleCatalog.stationModule(SensorModuleCatalog.BASIC);
        if (!radioOnline) radio = new StationModule(radio.id(), radio.name(), radio.type(), radio.slotSize(),
                radio.dryMassKg(), radio.powerDrawKw(), radio.powerOutputKw(), radio.materialInputs(),
                radio.workforceProfessionId(), radio.requiredWorkers(), false, radio.paidWorkers(),
                radio.dailyWageCostsCredits(), radio.cargoCapacityKg(), radio.fuelStorageCapacityKg());
        var populations = staffed ? List.of(new Population("human", Map.of(20, 10L))) : List.<Population>of();
        return new OrbitalStation("station", "Manned station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 12, List.of(control, radio), Map.of(),
                10, 2, 0, 0, 1000, 1000, "steel", 1, true, populations);
    }

    private OrbitalStation automatedStation() {
        var module = ShipyardTechnology.stationModuleTemplate("automated_control_core").module();
        return new OrbitalStation("automated", "Automated station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 12, List.of(module), Map.of(),
                10, 2, 0, 0, 1000, 1000, "steel", 1, true, List.of());
    }

    private static CommandLinkCoverage.Node node(String id, double xMeters, boolean mannedStation) {
        return new CommandLinkCoverage.Node(id, new LocalSiteGeometry.Point(xMeters, 0, 0),
                RADIO_RANGE_KM, mannedStation);
    }
}
