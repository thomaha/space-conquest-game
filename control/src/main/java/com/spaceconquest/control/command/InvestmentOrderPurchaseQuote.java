package com.spaceconquest.control.command;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.EconomicOwnership;

import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

/** Estimates a cash purchase by applying it to a disposable, temporarily funded snapshot. */
public final class InvestmentOrderPurchaseQuote {
    private static final double QUOTE_CASH_BUFFER = 1_000_000_000.0;

    private InvestmentOrderPurchaseQuote() {}

    public static OptionalDouble totalCost(GameState state, String borrowerType, String borrowerId,
                                           InvestmentOrderCommand purchase) {
        if (state == null || purchase == null || !purchase.belongsTo(state, borrowerType, borrowerId))
            return OptionalDouble.empty();
        double currentCash = EconomicOwnership.cash(state, borrowerId);
        double quoteCash = currentCash + QUOTE_CASH_BUFFER;
        if (!Double.isFinite(quoteCash)) return OptionalDouble.empty();
        GameState funded = withCash(state, borrowerType, borrowerId, quoteCash);
        if (!purchase.validate(funded)) return OptionalDouble.empty();
        GameState completed = purchase.apply(funded);
        double cost = quoteCash - EconomicOwnership.cash(completed, borrowerId);
        return completed == funded || !Double.isFinite(cost) || cost <= 0.0
                ? OptionalDouble.empty() : OptionalDouble.of(cost);
    }

    static GameState quoteFundedSnapshot(GameState state, String borrowerType, String borrowerId) {
        if (state == null) return null;
        double quoteCash = EconomicOwnership.cash(state, borrowerId) + QUOTE_CASH_BUFFER;
        return Double.isFinite(quoteCash) ? withCash(state, borrowerType, borrowerId, quoteCash) : null;
    }

    public static String shipOwner(GameState state, String shipId) {
        if (state == null || shipId == null) return null;
        var fleet = com.spaceconquest.engine.ship.ShipMiningProcessor.fleet(state, shipId);
        return fleet == null ? null : fleet.ships().stream().filter(ship -> shipId.equals(ship.id()))
                .map(com.spaceconquest.engine.ship.ShipInstance::ownerEntityId).findFirst().orElse(null);
    }

    public static String ownerType(GameState state, String ownerId) {
        if (state == null || ownerId == null) return null;
        if (state.empires().stream().anyMatch(empire -> ownerId.equals(empire.id()))) return "EMPIRE";
        return state.corporations().stream().anyMatch(corporation -> ownerId.equals(corporation.id()))
                ? "CORPORATION" : null;
    }

    public static boolean belongsToShip(GameState state, String shipId, String borrowerType, String borrowerId) {
        if (borrowerId == null || !borrowerId.equals(shipOwner(state, shipId))) return false;
        if ("EMPIRE".equals(borrowerType))
            return state.empires().stream().anyMatch(empire -> borrowerId.equals(empire.id()));
        return "CORPORATION".equals(borrowerType)
                && state.corporations().stream().anyMatch(corporation -> borrowerId.equals(corporation.id()));
    }

    private static GameState withCash(GameState state, String borrowerType, String borrowerId, double credits) {
        if ("EMPIRE".equals(borrowerType)) {
            List<Empire> empires = state.empires().stream().map(empire -> borrowerId.equals(empire.id())
                    ? new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(), credits,
                    empire.corporateTaxRate(), empire.controlledSystemIds(), empire.ministries(),
                    empire.systemGovernorAssignments(), empire.unlockedTechIds(), empire.activeShipDesignIds(),
                    empire.corporateInterestExpenseDeductibility()) : empire).toList();
            return state.withEmpires(empires);
        }
        List<Corporation> corporations = state.corporations().stream().map(corporation -> borrowerId.equals(corporation.id())
                ? new Corporation(corporation.id(), corporation.name(), corporation.empireId(),
                corporation.headquartersEntityId(), corporation.marketOrientation(), credits,
                corporation.ownedFacilityIds(), corporation.ownedShipIds(), corporation.claimedVeinIds(),
                corporation.controlledSystemIds()) : corporation).toList();
        return state.toBuilder().corporations(corporations).build();
    }
}
