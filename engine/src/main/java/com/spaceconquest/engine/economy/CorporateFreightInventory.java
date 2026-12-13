package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipInstance;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** Attributes each corporate ship's physical cargo to at most one route or residual ship stock. */
public final class CorporateFreightInventory {
    public record Inventory(Map<String, Map<String, Double>> cargoByRouteId,
                            Map<String, Map<String, Double>> residualCargoByShipId,
                            Map<String, Fleet> fleetByShipId) {
        public Inventory {
            cargoByRouteId = deepCopy(cargoByRouteId);
            residualCargoByShipId = deepCopy(residualCargoByShipId);
            fleetByShipId = Map.copyOf(fleetByShipId);
        }
    }

    private CorporateFreightInventory() {}

    public static Inventory collect(GameState state, String corporationId) {
        Map<String, ShipInstance> ships = new HashMap<>();
        Map<String, Fleet> fleets = new HashMap<>();
        Map<String, Map<String, Double>> availableByShip = new HashMap<>();
        for (Fleet fleet : state.fleets()) for (ShipInstance ship : fleet.ships()) {
            if (!corporationId.equals(ship.ownerEntityId())) continue;
            ships.put(ship.id(), ship);
            fleets.put(ship.id(), fleet);
            availableByShip.put(ship.id(), new HashMap<>(ship.storedCargoKg()));
        }

        Map<String, Map<String, Double>> routeCargo = new LinkedHashMap<>();
        var routes = state.tradeRoutes().stream()
                .filter(route -> corporationId.equals(route.ownerEntityId()))
                .sorted(java.util.Comparator.comparing(TradeRoute::id)).toList();
        for (TradeRoute route : routes) allocateRouteCargo(route, ships, availableByShip, routeCargo);
        return new Inventory(routeCargo, positiveCargo(availableByShip), fleets);
    }

    private static void allocateRouteCargo(TradeRoute route, Map<String, ShipInstance> ships,
            Map<String, Map<String, Double>> availableByShip,
            Map<String, Map<String, Double>> routeCargo) {
        Map<String, Double> attributed = new TreeMap<>();
        for (var item : new TreeMap<>(route.cargoManifest()).entrySet()) {
            double requested = Math.max(0.0, item.getValue().massKg());
            double assigned = takeFromAssignedShips(route, item.getKey(), requested,
                    ships, availableByShip);
            if (hasCorporateCarrier(route, ships)) {
                if (assigned > 1e-9) attributed.put(item.getKey(), assigned);
            } else if (requested > 1e-9) {
                attributed.put(item.getKey(), requested);
            }
        }
        if (!attributed.isEmpty()) routeCargo.put(route.id(), attributed);
    }

    private static double takeFromAssignedShips(TradeRoute route, String materialId, double requested,
            Map<String, ShipInstance> ships, Map<String, Map<String, Double>> availableByShip) {
        double remaining = requested;
        for (String shipId : route.assignedFreighterIds()) {
            if (!ships.containsKey(shipId)) continue;
            Map<String, Double> stock = availableByShip.get(shipId);
            double take = Math.min(remaining, Math.max(0.0, stock.getOrDefault(materialId, 0.0)));
            if (take > 0.0) {
                stock.put(materialId, stock.get(materialId) - take);
                remaining -= take;
            }
            if (remaining <= 1e-9) break;
        }
        return requested - remaining;
    }

    private static boolean hasCorporateCarrier(TradeRoute route, Map<String, ShipInstance> ships) {
        return route.assignedFreighterIds().stream().anyMatch(ships::containsKey);
    }

    private static Map<String, Map<String, Double>> positiveCargo(
            Map<String, Map<String, Double>> availableByShip) {
        Map<String, Map<String, Double>> result = new LinkedHashMap<>();
        new TreeMap<>(availableByShip).forEach((shipId, stock) -> {
            Map<String, Double> positive = new TreeMap<>();
            stock.forEach((material, amount) -> {
                if (amount > 1e-9) positive.put(material, amount);
            });
            if (!positive.isEmpty()) result.put(shipId, positive);
        });
        return result;
    }

    private static Map<String, Map<String, Double>> deepCopy(Map<String, Map<String, Double>> source) {
        Map<String, Map<String, Double>> copy = new LinkedHashMap<>();
        if (source != null) source.forEach((key, value) -> copy.put(key, Map.copyOf(value)));
        return Map.copyOf(copy);
    }
}
