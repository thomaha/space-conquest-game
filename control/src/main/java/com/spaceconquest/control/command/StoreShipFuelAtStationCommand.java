package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipCargoAvailability;
import java.util.HashMap;

/** Transfers already-purchased ship cargo fuel into a station's dedicated fuel tanks. */
public record StoreShipFuelAtStationCommand(String ownerId, String shipId, String stationId,
                                            String materialId, double quantityKg) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || shipId == null || stationId == null || materialId == null
                || !Double.isFinite(quantityKg) || quantityKg <= 0 || !StationFueling.knownFuelIds().contains(materialId)
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        var station = StationFueling.station(state, stationId);
        var fleet = StationFueling.fleet(state, shipId);
        var ship = StationFueling.ship(fleet, shipId);
        return StationFueling.docksideFuelService(state, station, shipId) && ownerId.equals(station.ownerEntityId())
                && fleet != null && !fleet.hasInterstellarOrder() && station.systemId().equals(fleet.currentSystemId())
                && fleet.location().stationaryAt(com.spaceconquest.engine.ship.FleetLocation.Site.docked(station.id()))
                && ship != null && ownerId.equals(ship.ownerEntityId())
                && ShipCargoAvailability.ownerCargoKg(state, ship, materialId) + 1e-6 >= quantityKg
                && station.remainingFuelStorageKg() + 1e-6 >= quantityKg;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var station = StationFueling.station(state, stationId);
        var fleet = StationFueling.fleet(state, shipId);
        var ship = StationFueling.ship(fleet, shipId);
        var cargo = new HashMap<>(ship.storedCargoKg());
        double remaining = cargo.get(materialId) - quantityKg;
        if (remaining <= 1e-6) cargo.remove(materialId); else cargo.put(materialId, remaining);
        var updated = new com.spaceconquest.engine.ship.ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(),
                ship.currentHullHealth(), ship.currentShieldHealth(), ship.currentFuelKg(), cargo,
                ship.passengerCount(), ship.passengerRaceId(), ship.transitMode(), ship.powerState(),
                ship.supplyState(), ship.moduleDamage()).withOreInventory(ship.oreInventory().aligned(cargo));
        var stations = state.orbitalStations().stream().map(item -> item.id().equals(stationId)
                ? item.addFuel(java.util.Map.of(materialId, quantityKg)) : item).toList();
        return StationFueling.replaceShip(state.toBuilder().orbitalStations(stations).build(), fleet, updated);
    }
}
