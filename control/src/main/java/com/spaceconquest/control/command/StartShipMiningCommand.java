package com.spaceconquest.control.command;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.ship.*;

/** Starts mining a finite deposit or an ongoing asteroid-belt search at the ship's current site. */
public record StartShipMiningCommand(String ownerId, String shipId, String depositId, String preferredMaterialId) implements GameCommand {
    public StartShipMiningCommand(String ownerId, String shipId, String depositId) {
        this(ownerId, shipId, depositId, null);
    }

    public StartShipMiningCommand {
        preferredMaterialId = preferredMaterialId == null || preferredMaterialId.isBlank()
                ? null : preferredMaterialId.trim();
    }

    @Override public boolean validate(GameState state) {
        return state != null && ownerId != null && shipId != null && depositId != null && !ShipMiningProcessor.committed(state, shipId)
                && !hasSalvageOrderInFleet(state, shipId)
                && com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)
                && ShipMiningProcessor.problem(state, ownerId, shipId, depositId, preferredMaterialId) == null;
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var previous = state.shipMiningState().orders().get(shipId);
        return state.toBuilder().shipMiningState(state.shipMiningState().with(shipId, new ShipMiningOrder(ownerId, shipId, depositId,
                preferredMaterialId,
                previous == null ? -1 : previous.lastWorkedTurn(), previous == null ? 0 : previous.extractedKg(), "Queued"))).build();
    }

    private boolean hasSalvageOrderInFleet(GameState state, String shipId) {
        Fleet fleet = ShipMiningProcessor.fleet(state, shipId);
        return fleet == null || fleet.guardOrder() != null || fleet.escortOrder() != null || fleet.interceptOrder() != null
                || ShipRefitPlan.reserved(state, fleet)
                || fleet.ships().stream().anyMatch(ship -> state.shipSalvageOrders().stream()
                .anyMatch(order -> order.shipId().equals(ship.id())) || tradeCommitted(state, ship.id())
                || ShipReplacementPlan.committed(state, ship.id())
                || state.shipyardLedger().deployments().containsKey(ship.id())
                || !ship.supplyState().orders().isEmpty());
    }

    private boolean tradeCommitted(GameState state, String shipId) {
        return state.tradeRoutes().stream().filter(route -> route.isActive()
                        || !TradeRoute.LOADING.equals(route.phase()))
                .flatMap(route -> route.assignedFreighterIds().stream()).anyMatch(shipId::equals);
    }
}
