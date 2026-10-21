package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import java.util.*;

/** Composition counterpart to already validated bulk and cash transactions. */
public final class OreTransfers {
    private OreTransfers() {}
    public static OreInventory fromHub(CommercialHub hub, Map<String, Double> amounts) {
        var result = OreInventory.empty();
        for (var item : amounts.entrySet()) {
            var order = hub.activeOrders().get(item.getKey());
            if (order != null && !order.oreInventory().lots().isEmpty())
                result = result.plus(order.oreInventory().take(item.getKey(), item.getValue(), order.supplyKg()));
        }
        return result;
    }
    public static OreInventory fromBody(GameState state, String body, Map<String, Double> amounts) {
        var hub = state.commercialHubs().stream().filter(h -> body.equals(h.entityId())).findFirst().orElse(null);
        return hub == null ? OreInventory.empty() : fromHub(hub, amounts);
    }
    public static GameState addToHub(GameState state, String hubId, OreInventory incoming) {
        if (incoming.lots().isEmpty()) return state;
        return state.withCommercialHubs(state.commercialHubs().stream().map(h -> {
            if (!h.id().equals(hubId)) return h;
            var orders = new HashMap<>(h.activeOrders());
            incoming.lots().stream().map(OreLot::materialId).distinct().forEach(id -> {
                var order = orders.get(id);
                var stock = new OreInventory(incoming.lots().stream().filter(l -> l.materialId().equals(id)).toList());
                orders.put(id, com.spaceconquest.engine.market.OrePricing.withIncoming(order, stock, h));
            });
            return h.withInventory(state.turn(), h.currentStoredWeightKg(), orders);
        }).toList());
    }
    public static GameState addToShip(GameState state, String shipId, OreInventory incoming) {
        if (incoming.lots().isEmpty()) return state;
        return state.withFleets(state.fleets().stream().map(f -> f.withShips(f.ships().stream().map(s ->
                s.id().equals(shipId) ? s.withOreInventory(s.oreInventory().plus(incoming)) : s).toList())).toList());
    }
}
