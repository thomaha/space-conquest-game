package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipPayloadCapacity;
import java.util.HashMap;

/** Loads belt-assayed ore from a local base onto a ship for physical delivery. */
public record LoadShipFromAsteroidMiningBaseCommand(String ownerId, String shipId, String baseId,
                                                    String materialId, double quantityKg) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || shipId == null || baseId == null || materialId == null
                || !Double.isFinite(quantityKg) || quantityKg <= 0
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        var base = AsteroidMiningBaseCargo.base(state, baseId);
        var fleet = AsteroidMiningBaseCargo.fleet(state, shipId);
        var ship = AsteroidMiningBaseCargo.ship(fleet, shipId);
        var design = ship == null ? null : com.spaceconquest.engine.ship.FleetSupplySimulation.design(state, ship);
        return base != null && ownerId.equals(base.ownerEntityId()) && AsteroidMiningBaseCargo.atBase(fleet, base)
                && ship != null && ownerId.equals(ship.ownerEntityId()) && design != null
                && ShipPayloadCapacity.remainingKg(design, ship) + 1e-6 >= quantityKg
                && base.materialKg(materialId) + base.storedMaterialKg(materialId) + 1e-6 >= quantityKg;
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var base = AsteroidMiningBaseCargo.base(state, baseId);
        var fleet = AsteroidMiningBaseCargo.fleet(state, shipId);
        var ship = AsteroidMiningBaseCargo.ship(fleet, shipId);
        double fromStoredMaterials = Math.min(quantityKg, base.storedMaterialKg(materialId));
        double fromOre = quantityKg - fromStoredMaterials;
        var transferred = fromOre > 1e-6
                ? base.oreInventory().take(materialId, fromOre, base.materialKg(materialId))
                : com.spaceconquest.engine.industry.OreInventory.empty();
        var cargo = new HashMap<>(ship.storedCargoKg());
        cargo.merge(materialId, quantityKg, Double::sum);
        var updatedShip = new com.spaceconquest.engine.ship.ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(),
                ship.currentHullHealth(), ship.currentShieldHealth(), ship.currentFuelKg(), cargo, ship.passengerCount(),
                ship.passengerRaceId(), ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage())
                .withOreInventory(ship.oreInventory().plus(transferred).aligned(cargo));
        var bases = state.asteroidMiningBases().stream().map(item -> {
            if (!item.id().equals(baseId)) return item;
            var updated = fromStoredMaterials > 1e-6
                    ? item.removeStoredMaterial(materialId, fromStoredMaterials) : item;
            return fromOre > 1e-6 ? updated.remove(materialId, fromOre) : updated;
        }).toList();
        return AsteroidMiningBaseCargo.replaceShip(state.toBuilder().asteroidMiningBases(bases).build(), fleet, updatedShip);
    }
}
