package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;
import java.util.HashMap;

/** Loads physical cargo from a docked orbital station onto a ship. */
public record LoadShipFromOrbitalStationCommand(String ownerId, String shipId, String stationId,
                                               String materialId, double quantityKg) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || shipId == null || stationId == null || materialId == null
                || !Double.isFinite(quantityKg) || quantityKg <= 0
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        var station = OrbitalMiningStationCargo.station(state, stationId);
        var fleet = OrbitalMiningStationCargo.fleet(state, shipId);
        var ship = OrbitalMiningStationCargo.ship(fleet, shipId);
        var design = ship == null ? null : FleetSupplySimulation.design(state, ship);
        return OrbitalMiningStationCargo.supportsCargoTransfer(state, station, materialId)
                && ownerId.equals(station.ownerEntityId())
                && OrbitalMiningStationCargo.docked(state, fleet, shipId, station)
                && ship != null && ownerId.equals(ship.ownerEntityId()) && design != null
                && ShipPayloadCapacity.remainingKg(design, ship) + 1e-6 >= quantityKg
                && station.storedCargoKg().getOrDefault(materialId, 0.0) + 1e-6 >= quantityKg;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var station = OrbitalMiningStationCargo.station(state, stationId);
        var fleet = OrbitalMiningStationCargo.fleet(state, shipId);
        var ship = OrbitalMiningStationCargo.ship(fleet, shipId);
        double available = station.storedCargoKg().getOrDefault(materialId, 0.0);
        var movedAssay = station.storedOreInventory().massKg(materialId) <= 1e-9
                ? com.spaceconquest.engine.industry.OreInventory.empty()
                : station.storedOreInventory().take(materialId, quantityKg, available);
        var cargo = new HashMap<>(ship.storedCargoKg());
        cargo.merge(materialId, quantityKg, Double::sum);
        var loaded = ship.withCargo(cargo).withOreInventory(ship.oreInventory().plus(movedAssay).aligned(cargo));
        var changedStation = station.removeCargo(materialId, quantityKg);
        return OrbitalMiningStationCargo.replaceShip(OrbitalMiningStationCargo.replaceStation(state, changedStation),
                fleet, loaded);
    }
}
