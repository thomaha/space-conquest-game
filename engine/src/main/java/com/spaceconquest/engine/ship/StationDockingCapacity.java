package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Enforces station berth capacity and the services available at each assigned berth. */
public final class StationDockingCapacity {
    public enum BerthKind { DOCKING_PORT, HANGAR }
    public record BerthAssignment(BerthKind kind, String moduleId) {}
    private record Occupant(String shipId, int hullSlots) {}
    private record HangarCapacity(String moduleId, int remainingSlots) {}
    private record SearchKey(int shipIndex, List<HangarCapacity> hangars, int portsRemaining) {}

    private StationDockingCapacity() {}

    public static boolean hasDockingService(OrbitalStation station) {
        return station != null && station.isOperational() && station.currentHullHealth() > 0
                && station.modules().stream().anyMatch(StationDockingCapacity::providesDockingService);
    }

    public static boolean hasHangarService(OrbitalStation station) {
        return hasDockingService(station) && station.modules().stream().anyMatch(StationDockingCapacity::isHangar);
    }

    public static boolean fleetAtAccessibleStation(GameState state, Fleet fleet, String stationOrBodyId) {
        if (state == null || fleet == null || fleet.ships().isEmpty() || stationOrBodyId == null) return false;
        return state.orbitalStations().stream().filter(StationDockingCapacity::hasDockingService)
                .filter(station -> station.id().equals(stationOrBodyId)
                        || stationOrBodyId.equals(station.planetOrbitId()))
                .anyMatch(station -> fleetHasStationBerths(state, fleet, station.id()));
    }

    public static boolean fleetHasStationBerths(GameState state, Fleet fleet, String stationId) {
        return state != null && fleet != null && !fleet.ships().isEmpty()
                && fleet.ships().stream().allMatch(ship -> shipHasStationBerth(state, fleet, ship.id(), stationId));
    }

    public static boolean shipAtHangarStation(GameState state, String stationId, String shipId) {
        var assignment = berthAssignment(state, stationId, shipId);
        return assignment != null && assignment.kind() == BerthKind.HANGAR;
    }

    public static boolean shipHasStationBerth(GameState state, Fleet fleet, String shipId,
                                               String stationOrBodyId) {
        if (state == null || fleet == null || shipId == null || stationOrBodyId == null) return false;
        return state.orbitalStations().stream().filter(StationDockingCapacity::hasDockingService)
                .filter(station -> station.id().equals(stationOrBodyId)
                        || stationOrBodyId.equals(station.planetOrbitId()))
                .filter(station -> station.systemId().equals(fleet.currentSystemId())
                        && fleet.location().stationaryAt(FleetLocation.Site.docked(station.id())))
                .anyMatch(station -> berthAssignment(state, station.id(), shipId) != null);
    }

    public static BerthAssignment berthAssignment(GameState state, String stationId, String shipId) {
        if (state == null || stationId == null || shipId == null) return null;
        var station = state.orbitalStations().stream().filter(item -> item.id().equals(stationId))
                .findFirst().orElse(null);
        if (!hasDockingService(station)) return null;
        var assignments = assignBerths(station, occupants(state, stationId, null, false), state.turn());
        return assignments.get(shipId);
    }

    public static boolean hasBerth(GameState state, OrbitalStation station, Fleet arrivingFleet) {
        if (state == null || station == null || arrivingFleet == null || !hasDockingService(station)) return false;
        var occupants = occupants(state, station.id(), arrivingFleet, true);
        return assignBerths(station, occupants, state.turn()).size() == occupants.size();
    }

    public static boolean hasAnyBerth(GameState state, OrbitalStation station, Fleet arrivingFleet) {
        if (state == null || station == null || arrivingFleet == null || !hasDockingService(station)) return false;
        return !assignBerths(station, occupants(state, station.id(), arrivingFleet, true), state.turn()).isEmpty();
    }

    private static List<Occupant> occupants(GameState state, String stationId, Fleet arrivingFleet,
                                             boolean includeArrivals) {
        var site = FleetLocation.Site.docked(stationId);
        var result = new HashMap<String, Occupant>();
        state.fleets().stream().filter(fleet -> !fleet.id().startsWith(IndependentShip.FLEET_PROXY_PREFIX))
                .filter(fleet -> arrivingFleet == null || !fleet.id().equals(arrivingFleet.id()))
                .filter(fleet -> occupies(fleet.location(), site, includeArrivals))
                .forEach(fleet -> addShips(result, state, fleet.ships()));
        for (var independent : state.independentShips()) {
            if (arrivingFleet != null && arrivingFleet.ships().stream()
                    .anyMatch(ship -> ship.id().equals(independent.id()))) continue;
            Fleet proxy = state.fleets().stream().filter(fleet -> fleet.id().equals(
                    IndependentShip.FLEET_PROXY_PREFIX + independent.id())).findFirst().orElse(null);
            FleetLocation location = proxy == null ? independent.location() : proxy.location();
            if (!occupies(location, site, includeArrivals)) continue;
            ShipInstance ship = proxy == null ? independent.ship() : proxy.ships().getFirst();
            addShip(result, state, ship);
        }
        if (arrivingFleet != null) addShips(result, state, arrivingFleet.ships());
        return result.values().stream().sorted(Comparator.comparingInt(Occupant::hullSlots).reversed()
                .thenComparing(Occupant::shipId)).toList();
    }

    private static void addShips(Map<String, Occupant> target, GameState state, List<ShipInstance> ships) {
        ships.forEach(ship -> addShip(target, state, ship));
    }

    private static void addShip(Map<String, Occupant> target, GameState state, ShipInstance ship) {
        target.putIfAbsent(ship.id(), new Occupant(ship.id(), shipFitSlots(state, ship)));
    }

    private static Map<String, BerthAssignment> assignBerths(OrbitalStation station, List<Occupant> ships,
                                                              long turn) {
        var hangars = station.modules().stream().filter(StationDockingCapacity::isHangar)
                .map(module -> new HangarCapacity(module.id(), module.shipBerthCapacitySlots()))
                .sorted(Comparator.comparingInt(HangarCapacity::remainingSlots).reversed()
                        .thenComparing(HangarCapacity::moduleId)).toList();
        int ports = (int) station.modules().stream().filter(module -> module.isOnline()
                && StationModule.TYPE_DOCKING_PORT.equalsIgnoreCase(module.type())).count();
        var assignments = new HashMap<String, BerthAssignment>();
        var failed = new HashSet<SearchKey>();
        if (assign(0, ships, hangars, ports, assignments, failed)) return Map.copyOf(assignments);
        int offset = ships.isEmpty() ? 0 : Math.floorMod(turn, ships.size());
        var rotatingQueue = new ArrayList<Occupant>(ships.size());
        rotatingQueue.addAll(ships.subList(offset, ships.size()));
        rotatingQueue.addAll(ships.subList(0, offset));
        return bestPartialAssignment(0, rotatingQueue, hangars, ports, new HashMap<>());
    }

    private static Map<String, BerthAssignment> bestPartialAssignment(int index, List<Occupant> ships,
            List<HangarCapacity> hangars, int portsRemaining,
            Map<SearchKey, Map<String, BerthAssignment>> cache) {
        if (index >= ships.size()) return Map.of();
        var key = new SearchKey(index, hangars, portsRemaining);
        if (cache.containsKey(key)) return cache.get(key);
        Occupant ship = ships.get(index);
        Map<String, BerthAssignment> best = Map.of();
        int priorCapacity = -1;
        for (int hangarIndex = 0; hangarIndex < hangars.size(); hangarIndex++) {
            HangarCapacity hangar = hangars.get(hangarIndex);
            if (hangar.remainingSlots() < ship.hullSlots() || hangar.remainingSlots() == priorCapacity) continue;
            priorCapacity = hangar.remainingSlots();
            var remaining = new ArrayList<>(hangars);
            remaining.set(hangarIndex, new HangarCapacity(hangar.moduleId(),
                    hangar.remainingSlots() - ship.hullSlots()));
            remaining.sort(Comparator.comparingInt(HangarCapacity::remainingSlots).reversed()
                    .thenComparing(HangarCapacity::moduleId));
            best = preferAssignedShip(best, ship, new BerthAssignment(BerthKind.HANGAR, hangar.moduleId()),
                    bestPartialAssignment(index + 1, ships, remaining, portsRemaining, cache));
        }
        if (portsRemaining > 0)
            best = preferAssignedShip(best, ship, new BerthAssignment(BerthKind.DOCKING_PORT, ""),
                    bestPartialAssignment(index + 1, ships, hangars, portsRemaining - 1, cache));
        var skipped = bestPartialAssignment(index + 1, ships, hangars, portsRemaining, cache);
        if (skipped.size() > best.size()) best = skipped;
        cache.put(key, best);
        return best;
    }

    private static Map<String, BerthAssignment> preferAssignedShip(Map<String, BerthAssignment> current,
            Occupant ship, BerthAssignment berth, Map<String, BerthAssignment> remainder) {
        if (remainder.size() + 1 <= current.size()) return current;
        var assigned = new HashMap<>(remainder);
        assigned.put(ship.shipId(), berth);
        return Map.copyOf(assigned);
    }

    private static boolean assign(int index, List<Occupant> ships, List<HangarCapacity> hangars,
                                  int portsRemaining, Map<String, BerthAssignment> assignments,
                                  Set<SearchKey> failed) {
        if (index >= ships.size()) return true;
        SearchKey key = new SearchKey(index, hangars, portsRemaining);
        if (failed.contains(key)) return false;
        Occupant ship = ships.get(index);
        int priorCapacity = -1;
        for (int indexInHangars = 0; indexInHangars < hangars.size(); indexInHangars++) {
            HangarCapacity hangar = hangars.get(indexInHangars);
            if (hangar.remainingSlots() < ship.hullSlots() || hangar.remainingSlots() == priorCapacity) continue;
            priorCapacity = hangar.remainingSlots();
            var remaining = new ArrayList<>(hangars);
            remaining.set(indexInHangars, new HangarCapacity(hangar.moduleId(),
                    hangar.remainingSlots() - ship.hullSlots()));
            remaining.sort(Comparator.comparingInt(HangarCapacity::remainingSlots).reversed()
                    .thenComparing(HangarCapacity::moduleId));
            assignments.put(ship.shipId(), new BerthAssignment(BerthKind.HANGAR, hangar.moduleId()));
            if (assign(index + 1, ships, remaining, portsRemaining, assignments, failed)) return true;
            assignments.remove(ship.shipId());
        }
        if (portsRemaining > 0) {
            assignments.put(ship.shipId(), new BerthAssignment(BerthKind.DOCKING_PORT, ""));
            if (assign(index + 1, ships, hangars, portsRemaining - 1, assignments, failed)) return true;
            assignments.remove(ship.shipId());
        }
        failed.add(key);
        return false;
    }

    public static int shipFitSlots(GameState state, ShipInstance ship) {
        var design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
        if (design == null) return Integer.MAX_VALUE;
        if (design.hullFrame() != null) return design.hullFrame().totalSlots();
        return Math.max(1, design.equippedModuleIds().size());
    }

    public static boolean canDockAt(GameState state, String stationId, Fleet arrivingFleet) {
        if (state == null || stationId == null || arrivingFleet == null) return false;
        var station = state.orbitalStations().stream().filter(item -> item.id().equals(stationId)
                && item.systemId().equals(arrivingFleet.currentSystemId())).findFirst().orElse(null);
        return hasBerth(state, station, arrivingFleet);
    }

    private static boolean occupies(FleetLocation location, FleetLocation.Site station, boolean includeArrivals) {
        if (location.stationaryAt(station)) return true;
        return includeArrivals && station.equals(location.destination());
    }

    private static boolean providesDockingService(StationModule module) {
        return module.isOnline()
                && (StationModule.TYPE_DOCKING_PORT.equalsIgnoreCase(module.type()) || isHangar(module));
    }

    private static boolean isHangar(StationModule module) {
        return module.isOnline() && (StationModule.TYPE_CIVILIAN_HANGAR.equalsIgnoreCase(module.type())
                || StationModule.TYPE_MILITARY_HANGAR.equalsIgnoreCase(module.type()));
    }
}
