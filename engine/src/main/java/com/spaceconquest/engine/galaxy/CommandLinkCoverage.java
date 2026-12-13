package com.spaceconquest.engine.galaxy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.*;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;

/** Validates remote orders for autonomous fleets using application-defined radio range. */
public final class CommandLinkCoverage {
    private static final double METERS_PER_KILOMETER = 1000;

    public enum FailureReason { NO_PATH, NO_RADIO, RADIO_DAMAGED, RADIO_UNPOWERED, DAMAGED_RELAY,
        UNPOWERED_RELAY, STATION_RELAY_OFFLINE, MULTIPLE_RELAYS_OFFLINE,
        STATION_RADIO_UNAVAILABLE, STATION_RADIO_OFFLINE, STATION_CONTROL_OFFLINE,
        NO_INHABITED_COMMAND_ORIGIN }

    public record FailureDiagnostic(FailureReason reason, List<String> relays) {
        public FailureDiagnostic { relays = relays == null ? List.of() : List.copyOf(relays); }
    }

    record Node(String id, LocalSiteGeometry.Point position, double rangeKm, boolean mannedStation) { }
    record DisabledRelay(Node node, FailureReason reason, String label) { }
    private record RelayPath(Node node, List<DisabledRelay> disabledRelays) { }

    private CommandLinkCoverage() { }

    /** Crewed designs can accept local orders; autonomous fleets require a live relay path. */
    public static boolean canReceiveOrders(GameState state, Fleet target) {
        if (state == null || target == null) return false;
        if (!requiresRemoteCommandLink(state, target)) return true;
        if (berthedAtStaffedStation(state, target)) return true;
        if (target.isInWarp() || target.hasInterstellarOrder() || target.targetSystemId() != null
                && !target.targetSystemId().isBlank()) return false;
        String system = target.currentSystemId();
        String homeEmpire = SensorSharing.homeEmpire(state, target.ownerEntityId());
        if (system == null || system.isBlank() || homeEmpire.isBlank()) return false;
        Node receiver = fleetNode(state, target);
        if (receiver == null) return false;
        var network = nodes(state, system, homeEmpire);
        return connected(receiver, network);
    }

    private static boolean berthedAtStaffedStation(GameState state, Fleet fleet) {
        if (fleet.location() == null || fleet.location().inTransit()
                || fleet.location().current().kind() != FleetLocation.Kind.DOCKED) return false;
        String stationId = fleet.location().current().entityId();
        return state.orbitalStations().stream().filter(station -> station.id().equals(stationId))
                .anyMatch(station -> sameEmpire(state, fleet.ownerEntityId(), station.ownerEntityId())
                        && station.isOperational() && station.residentCount() > 0
                        && station.modules().stream().anyMatch(module -> module.isOnline()
                        && StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type())
                        && module.requiredWorkers() > 0));
    }

    /** Identifies receiver-side failures and the impaired relays on a route that would restore connectivity. */
    public static FailureReason failureReason(GameState state, Fleet target) {
        var diagnostic = diagnoseFailure(state, target);
        return diagnostic == null ? null : diagnostic.reason();
    }

    public static FailureDiagnostic diagnoseFailure(GameState state, Fleet target) {
        if (state == null || target == null) return new FailureDiagnostic(FailureReason.NO_PATH, List.of());
        if (canReceiveOrders(state, target)) return null;
        boolean hasRadio = false;
        boolean damagedRadio = false;
        boolean unpoweredRadio = false;
        for (ShipInstance ship : target.ships()) {
            ShipDesign design = design(state, ship.designId());
            if (design == null) continue;
            for (int mount = 0; mount < design.equippedModuleIds().size(); mount++) {
                ShipModule module = ShipApplicationProduction.technologyModule(design.equippedModuleIds().get(mount));
                if (module == null || module.operationalStats().getOrDefault("communicationsRangeKm", 0.0) <= 0) continue;
                hasRadio = true;
                if (ship.moduleDamage().condition(mount) <= 0) damagedRadio = true;
                else if (ship.powerState() != null && ship.powerState().lastUnmetEssentialKwh() > 1e-6)
                    unpoweredRadio = true;
                else if (SensorModuleCatalog.module(module.id()) != null
                        && !ShipServicePower.funded(ship, ShipServicePower.SENSORS)) unpoweredRadio = true;
            }
        }
        double activeRange = target.ships().stream().mapToDouble(ship -> shipRangeKm(state, ship)).max().orElse(0);
        if (activeRange > 0) return disabledRelayDiagnostic(state, target);
        if (!hasRadio) return new FailureDiagnostic(FailureReason.NO_RADIO, List.of());
        if (unpoweredRadio) return new FailureDiagnostic(FailureReason.RADIO_UNPOWERED, List.of());
        if (damagedRadio) return new FailureDiagnostic(FailureReason.RADIO_DAMAGED, List.of());
        return disabledRelayDiagnostic(state, target);
    }

    public static boolean shipCanReceiveOrders(GameState state, String shipId) {
        if (state == null || shipId == null) return false;
        Fleet fleet = state.fleets().stream().filter(item -> shipId.equals(item.id()) || item.ships().stream()
                .anyMatch(ship -> shipId.equals(ship.id()))).findFirst().orElse(null);
        if (fleet != null) return canReceiveOrders(state, fleet);
        return state.independentShips().stream().filter(ship -> shipId.equals(ship.id()))
                .map(IndependentShip::asFleetProxy).anyMatch(proxy -> canReceiveOrders(state, proxy));
    }

    /** Uncrewed orbital stations need their own live communications path to accept new work. */
    public static boolean canReceiveStationOrders(GameState state, OrbitalStation target) {
        if (state == null || target == null) return false;
        boolean automatedInstalled = target.modules().stream().anyMatch(module ->
                StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type()) && module.requiredWorkers() == 0);
        boolean automatedOnline = target.modules().stream().anyMatch(module -> module.isOnline()
                && StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type()) && module.requiredWorkers() == 0);
        boolean staffedOnline = target.modules().stream().anyMatch(module -> module.isOnline()
                && StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type()) && module.requiredWorkers() > 0);
        if (target.residentCount() > 0 && staffedOnline) return true;
        if (!automatedInstalled) return true;
        if (!automatedOnline) return false;
        String homeEmpire = SensorSharing.homeEmpire(state, target.ownerEntityId());
        if (homeEmpire.isBlank()) return false;
        Node receiver = stationNode(state, target);
        return receiver != null && connected(receiver, nodes(state, target.systemId(), homeEmpire));
    }

    public static boolean requiresRemoteCommandLink(GameState state, Fleet fleet) {
        if (state == null || fleet == null) return false;
        boolean controlled = false;
        boolean staffedCrew = false;
        for (ShipInstance ship : fleet.ships()) {
            ShipDesign design = design(state, ship.designId());
            if (design == null) continue;
            for (String id : design.equippedModuleIds()) {
                ShipModule module = ShipApplicationProduction.technologyModule(id);
                if (module == null) continue;
                controlled |= module.operationalStats().getOrDefault("controlModule", 0.0) > 0;
                staffedCrew |= module.operationalStats().getOrDefault("crewInterface", 0.0) > 0
                        && ship.passengerCount() > 0;
            }
        }
        return controlled && !staffedCrew;
    }

    private static List<Node> nodes(GameState state, String system, String homeEmpire) {
        var result = new ArrayList<Node>();
        state.fleets().stream().filter(fleet -> fleet.currentSystemId().equals(system)
                        && sameEmpire(state, homeEmpire, fleet.ownerEntityId()))
                .map(fleet -> fleetNode(state, fleet)).filter(java.util.Objects::nonNull).forEach(result::add);
        state.independentShips().stream().filter(ship -> ship.systemId().equals(system)
                        && sameEmpire(state, homeEmpire, ship.ownerEntityId()))
                .map(IndependentShip::asFleetProxy).map(fleet -> fleetNode(state, fleet))
                .filter(java.util.Objects::nonNull).forEach(result::add);
        state.orbitalStations().stream().filter(station -> system.equals(station.systemId())
                        && sameEmpire(state, homeEmpire, station.ownerEntityId()))
                .map(station -> stationNode(state, station)).filter(java.util.Objects::nonNull).forEach(result::add);
        return List.copyOf(result);
    }

    private static FailureDiagnostic disabledRelayDiagnostic(GameState state, Fleet target) {
        String system = target.currentSystemId();
        String homeEmpire = SensorSharing.homeEmpire(state, target.ownerEntityId());
        Node receiver = fleetNode(state, target);
        if (receiver == null || system == null || homeEmpire.isBlank())
            return new FailureDiagnostic(FailureReason.NO_PATH, List.of());
        var active = nodes(state, system, homeEmpire);
        var diagnostic = diagnoseRelayPath(receiver, active,
                disabledRelayCandidates(state, system, homeEmpire, target.id(), null));
        return missingOriginExplanation(active, diagnostic);
    }

    public static FailureDiagnostic diagnoseFailure(GameState state, OrbitalStation target) {
        if (state == null || target == null) return new FailureDiagnostic(FailureReason.NO_PATH, List.of());
        if (canReceiveStationOrders(state, target)) return null;
        boolean automatedInstalled = target.modules().stream().anyMatch(module ->
                StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type()) && module.requiredWorkers() == 0);
        boolean automatedOnline = target.modules().stream().anyMatch(module -> module.isOnline()
                && StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type()) && module.requiredWorkers() == 0);
        if (automatedInstalled && !automatedOnline)
            return new FailureDiagnostic(FailureReason.STATION_CONTROL_OFFLINE, List.of());
        Node receiver = stationNode(state, target);
        if (receiver == null) {
            if (stationNominalRangeKm(target) <= 0)
                return new FailureDiagnostic(FailureReason.STATION_RADIO_UNAVAILABLE, List.of());
            if (stationHasOfflineRadio(target))
                return new FailureDiagnostic(FailureReason.STATION_RADIO_OFFLINE, List.of());
            return new FailureDiagnostic(FailureReason.NO_PATH, List.of());
        }
        String homeEmpire = SensorSharing.homeEmpire(state, target.ownerEntityId());
        if (homeEmpire.isBlank()) return new FailureDiagnostic(FailureReason.NO_PATH, List.of());
        var active = nodes(state, target.systemId(), homeEmpire);
        var diagnostic = diagnoseRelayPath(receiver, active,
                disabledRelayCandidates(state, target.systemId(), homeEmpire, null, target.id()));
        return missingOriginExplanation(active, diagnostic);
    }

    private static FailureDiagnostic missingOriginExplanation(List<Node> active, FailureDiagnostic diagnostic) {
        return diagnostic.reason() == FailureReason.NO_PATH
                && active.stream().noneMatch(Node::mannedStation)
                ? new FailureDiagnostic(FailureReason.NO_INHABITED_COMMAND_ORIGIN, List.of()) : diagnostic;
    }

    static FailureReason firstConnectingRelayFailure(Node receiver, List<Node> active,
                                                       List<DisabledRelay> candidates) {
        return diagnoseRelayPath(receiver, active, candidates).reason();
    }

    static FailureDiagnostic diagnoseRelayPath(Node receiver, List<Node> active, List<DisabledRelay> candidates) {
        var candidateById = candidates.stream().collect(java.util.stream.Collectors.toMap(
                relay -> relay.node().id(), relay -> relay));
        var allNodes = new ArrayList<>(active);
        candidates.stream().map(DisabledRelay::node).forEach(allNodes::add);
        var queue = new PriorityQueue<RelayPath>(java.util.Comparator
                .comparingInt(path -> path.disabledRelays().size()));
        var bestCost = new java.util.HashMap<String, Integer>();
        active.stream().filter(Node::mannedStation).forEach(source -> {
            queue.add(new RelayPath(source, List.of()));
            bestCost.put(source.id(), 0);
        });
        candidates.stream().filter(relay -> relay.node().mannedStation()).forEach(relay -> {
            queue.add(new RelayPath(relay.node(), List.of(relay)));
            bestCost.put(relay.node().id(), 1);
        });
        while (!queue.isEmpty()) {
            RelayPath path = queue.remove();
            if (path.disabledRelays().size() > bestCost.getOrDefault(path.node().id(), Integer.MAX_VALUE)) continue;
            if (path.node().id().equals(receiver.id())) return relayDiagnostic(path.disabledRelays());
            for (Node next : allNodes) {
                if (path.node().id().equals(next.id()) || !linked(path.node(), next)) continue;
                var disabled = candidateById.get(next.id());
                var nextRelays = disabled == null ? path.disabledRelays() : append(path.disabledRelays(), disabled);
                int cost = nextRelays.size();
                if (cost >= bestCost.getOrDefault(next.id(), Integer.MAX_VALUE)) continue;
                bestCost.put(next.id(), cost);
                queue.add(new RelayPath(next, nextRelays));
            }
        }
        return new FailureDiagnostic(FailureReason.NO_PATH, List.of());
    }

    private static List<DisabledRelay> append(List<DisabledRelay> relays, DisabledRelay relay) {
        var result = new ArrayList<>(relays);
        result.add(relay);
        return List.copyOf(result);
    }

    private static FailureDiagnostic relayDiagnostic(List<DisabledRelay> relays) {
        if (relays.isEmpty()) return new FailureDiagnostic(FailureReason.NO_PATH, List.of());
        FailureReason reason = relays.size() == 1 ? relays.getFirst().reason() : FailureReason.MULTIPLE_RELAYS_OFFLINE;
        return new FailureDiagnostic(reason, relays.stream().map(DisabledRelay::label).toList());
    }

    private static List<DisabledRelay> disabledRelayCandidates(GameState state, String system, String homeEmpire,
                                                                String targetId, String targetStationId) {
        var result = new ArrayList<DisabledRelay>();
        state.fleets().stream().filter(fleet -> !fleet.id().equals(targetId)
                        && fleet.currentSystemId().equals(system)
                        && sameEmpire(state, homeEmpire, fleet.ownerEntityId()))
                .map(fleet -> disabledFleetRelay(state, fleet)).filter(java.util.Objects::nonNull).forEach(result::add);
        state.independentShips().stream().filter(ship -> sameEmpire(state, homeEmpire, ship.ownerEntityId())
                        && ship.systemId().equals(system))
                .map(IndependentShip::asFleetProxy).filter(fleet -> !fleet.id().equals(targetId))
                .map(fleet -> disabledFleetRelay(state, fleet)).filter(java.util.Objects::nonNull).forEach(result::add);
        state.orbitalStations().stream().filter(station -> !station.id().equals(targetStationId)
                        && system.equals(station.systemId())
                        && sameEmpire(state, homeEmpire, station.ownerEntityId()))
                .map(station -> disabledStationRelay(state, station)).filter(java.util.Objects::nonNull).forEach(result::add);
        return result;
    }

    private static DisabledRelay disabledStationRelay(GameState state, OrbitalStation station) {
        if (stationNode(state, station) != null) return null;
        double nominalRange = stationNominalRangeKm(station);
        if (nominalRange <= 0 || !stationHasOfflineRadio(station)) return null;
        boolean manned = station.isOperational() && station.residentCount() > 0
                && station.modules().stream().anyMatch(module -> module.isOnline()
                && StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type()) && module.requiredWorkers() > 0);
        var location = FleetLocation.at(FleetLocation.Site.docked(station.id()));
        Node node = node(station.id(), SensorPosition.at(state, station.systemId(), location), nominalRange, manned);
        return node == null ? null : new DisabledRelay(node, FailureReason.STATION_RELAY_OFFLINE, station.name());
    }

    private static double stationNominalRangeKm(OrbitalStation station) {
        double range = 0;
        for (StationModule installed : station.modules()) {
            var sensor = SensorModuleCatalog.module(installed.type());
            if (sensor != null) range = Math.max(range,
                    sensor.operationalStats().getOrDefault("communicationsRangeKm", 0.0));
            range = Math.max(range, ShipyardTechnology.allStationModuleTemplates().values().stream()
                    .filter(template -> template.module().name().equals(installed.name()))
                    .mapToDouble(ShipyardTechnology.StationModuleTemplate::communicationsRangeKm).max().orElse(0));
        }
        return range;
    }

    private static boolean stationHasOfflineRadio(OrbitalStation station) {
        for (StationModule installed : station.modules()) {
            var sensor = SensorModuleCatalog.module(installed.type());
            boolean sensorRadio = sensor != null
                    && sensor.operationalStats().getOrDefault("communicationsRangeKm", 0.0) > 0;
            boolean templateRadio = ShipyardTechnology.allStationModuleTemplates().values().stream()
                    .anyMatch(template -> template.module().name().equals(installed.name())
                            && template.communicationsRangeKm() > 0);
            if (!installed.isOnline() && (sensorRadio || templateRadio)) return true;
        }
        return false;
    }

    private static DisabledRelay disabledFleetRelay(GameState state, Fleet fleet) {
        if (fleet.isInWarp() || fleet.hasInterstellarOrder() || fleet.targetSystemId() != null
                && !fleet.targetSystemId().isBlank() || fleet.ships().isEmpty()) return null;
        double nominalRange = 0;
        FailureReason cause = null;
        for (ShipInstance ship : fleet.ships()) {
            ShipDesign design = design(state, ship.designId());
            if (design == null) continue;
            for (int mount = 0; mount < design.equippedModuleIds().size(); mount++) {
                ShipModule module = ShipApplicationProduction.technologyModule(design.equippedModuleIds().get(mount));
                double range = module == null ? 0 : module.operationalStats().getOrDefault("communicationsRangeKm", 0.0);
                if (range <= 0) continue;
                nominalRange = Math.max(nominalRange, range);
                if (ship.moduleDamage().condition(mount) <= 0) cause = FailureReason.DAMAGED_RELAY;
                else if (unpowered(ship, module)) cause = FailureReason.UNPOWERED_RELAY;
            }
        }
        if (nominalRange <= 0 || fleetNode(state, fleet) != null) return null;
        var position = SensorPosition.at(state, fleet.currentSystemId(), fleet.location());
        Node node = node(fleet.id(), position, nominalRange, false);
        return node == null || cause == null ? null : new DisabledRelay(node, cause, fleet.name());
    }

    private static boolean unpowered(ShipInstance ship, ShipModule module) {
        return ship.powerState() != null && ship.powerState().lastUnmetEssentialKwh() > 1e-6
                || SensorModuleCatalog.module(module.id()) != null
                && !ShipServicePower.funded(ship, ShipServicePower.SENSORS);
    }

    private static Node fleetNode(GameState state, Fleet fleet) {
        if (fleet.ships().isEmpty() || fleet.isInWarp() || fleet.hasInterstellarOrder()
                || fleet.targetSystemId() != null && !fleet.targetSystemId().isBlank()) return null;
        LocalSiteGeometry.Point position = SensorPosition.at(state, fleet.currentSystemId(), fleet.location());
        double rangeKm = fleet.ships().stream().mapToDouble(ship -> shipRangeKm(state, ship)).max().orElse(0);
        return node(fleet.id(), position, rangeKm, false);
    }

    static double shipRangeKm(GameState state, ShipInstance ship) {
        if (ship.currentHullHealth() <= 0) return 0;
        if (ship.powerState() != null && ship.powerState().lastUnmetEssentialKwh() > 1e-6) return 0;
        ShipDesign design = design(state, ship.designId());
        if (design == null) return 0;
        double range = 0;
        for (int mount = 0; mount < design.equippedModuleIds().size(); mount++) {
            ShipModule module = ShipApplicationProduction.technologyModule(design.equippedModuleIds().get(mount));
            if (module == null) continue;
            double moduleRange = module.operationalStats().getOrDefault("communicationsRangeKm", 0.0);
            if (moduleRange <= 0 || ship.moduleDamage().condition(mount) <= 0) continue;
            if (SensorModuleCatalog.module(module.id()) != null
                    && !ShipServicePower.funded(ship, ShipServicePower.SENSORS)) continue;
            range = Math.max(range, moduleRange * ship.moduleDamage().condition(mount));
        }
        return range;
    }

    private static Node stationNode(GameState state, OrbitalStation station) {
        boolean manned = station.isOperational() && station.residentCount() > 0
                && station.modules().stream().anyMatch(module -> module.isOnline()
                && StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type()) && module.requiredWorkers() > 0);
        double rangeKm = station.modules().stream().filter(StationModule::isOnline)
                .map(module -> SensorModuleCatalog.module(module.type())).filter(java.util.Objects::nonNull)
                .mapToDouble(module -> module.operationalStats().getOrDefault("communicationsRangeKm", 0.0))
                .max().orElse(0);
        double controllerRangeKm = com.spaceconquest.engine.ship.ShipyardTechnology.allStationModuleTemplates()
                .values().stream().filter(template -> station.modules().stream().anyMatch(installed ->
                        installed.isOnline() && template.module().name().equals(installed.name())))
                .mapToDouble(com.spaceconquest.engine.ship.ShipyardTechnology.StationModuleTemplate::communicationsRangeKm)
                .max().orElse(0);
        rangeKm = Math.max(rangeKm, controllerRangeKm);
        var position = SensorPosition.at(state, station.systemId(), FleetLocation.at(FleetLocation.Site.docked(station.id())));
        return node(station.id(), position, rangeKm, manned);
    }

    private static Node node(String id, LocalSiteGeometry.Point position, double rangeKm, boolean mannedStation) {
        if (position == null || !Double.isFinite(rangeKm) || rangeKm <= 0) return null;
        return new Node(id, position, rangeKm, mannedStation);
    }

    static boolean connected(Node receiver, List<Node> network) {
        var queue = new ArrayDeque<Node>();
        Set<String> visited = new HashSet<>();
        network.stream().filter(Node::mannedStation).forEach(node -> {
            queue.add(node);
            visited.add(node.id());
        });
        while (!queue.isEmpty()) {
            Node current = queue.removeFirst();
            if (current.id().equals(receiver.id()) || linked(current, receiver)) return true;
            for (Node candidate : network) {
                if (!visited.contains(candidate.id()) && linked(current, candidate)) {
                    if (candidate.id().equals(receiver.id())) return true;
                    visited.add(candidate.id());
                    queue.addLast(candidate);
                }
            }
        }
        return false;
    }

    private static boolean linked(Node first, Node second) {
        double limitMeters = Math.min(first.rangeKm(), second.rangeKm()) * METERS_PER_KILOMETER;
        double dx = first.position().xMeters() - second.position().xMeters();
        double dy = first.position().yMeters() - second.position().yMeters();
        double dz = first.position().zMeters() - second.position().zMeters();
        return dx * dx + dy * dy + dz * dz <= limitMeters * limitMeters;
    }

    private static boolean sameEmpire(GameState state, String homeEmpire, String owner) {
        return homeEmpire.equals(SensorSharing.homeEmpire(state, owner));
    }

    private static ShipDesign design(GameState state, String id) {
        return state.shipDesigns().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }
}
