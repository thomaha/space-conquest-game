package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipFueling;

/** Stages a paid transfer of local propellant into a ship's fuel tank. */
public record RefuelShipCommand(String shipId, String sourceBodyId,
                                double quantityKg, String reactorFuelId) implements InvestmentOrderCommand {
    public RefuelShipCommand(String shipId, String sourceBodyId, double quantityKg) {
        this(shipId, sourceBodyId, quantityKg, null);
    }

    @Override
    public boolean validate(GameState state) {
        if (!com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)
                || !ShipFueling.canRefuel(state, shipId, sourceBodyId, quantityKg, reactorFuelId)) return false;
        return !scheduledAtHangar(state) || com.spaceconquest.engine.ship.StationServiceOrderProcessor
                .canQueue(state, shipId, com.spaceconquest.engine.ship.StationServiceOrder.ServiceType.MARKET_REFUEL);
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        if (scheduledAtHangar(state)) return com.spaceconquest.engine.ship.StationServiceOrderProcessor
                .queueMarketRefuel(state, shipId, sourceBodyId, quantityKg, reactorFuelId);
        return ShipFueling.refuel(state, shipId, sourceBodyId, quantityKg, reactorFuelId);
    }

    private boolean scheduledAtHangar(GameState state) {
        return com.spaceconquest.engine.ship.StationServiceOrderProcessor.hasServiceBerth(state, shipId,
                com.spaceconquest.engine.ship.StationServiceOrder.ServiceType.MARKET_REFUEL);
    }

    @Override public boolean belongsTo(GameState state, String ownerType, String ownerId) {
        return InvestmentOrderPurchaseQuote.belongsToShip(state, shipId, ownerType, ownerId);
    }
}
