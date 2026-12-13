package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;

import java.util.OptionalDouble;

/** Purchase-cost quote for a direct ship supply buy. */
public final class BuyShipSupplyFuelQuote {
    private BuyShipSupplyFuelQuote() {}

    public static OptionalDouble totalCost(GameState state, BuyShipSupplyFuelCommand command) {
        String ownerId = InvestmentOrderPurchaseQuote.shipOwner(state, command == null ? null : command.shipId());
        String ownerType = ownerType(state, ownerId);
        return InvestmentOrderPurchaseQuote.totalCost(state, ownerType, ownerId, command);
    }

    public static String ownerType(GameState state, String ownerId) {
        return InvestmentOrderPurchaseQuote.ownerType(state, ownerId);
    }
}
