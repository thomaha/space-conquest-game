package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipPowerResupply;

/** Lets an active AI deployment prepare local generator stores using its saved autonomous mission. */
record ResupplyDeploymentPowerCommand(String ownerId, String shipId, String sourceBodyId,
                                      String fuelId, double quantityKg) implements GameCommand {
    @Override public boolean validate(GameState state) {
        var intent = state == null || shipId == null ? null : state.shipyardLedger().deployments().get(shipId);
        return ownerId != null && intent != null && ownerId.equals(intent.ownerId()) && Double.isFinite(quantityKg) && quantityKg > 0
                && (intent.kind() == com.spaceconquest.engine.ship.ShipDeploymentIntent.Kind.DEFENSE
                    || intent.kind() == com.spaceconquest.engine.ship.ShipDeploymentIntent.Kind.REINFORCEMENT
                    || intent.kind() == com.spaceconquest.engine.ship.ShipDeploymentIntent.Kind.ESCORT)
                && ShipPowerResupply.buy(state, shipId, sourceBodyId, fuelId, quantityKg) != state;
    }

    @Override public GameState apply(GameState state) {
        return validate(state) ? ShipPowerResupply.buy(state, shipId, sourceBodyId, fuelId, quantityKg) : state;
    }
}
