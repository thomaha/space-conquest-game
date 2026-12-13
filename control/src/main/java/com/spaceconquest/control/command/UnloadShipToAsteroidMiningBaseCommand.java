package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipCargoAvailability;
import java.util.HashMap;

/** Transfers local assayed ore or ordinary cargo into a belt base's finite storage. */
public record UnloadShipToAsteroidMiningBaseCommand(String ownerId, String shipId, String baseId,
                                                    String materialId, double quantityKg) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || shipId == null || baseId == null || materialId == null
                || !Double.isFinite(quantityKg) || quantityKg <= 0
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        var base = AsteroidMiningBaseCargo.base(state, baseId);
        var fleet = AsteroidMiningBaseCargo.fleet(state, shipId);
        var ship = AsteroidMiningBaseCargo.ship(fleet, shipId);
        if (base == null || ship == null) return false;
        double ownerCargo = ShipCargoAvailability.ownerCargoKg(state, ship, materialId);
        double eligibleOre = AsteroidMiningBaseCargo.eligibleOreKg(state, ship, base.beltId(), materialId);
        double ordinaryCargo = Math.min(AsteroidMiningBaseCargo.nonOreCargoKg(ship, materialId), ownerCargo);
        return base != null && ownerId.equals(base.ownerEntityId()) && AsteroidMiningBaseCargo.atBase(fleet, base)
                && ship != null && ownerId.equals(ship.ownerEntityId())
                && ownerCargo + 1e-6 >= quantityKg
                && eligibleOre + ordinaryCargo + 1e-6 >= quantityKg
                && base.remainingCapacityKg() + 1e-6 >= quantityKg;
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var base = AsteroidMiningBaseCargo.base(state, baseId);
        var fleet = AsteroidMiningBaseCargo.fleet(state, shipId);
        var ship = AsteroidMiningBaseCargo.ship(fleet, shipId);
        double ownerCargo = ShipCargoAvailability.ownerCargoKg(state, ship, materialId);
        double oreQuantity = Math.min(Math.min(quantityKg, ownerCargo),
                AsteroidMiningBaseCargo.eligibleOreKg(state, ship, base.beltId(), materialId));
        double ordinaryQuantity = quantityKg - oreQuantity;
        var moved = oreQuantity > 1e-6 ? AsteroidMiningBaseCargo.takeBeltOre(state, ship, base.beltId(),
                materialId, oreQuantity) : com.spaceconquest.engine.industry.OreInventory.empty();
        var cargo = new HashMap<>(ship.storedCargoKg());
        double remaining = cargo.get(materialId) - quantityKg;
        if (remaining <= 1e-6) cargo.remove(materialId); else cargo.put(materialId, remaining);
        var updatedShip = new com.spaceconquest.engine.ship.ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(),
                ship.currentHullHealth(), ship.currentShieldHealth(), ship.currentFuelKg(), cargo, ship.passengerCount(),
                ship.passengerRaceId(), ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage())
                .withOreInventory(AsteroidMiningBaseCargo.remaining(ship.oreInventory(), moved).aligned(cargo));
        var bases = state.asteroidMiningBases().stream().map(item -> {
            if (!item.id().equals(baseId)) return item;
            var updated = moved.lots().isEmpty() ? item : item.add(moved);
            return ordinaryQuantity <= 1e-6 ? updated
                    : updated.addStoredMaterials(java.util.Map.of(materialId, ordinaryQuantity));
        }).toList();
        var intermediate = AsteroidMiningBaseCargo.replaceShip(state.toBuilder().asteroidMiningBases(bases).build(), fleet, updatedShip);
        return intermediate;
    }
}
