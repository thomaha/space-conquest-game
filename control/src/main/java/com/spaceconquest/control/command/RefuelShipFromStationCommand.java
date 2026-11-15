package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipInstance;
import java.util.HashMap;

/** Transfers station-held propellant and optional reactor feed into a docked ship. */
public record RefuelShipFromStationCommand(String ownerId, String shipId, String stationId,
                                           double quantityKg, String reactorFuelId) implements GameCommand {
    public RefuelShipFromStationCommand(String ownerId, String shipId, String stationId, double quantityKg) {
        this(ownerId, shipId, stationId, quantityKg, null);
    }

    @Override public boolean validate(GameState state) {
        if (state == null || shipId == null) return false;
        if (com.spaceconquest.engine.ship.ShipRefitPlan.reserved(state, shipId)) return false;
        if (!com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        return StationFueling.refuel(state, ownerId, shipId, stationId, quantityKg, reactorFuelId) != null;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var transfer = StationFueling.refuel(state, ownerId, shipId, stationId, quantityKg, reactorFuelId);
        if (transfer == null) return state;
        var station = StationFueling.station(state, stationId).removeFuel(transfer.materials());
        var stations = state.orbitalStations().stream().map(item -> item.id().equals(stationId) ? station : item).toList();
        var cargo = new HashMap<>(transfer.ship().storedCargoKg());
        if (transfer.reactorFuelId() != null && transfer.reactorCargoKg() > 0)
            cargo.merge(transfer.reactorFuelId(), transfer.reactorCargoKg(), Double::sum);
        ShipInstance updated = new ShipInstance(transfer.ship().id(), transfer.ship().designId(),
                transfer.ship().ownerEntityId(), transfer.ship().currentHullHealth(), transfer.ship().currentShieldHealth(),
                transfer.ship().currentFuelKg() + quantityKg, cargo, transfer.ship().passengerCount(),
                transfer.ship().passengerRaceId(), transfer.ship().transitMode(), transfer.ship().powerState(),
                transfer.ship().supplyState(), transfer.ship().moduleDamage())
                .withOreInventory(transfer.ship().oreInventory().adjusted(transfer.ship().storedCargoKg(), cargo));
        return StationFueling.replaceShip(state.toBuilder().orbitalStations(stations).build(), transfer.fleet(), updated);
    }
}
