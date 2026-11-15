package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.AsteroidMiningBase;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.MarketOrder;
import java.util.HashMap;

/** Assay-preserving access to privately owned asteroid-base stock for physical freight routes. */
public final class AsteroidBaseFreight {
    private AsteroidBaseFreight() {}

    static AsteroidMiningBase source(GameState state, String ownerId, String beltId) {
        var base = atBelt(state, beltId);
        return base != null && ownerId != null && ownerId.equals(base.ownerEntityId()) ? base : null;
    }

    static AsteroidMiningBase atBelt(GameState state, String beltId) {
        if (state == null || beltId == null) return null;
        return state.asteroidMiningBases().stream().filter(base -> beltId.equals(base.beltId())).findFirst().orElse(null);
    }

    static OreInventory take(AsteroidMiningBase base, String materialId, double quantityKg) {
        if (base == null || materialId == null || quantityKg <= 0
                || quantityKg > base.materialKg(materialId) + 1e-6) return OreInventory.empty();
        return base.oreInventory().take(materialId, quantityKg, base.materialKg(materialId));
    }

    public static void applyMarketStock(java.util.Map<String, MarketOrder> orders, String materialId,
                                        AsteroidMiningBase base) {
        var old = orders.get(materialId);
        double price = old == null ? com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(materialId) : old.pricePerKg();
        double demand = old == null ? 0 : old.demandKg();
        double shortcoming = old == null ? 0 : old.shortcomingScore();
        var stock = base.oreInventory().take(materialId, base.materialKg(materialId), base.materialKg(materialId));
        orders.put(materialId, new MarketOrder(materialId, base.materialKg(materialId), demand, price, shortcoming, stock));
    }

    static GameState remove(GameState state, AsteroidMiningBase base, String materialId, double quantityKg) {
        if (base == null) return state;
        var updated = state.asteroidMiningBases().stream().map(item -> item.id().equals(base.id())
                ? item.remove(materialId, quantityKg) : item).toList();
        var changed = state.toBuilder().asteroidMiningBases(updated).build();
        var remaining = updated.stream().filter(item -> item.id().equals(base.id())).findFirst().orElse(null);
        return remaining == null ? changed : refreshMarketStock(changed, remaining, materialId);
    }

    static GameState refreshMarketStock(GameState state, AsteroidMiningBase base, String materialId) {
        var hubs = state.commercialHubs().stream().map(hub -> {
            if (!base.beltId().equals(hub.entityId())) return hub;
            var orders = new HashMap<>(hub.activeOrders());
            applyMarketStock(orders, materialId, base);
            return new com.spaceconquest.engine.CommercialHub(hub.id(), hub.entityId(), hub.transactionTariffRate(),
                    hub.storageCapacityKg(), hub.currentStoredWeightKg(), hub.logisticsRangeUnits(), orders,
                    hub.stockTargets(), hub.stockHistory(), hub.reservedTradeFuel(), hub.transactionProfitMarginRate());
        }).toList();
        return state.withCommercialHubs(hubs);
    }
}
