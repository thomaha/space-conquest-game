package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Advances saved salvage orders around a same-system wreck, cargo station and return trip. */
public final class ShipSalvageOrderProcessor {
    private ShipSalvageOrderProcessor() {}

    public static GameState beforeFleetMovement(GameState state) {
        GameState current = state;
        for (ShipSalvageOrder order : ordered(state)) {
            ShipSalvageOrder live = findOrder(current, order.shipId());
            if (live == null) continue;
            Fleet fleet = ShipMiningProcessor.fleet(current, live.shipId());
            SpaceDebrisField field = field(current, live.debrisFieldId());
            if (fleet == null || (field == null && live.phase() != ShipSalvageOrder.Phase.TO_STATION)) {
                current = removeOrder(current, live.shipId());
                continue;
            }
            if (live.phase() == ShipSalvageOrder.Phase.SALVAGING) current = workOrDepart(current, live, fleet, field);
            else if (live.phase() == ShipSalvageOrder.Phase.TO_STATION) current = travelToStation(current, live, fleet);
            else current = travelToWreck(current, live, fleet, field);
        }
        return current;
    }

    public static GameState afterFleetMovement(GameState state) {
        GameState current = state;
        for (ShipSalvageOrder order : ordered(state)) {
            ShipSalvageOrder live = findOrder(current, order.shipId());
            if (live == null) continue;
            Fleet fleet = ShipMiningProcessor.fleet(current, live.shipId());
            if (fleet == null) continue;
            if (live.phase() == ShipSalvageOrder.Phase.TO_STATION && atStation(current, live, fleet))
                current = unloadOrWait(current, live, fleet);
            else if (live.phase() == ShipSalvageOrder.Phase.TO_WRECK) {
                SpaceDebrisField field = field(current, live.debrisFieldId());
                if (field != null && atWreck(fleet, field)) current = withPhase(current, live, ShipSalvageOrder.Phase.SALVAGING);
            }
        }
        return current;
    }

    private static List<ShipSalvageOrder> ordered(GameState state) {
        return state.shipSalvageOrders().stream().sorted(Comparator.comparing(ShipSalvageOrder::shipId)).toList();
    }

    private static GameState workOrDepart(GameState state, ShipSalvageOrder order,
                                          Fleet fleet, SpaceDebrisField field) {
        if (!atWreck(fleet, field)) return state;
        if (SpaceDebrisSalvageProcessor.canSalvage(state, order.shipId(), order.debrisFieldId())) {
            state = SpaceDebrisSalvageProcessor.salvage(state, order.shipId(), order.debrisFieldId());
            order = order.workedOn(state.turn());
            state = replaceOrder(state, order);
        }
        if (field(state, order.debrisFieldId()) == null) return removeOrder(state, order.shipId());
        Fleet updatedFleet = ShipMiningProcessor.fleet(state, order.shipId());
        if (!SpaceDebrisSalvageProcessor.canSalvage(state, order.shipId(), order.debrisFieldId())) {
            state = withPhase(state, order, ShipSalvageOrder.Phase.TO_STATION);
            return travelToStation(state, findOrder(state, order.shipId()), updatedFleet);
        }
        return state;
    }

    private static GameState travelToStation(GameState state, ShipSalvageOrder order, Fleet fleet) {
        if (order == null || fleet == null) return state;
        OrbitalStation station = station(state, order.deliveryStationId());
        if (station == null || !StationDockingCapacity.hasDockingService(station)
                || !station.systemId().equals(fleet.currentSystemId())) return state;
        FleetLocation.Site target = FleetLocation.Site.docked(station.id());
        if (fleet.location().stationaryAt(target)) return unloadOrWait(state, order, fleet);
        return fleet.location().inTransit() ? state : depart(state, order, fleet, target);
    }

    private static GameState travelToWreck(GameState state, ShipSalvageOrder order,
                                           Fleet fleet, SpaceDebrisField field) {
        FleetLocation.Site target = site(field);
        if (target == null) return state;
        if (fleet.location().stationaryAt(target)) return withPhase(state, order, ShipSalvageOrder.Phase.SALVAGING);
        return fleet.location().inTransit() ? state : depart(state, order, fleet, target);
    }

    private static GameState depart(GameState state, ShipSalvageOrder order, Fleet fleet,
                                    FleetLocation.Site destination) {
        if (!fleet.currentSystemId().equals(system(state, order.debrisFieldId()))) return state;
        LocalTravel.Plan plan = LocalTravel.plan(state, fleet, destination);
        if (plan == null || !ShipPowerForecast.ready(
                ShipPowerForecast.departure(state, fleet, destination, plan, null))) return state;
        Fleet moved = LocalTravel.depart(fleet, destination, plan);
        return state.withFleets(state.fleets().stream().map(item -> item.id().equals(fleet.id()) ? moved : item).toList());
    }

    private static GameState unloadOrWait(GameState state, ShipSalvageOrder order, Fleet fleet) {
        OrbitalStation station = station(state, order.deliveryStationId());
        ShipInstance ship = fleet.ships().stream().filter(item -> item.id().equals(order.shipId())).findFirst().orElse(null);
        if (station == null || ship == null || !StationDockingCapacity.hasDockingService(station)
                || !StationDockingCapacity.shipHasStationBerth(state, fleet, ship.id(), station.id())) return state;
        Map<String, Double> transfer = transferable(ship, station.remainingCargoCapacityKg());
        if (transfer.isEmpty()) return state;
        var stationCargo = new HashMap<>(station.storedCargoKg());
        transfer.forEach((id, kg) -> stationCargo.merge(id, kg, Double::sum));
        var shipCargo = new HashMap<>(ship.storedCargoKg());
        transfer.forEach((id, kg) -> {
            double remaining = shipCargo.get(id) - kg;
            if (remaining <= 1e-6) shipCargo.remove(id); else shipCargo.put(id, remaining);
        });
        OrbitalStation updatedStation = station.withCargo(stationCargo);
        ShipInstance updatedShip = ship.withCargo(shipCargo);
        Fleet updatedFleet = fleet.withShips(fleet.ships().stream()
                .map(item -> item.id().equals(ship.id()) ? updatedShip : item).toList());
        GameState delivered = state.toBuilder()
                .orbitalStations(state.orbitalStations().stream().map(item -> item.id().equals(station.id()) ? updatedStation : item).toList())
                .fleets(state.fleets().stream().map(item -> item.id().equals(fleet.id()) ? updatedFleet : item).toList())
                .build();
        if (updatedShip.storedCargoKg().isEmpty()) {
            if (field(delivered, order.debrisFieldId()) == null) return removeOrder(delivered, order.shipId());
            return withPhase(delivered, order, ShipSalvageOrder.Phase.TO_WRECK);
        }
        return delivered;
    }

    private static Map<String, Double> transferable(ShipInstance ship, double capacityKg) {
        var transfer = new HashMap<String, Double>();
        double remainingCapacity = capacityKg;
        for (var item : ship.storedCargoKg().entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
            if (remainingCapacity <= 1e-6) break;
            double quantity = Math.min(item.getValue(), remainingCapacity);
            if (quantity > 1e-6) transfer.put(item.getKey(), quantity);
            remainingCapacity -= quantity;
        }
        return Map.copyOf(transfer);
    }

    private static boolean atStation(GameState state, ShipSalvageOrder order, Fleet fleet) {
        OrbitalStation station = station(state, order.deliveryStationId());
        ShipInstance ship = fleet.ships().stream().filter(item -> item.id().equals(order.shipId())).findFirst().orElse(null);
        return ship != null && StationDockingCapacity.hasDockingService(station)
                && StationDockingCapacity.shipHasStationBerth(state, fleet, ship.id(), station.id());
    }

    private static boolean atWreck(Fleet fleet, SpaceDebrisField field) {
        FleetLocation.Site target = site(field);
        return target != null && field.systemId().equals(fleet.currentSystemId()) && fleet.location().stationaryAt(target);
    }

    private static FleetLocation.Site site(SpaceDebrisField field) {
        try { return new FleetLocation.Site(FleetLocation.Kind.valueOf(field.siteKind()), field.siteEntityId()); }
        catch (IllegalArgumentException | NullPointerException exception) { return null; }
    }

    private static String system(GameState state, String fieldId) {
        SpaceDebrisField field = field(state, fieldId);
        return field == null ? "" : field.systemId();
    }

    private static SpaceDebrisField field(GameState state, String id) {
        return state.fleetEngagements().stream().flatMap(item -> item.debrisFields().stream())
                .filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }

    private static OrbitalStation station(GameState state, String id) {
        return state.orbitalStations().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }

    private static ShipSalvageOrder findOrder(GameState state, String shipId) {
        return state.shipSalvageOrders().stream().filter(item -> item.shipId().equals(shipId)).findFirst().orElse(null);
    }

    private static GameState withPhase(GameState state, ShipSalvageOrder order, ShipSalvageOrder.Phase phase) {
        return replaceOrder(state, order.withPhase(phase));
    }

    private static GameState replaceOrder(GameState state, ShipSalvageOrder updated) {
        return state.withShipSalvageOrders(state.shipSalvageOrders().stream()
                .map(item -> item.shipId().equals(updated.shipId()) ? updated : item).toList());
    }

    private static GameState removeOrder(GameState state, String shipId) {
        return state.withShipSalvageOrders(state.shipSalvageOrders().stream()
                .filter(item -> !item.shipId().equals(shipId)).toList());
    }
}
