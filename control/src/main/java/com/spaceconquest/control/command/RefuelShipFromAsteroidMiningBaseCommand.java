package com.spaceconquest.control.command;

import com.spaceconquest.engine.AsteroidMiningBaseFueling;
import com.spaceconquest.engine.GameState;

/** Loads ship propellant from compatible fuel materials stored at its local belt base. */
public record RefuelShipFromAsteroidMiningBaseCommand(String ownerId, String shipId, String baseId,
                                                      double quantityKg) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || shipId == null || baseId == null) return false;
        if (!com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        var base = AsteroidMiningBaseCargo.base(state, baseId);
        var fleet = AsteroidMiningBaseCargo.fleet(state, shipId);
        var ship = AsteroidMiningBaseCargo.ship(fleet, shipId);
        var plan = AsteroidMiningBaseFueling.plan(state, baseId, shipId, quantityKg);
        return base != null && ownerId.equals(base.ownerEntityId()) && AsteroidMiningBaseCargo.atBase(fleet, base)
                && ship != null && ownerId.equals(ship.ownerEntityId()) && plan != null
                && plan.propellantKg() + 1e-6 >= quantityKg;
    }

    @Override public GameState apply(GameState state) {
        return validate(state) ? AsteroidMiningBaseFueling.refuel(state, baseId, shipId, quantityKg) : state;
    }
}
