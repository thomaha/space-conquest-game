package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import java.util.HashMap;
import java.util.Map;

/** Cargo available to the ship owner after protecting freight already committed to trade routes. */
public final class ShipCargoAvailability {
    private ShipCargoAvailability() {}

    public static double ownerCargoKg(GameState state, String shipId, String materialId) {
        if (state == null || shipId == null || materialId == null) return 0;
        var ship = state.fleets().stream().flatMap(fleet -> fleet.ships().stream())
                .filter(item -> shipId.equals(item.id())).findFirst()
                .orElseGet(() -> state.independentShips().stream().map(IndependentShip::ship)
                        .filter(item -> shipId.equals(item.id())).findFirst().orElse(null));
        if (ship == null) return 0;
        return ownerCargoKg(state, ship, materialId);
    }

    public static Map<String, Double> ownerCargoKg(GameState state, ShipInstance ship) {
        if (ship == null) return Map.of();
        var available = new HashMap<>(ship.storedCargoKg());
        reservedCargoKg(state, ship).forEach((material, kg) -> available.computeIfPresent(material,
                (key, stored) -> Math.max(0, stored - kg)));
        available.entrySet().removeIf(entry -> entry.getValue() <= 1e-9);
        return Map.copyOf(available);
    }

    public static Map<String, Double> reservedCargoKg(GameState state, ShipInstance ship) {
        if (state == null || ship == null) return Map.of();
        var committed = new HashMap<String, Double>();
        ship.storedCargoKg().forEach((material, stored) -> {
            double reserved = Math.min(stored, committedCargoKg(state, ship.id(), material));
            if (reserved > 1e-9) committed.put(material, reserved);
        });
        return Map.copyOf(committed);
    }

    public static double ownerCargoKg(GameState state, ShipInstance ship, String materialId) {
        if (state == null || ship == null || materialId == null) return 0;
        return Math.max(0, ship.storedCargoKg().getOrDefault(materialId, 0.0)
                - committedCargoKg(state, ship.id(), materialId));
    }

    private static double committedCargoKg(GameState state, String shipId, String materialId) {
        return state.tradeRoutes().stream()
                .filter(route -> route.onboardKg() > 1e-9 && !route.assignedFreighterIds().isEmpty()
                        && shipId.equals(route.assignedFreighterIds().getFirst()))
                .mapToDouble(route -> route.cargoManifest().getOrDefault(materialId,
                        new com.spaceconquest.engine.logistics.TradeCargo(0, 0)).massKg())
                .sum();
    }
}
