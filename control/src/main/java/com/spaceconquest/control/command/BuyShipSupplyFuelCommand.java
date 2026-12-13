package com.spaceconquest.control.command;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.ship.ShipSupplyStorage;
import com.spaceconquest.engine.ship.StationServiceOrder;
import com.spaceconquest.engine.ship.StationServiceOrderProcessor;
/** Purchases real hub stock into compatible dedicated supply compartments. */
public record BuyShipSupplyFuelCommand(String shipId, String bodyId, String materialId, double quantityKg)
        implements InvestmentOrderCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || bodyId == null || bodyId.isBlank() || materialId == null || materialId.isBlank()
                || !Double.isFinite(quantityKg) || quantityKg <= 0
                || !CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        if (StationServiceOrderProcessor.isDockedAtStation(state, shipId))
            return StationServiceOrderProcessor.canQueueSupplyRestock(state, shipId, bodyId,
                    java.util.Map.of(materialId, quantityKg));
        if (StationServiceOrderProcessor.hasServiceBerth(state, shipId, StationServiceOrder.ServiceType.SUPPLY_RESTOCK))
            return StationServiceOrderProcessor.canQueueSupplyRestock(state, shipId, bodyId,
                    java.util.Map.of(materialId, quantityKg));
        return ShipSupplyStorage.buy(state, shipId, bodyId, materialId, quantityKg) != state;
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        if (StationServiceOrderProcessor.isDockedAtStation(state, shipId))
            return StationServiceOrderProcessor.queueSupplyRestock(state, shipId, bodyId, materialId, quantityKg);
        if (StationServiceOrderProcessor.hasServiceBerth(state, shipId, StationServiceOrder.ServiceType.SUPPLY_RESTOCK))
            return StationServiceOrderProcessor.queueSupplyRestock(state, shipId, bodyId, materialId, quantityKg);
        return ShipSupplyStorage.buy(state, shipId, bodyId, materialId, quantityKg);
    }

    @Override public boolean belongsTo(GameState state, String ownerType, String ownerId) {
        if (state == null || ownerId == null) return false;
        var fleet = state == null ? null : com.spaceconquest.engine.ship.ShipMiningProcessor.fleet(state, shipId);
        var ship = fleet == null ? null : fleet.ships().stream().filter(item -> shipId.equals(item.id()))
                .findFirst().orElse(null);
        if (ship == null || !ownerId.equals(ship.ownerEntityId())) return false;
        return "EMPIRE".equals(ownerType)
                ? state.empires().stream().anyMatch(empire -> ownerId.equals(empire.id()))
                : "CORPORATION".equals(ownerType)
                && state.corporations().stream().anyMatch(corporation -> ownerId.equals(corporation.id()));
    }
}
