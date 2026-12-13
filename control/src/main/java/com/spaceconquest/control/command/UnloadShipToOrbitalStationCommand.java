package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipCargoAvailability;
import java.util.HashMap;

/** Stores physical cargo from a docked ship in an orbital station with powered logistics. */
public record UnloadShipToOrbitalStationCommand(String ownerId, String shipId, String stationId,
                                               String materialId, double quantityKg) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || shipId == null || stationId == null || materialId == null
                || !Double.isFinite(quantityKg) || quantityKg <= 0
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        var station = OrbitalMiningStationCargo.station(state, stationId);
        var fleet = OrbitalMiningStationCargo.fleet(state, shipId);
        var ship = OrbitalMiningStationCargo.ship(fleet, shipId);
        return OrbitalMiningStationCargo.supportsCargoTransfer(state, station, materialId)
                && ownerId.equals(station.ownerEntityId())
                && OrbitalMiningStationCargo.docked(state, fleet, shipId, station)
                && ship != null && ownerId.equals(ship.ownerEntityId())
                && ShipCargoAvailability.ownerCargoKg(state, ship, materialId) + 1e-6 >= quantityKg
                && station.remainingCargoCapacityKg() + 1e-6 >= quantityKg;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var station = OrbitalMiningStationCargo.station(state, stationId);
        var fleet = OrbitalMiningStationCargo.fleet(state, shipId);
        var ship = OrbitalMiningStationCargo.ship(fleet, shipId);
        double available = ship.storedCargoKg().getOrDefault(materialId, 0.0);
        var movedAssay = ship.oreInventory().massKg(materialId) <= 1e-9
                ? com.spaceconquest.engine.industry.OreInventory.empty()
                : ship.oreInventory().take(materialId, quantityKg, available);
        var cargo = new HashMap<>(ship.storedCargoKg());
        double remaining = cargo.get(materialId) - quantityKg;
        if (remaining <= 1e-6) cargo.remove(materialId); else cargo.put(materialId, remaining);
        var updatedShip = ship.withCargo(cargo);
        var stationCargo = new HashMap<>(station.storedCargoKg());
        stationCargo.merge(materialId, quantityKg, Double::sum);
        var updatedStation = station.withCargoAndOre(stationCargo, movedAssay);
        return OrbitalMiningStationCargo.replaceShip(OrbitalMiningStationCargo.replaceStation(state,
                updatedStation), fleet, updatedShip);
    }
}
