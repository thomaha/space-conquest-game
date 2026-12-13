package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.SpaceDebrisField;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.ShipSalvageOrder;
import com.spaceconquest.engine.ship.StationDockingCapacity;

/** Redirects cargo deliveries for an active salvage order without cancelling the salvage assignment. */
public record ChangeShipSalvageDeliveryStationCommand(String ownerId, String shipId,
                                                       String stationId) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || shipId == null || stationId == null) return false;
        ShipSalvageOrder order = state.shipSalvageOrders().stream()
                .filter(item -> item.shipId().equals(shipId) && item.ownerId().equals(ownerId))
                .findFirst().orElse(null);
        if (order == null || order.deliveryStationId().equals(stationId)) return false;
        if (!com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        SpaceDebrisField field = state.fleetEngagements().stream().flatMap(item -> item.debrisFields().stream())
                .filter(item -> item.id().equals(order.debrisFieldId())).findFirst().orElse(null);
        OrbitalStation station = state.orbitalStations().stream()
                .filter(item -> item.id().equals(stationId)).findFirst().orElse(null);
        return field != null && station != null && station.isOperational()
                && StationDockingCapacity.hasDockingService(station)
                && ownerId.equals(station.ownerEntityId()) && station.systemId().equals(field.systemId())
                && station.cargoCapacityKg() > 0;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        return state.withShipSalvageOrders(state.shipSalvageOrders().stream().map(order ->
                order.shipId().equals(shipId) ? order.withDeliveryStation(stationId) : order).toList());
    }
}
