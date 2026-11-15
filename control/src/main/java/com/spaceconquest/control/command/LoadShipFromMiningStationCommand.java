package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;
import java.util.HashMap;

/** Loads locally assayed ore from a docked asteroid mining station onto a freighter. */
public record LoadShipFromMiningStationCommand(String ownerId, String shipId, String stationId,
                                               String materialId, double quantityKg) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || shipId == null || stationId == null || materialId == null
                || !Double.isFinite(quantityKg) || quantityKg <= 0
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        var station = OrbitalMiningStationCargo.station(state, stationId);
        var fleet = OrbitalMiningStationCargo.fleet(state, shipId);
        var ship = OrbitalMiningStationCargo.ship(fleet, shipId);
        var design = ship == null ? null : FleetSupplySimulation.design(state, ship);
        return OrbitalMiningStationCargo.isMiningStation(state, station)
                && ownerId.equals(station.ownerEntityId()) && OrbitalMiningStationCargo.docked(fleet, station)
                && ship != null && ownerId.equals(ship.ownerEntityId()) && design != null
                && OrbitalMiningStationCargo.cargoMass(ship) + quantityKg <= design.maxCargoMassKg() + 1e-6
                && OrbitalMiningStationCargo.eligibleStationOreKg(state, station, materialId) + 1e-6 >= quantityKg;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var station = OrbitalMiningStationCargo.station(state, stationId);
        var fleet = OrbitalMiningStationCargo.fleet(state, shipId);
        var ship = OrbitalMiningStationCargo.ship(fleet, shipId);
        var moved = OrbitalMiningStationCargo.takeStationOre(state, station, materialId, quantityKg);
        var cargo = new HashMap<>(ship.storedCargoKg());
        cargo.merge(materialId, quantityKg, Double::sum);
        var loaded = new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(),
                ship.currentHullHealth(), ship.currentShieldHealth(), ship.currentFuelKg(), cargo,
                ship.passengerCount(), ship.passengerRaceId(), ship.transitMode(), ship.powerState(),
                ship.supplyState(), ship.moduleDamage()).withOreInventory(ship.oreInventory().plus(moved).aligned(cargo));
        var changedStation = station.removeOre(materialId, quantityKg);
        return OrbitalMiningStationCargo.replaceShip(OrbitalMiningStationCargo.replaceStation(state, changedStation),
                fleet, loaded);
    }
}
