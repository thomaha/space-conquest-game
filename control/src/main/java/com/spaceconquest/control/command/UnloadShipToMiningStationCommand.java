package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipInstance;
import java.util.HashMap;

/** Stores assayed ore from a belt in a docked mining station with powered logistics. */
public record UnloadShipToMiningStationCommand(String ownerId, String shipId, String stationId,
                                               String materialId, double quantityKg) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || shipId == null || stationId == null || materialId == null
                || !Double.isFinite(quantityKg) || quantityKg <= 0
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        var station = OrbitalMiningStationCargo.station(state, stationId);
        var fleet = OrbitalMiningStationCargo.fleet(state, shipId);
        var ship = OrbitalMiningStationCargo.ship(fleet, shipId);
        return OrbitalMiningStationCargo.isMiningStation(state, station)
                && ownerId.equals(station.ownerEntityId()) && OrbitalMiningStationCargo.docked(fleet, station)
                && ship != null && ownerId.equals(ship.ownerEntityId())
                && ship.storedCargoKg().getOrDefault(materialId, 0.0) + 1e-6 >= quantityKg
                && OrbitalMiningStationCargo.eligibleOreKg(state, ship, station.systemId(), materialId) + 1e-6 >= quantityKg
                && station.remainingCargoCapacityKg() + 1e-6 >= quantityKg;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var station = OrbitalMiningStationCargo.station(state, stationId);
        var fleet = OrbitalMiningStationCargo.fleet(state, shipId);
        var ship = OrbitalMiningStationCargo.ship(fleet, shipId);
        OreInventory moved = OrbitalMiningStationCargo.takeSystemOre(state, ship, station.systemId(), materialId, quantityKg);
        var cargo = new HashMap<>(ship.storedCargoKg());
        double remaining = cargo.get(materialId) - quantityKg;
        if (remaining <= 1e-6) cargo.remove(materialId); else cargo.put(materialId, remaining);
        var updatedShip = new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(),
                ship.currentHullHealth(), ship.currentShieldHealth(), ship.currentFuelKg(), cargo,
                ship.passengerCount(), ship.passengerRaceId(), ship.transitMode(), ship.powerState(),
                ship.supplyState(), ship.moduleDamage())
                .withOreInventory(AsteroidMiningBaseCargo.remaining(ship.oreInventory(), moved).aligned(cargo));
        return OrbitalMiningStationCargo.replaceShip(OrbitalMiningStationCargo.replaceStation(state,
                station.addOre(moved)), fleet, updatedShip);
    }
}
