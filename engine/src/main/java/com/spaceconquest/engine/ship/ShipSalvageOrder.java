package com.spaceconquest.engine.ship;

/** Saved instruction to harvest one wreck and automatically cycle cargo through a station. */
public record ShipSalvageOrder(String ownerId, String shipId, String debrisFieldId,
                               String deliveryStationId, Phase phase, long lastWorkedTurn) {
    public enum Phase { SALVAGING, TO_STATION, TO_WRECK }

    public ShipSalvageOrder {
        if (ownerId == null || ownerId.isBlank() || shipId == null || shipId.isBlank()
                || debrisFieldId == null || debrisFieldId.isBlank()
                || deliveryStationId == null || deliveryStationId.isBlank()
                || lastWorkedTurn < 0) throw new IllegalArgumentException("Invalid ship salvage order");
        if (phase == null) phase = Phase.SALVAGING;
    }

    public ShipSalvageOrder withPhase(Phase value) {
        return new ShipSalvageOrder(ownerId, shipId, debrisFieldId, deliveryStationId, value, lastWorkedTurn);
    }

    public ShipSalvageOrder workedOn(long turn) {
        return new ShipSalvageOrder(ownerId, shipId, debrisFieldId, deliveryStationId, phase, turn);
    }

    public ShipSalvageOrder withDeliveryStation(String stationId) {
        return new ShipSalvageOrder(ownerId, shipId, debrisFieldId, stationId, phase, lastWorkedTurn);
    }
}
