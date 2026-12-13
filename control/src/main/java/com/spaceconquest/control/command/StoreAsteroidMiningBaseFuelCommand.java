package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipCargoAvailability;
import java.util.HashMap;
import java.util.Map;

/** Stores compatible ship fuel cargo in a belt base's shared finite capacity. */
public record StoreAsteroidMiningBaseFuelCommand(String ownerId, String shipId, String baseId,
                                                 String materialId, double quantityKg) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || shipId == null || baseId == null || materialId == null
                || !Double.isFinite(quantityKg) || quantityKg <= 0
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        var base = AsteroidMiningBaseCargo.base(state, baseId);
        var fleet = AsteroidMiningBaseCargo.fleet(state, shipId);
        var ship = AsteroidMiningBaseCargo.ship(fleet, shipId);
        return base != null && ownerId.equals(base.ownerEntityId()) && AsteroidMiningBaseCargo.atBase(fleet, base)
                && ship != null && ownerId.equals(ship.ownerEntityId())
                && AsteroidMiningBaseCargo.fuelMaterials(state, ship).contains(materialId)
                && Math.min(AsteroidMiningBaseCargo.nonOreCargoKg(ship, materialId),
                ShipCargoAvailability.ownerCargoKg(state, ship, materialId)) + 1e-6 >= quantityKg
                && base.remainingCapacityKg() + 1e-6 >= quantityKg;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var base = AsteroidMiningBaseCargo.base(state, baseId);
        var fleet = AsteroidMiningBaseCargo.fleet(state, shipId);
        var ship = AsteroidMiningBaseCargo.ship(fleet, shipId);
        var cargo = new HashMap<>(ship.storedCargoKg());
        double remaining = cargo.get(materialId) - quantityKg;
        if (remaining <= 1e-6) cargo.remove(materialId); else cargo.put(materialId, remaining);
        var updatedShip = new com.spaceconquest.engine.ship.ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(),
                ship.currentHullHealth(), ship.currentShieldHealth(), ship.currentFuelKg(), cargo,
                ship.passengerCount(), ship.passengerRaceId(), ship.transitMode(), ship.powerState(), ship.supplyState(),
                ship.moduleDamage()).withOreInventory(ship.oreInventory().aligned(cargo));
        var bases = state.asteroidMiningBases().stream().map(item -> item.id().equals(baseId)
                ? item.addFuel(Map.of(materialId, quantityKg)) : item).toList();
        return AsteroidMiningBaseCargo.replaceShip(state.toBuilder().asteroidMiningBases(bases).build(), fleet, updatedShip);
    }
}
