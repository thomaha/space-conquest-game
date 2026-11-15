package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipBatteryCharging;

/** Withdraws paid electricity from a surface or docked station's actual grid storage. */
public record ChargeShipBatteryCommand(String shipId, String sourceId, double inputKwh) implements GameCommand {
    @Override public boolean validate(GameState state) {
        return com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)
                && ShipBatteryCharging.charge(state, shipId, sourceId, inputKwh) != state;
    }
    @Override public GameState apply(GameState state) {
        return validate(state) ? ShipBatteryCharging.charge(state, shipId, sourceId, inputKwh) : state;
    }
}
