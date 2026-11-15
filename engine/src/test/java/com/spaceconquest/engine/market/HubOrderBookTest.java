package com.spaceconquest.engine.market;

import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.CommercialHub;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class HubOrderBookTest {
    @Test
    void oneMaterialUpdatesRemainImmutableAndVisibleAcrossCompaction() {
        MarketOrder initial = new MarketOrder("iron", 10, 2, 4, 0);
        Map<String, MarketOrder> original = Map.of("iron", initial, "water", new MarketOrder("water", 3, 0, 1, 0));
        Map<String, MarketOrder> oneUpdate = HubOrderBook.withOrder(original, "iron", initial.withSupply(9));

        assertEquals(initial, original.get("iron"));
        assertEquals(9, oneUpdate.get("iron").supplyKg());
        assertEquals(original.get("water"), oneUpdate.get("water"));
        assertEquals(2, oneUpdate.size());
        assertThrows(UnsupportedOperationException.class,
                () -> oneUpdate.put("copper", new MarketOrder("copper", 1, 0, 1, 0)));

        Map<String, MarketOrder> updated = oneUpdate;
        for (int i = 0; i < 200; i++) {
            updated = HubOrderBook.withOrder(updated, "iron", initial.withSupply(i));
        }
        assertEquals(199, updated.get("iron").supplyKg());
        assertEquals(2, updated.size());
        assertEquals(Map.of("iron", updated.get("iron"), "water", original.get("water")), updated);
    }

    @Test
    void replacingNewAndRemovingOrderUpdatesKeys() {
        Map<String, MarketOrder> withNew = HubOrderBook.withOrder(Map.of(), "nickel", new MarketOrder("nickel", 1, 0, 1, 0));
        assertTrue(withNew.containsKey("nickel"));
        assertEquals(1, withNew.size());

        Map<String, MarketOrder> removed = HubOrderBook.withOrder(withNew, "nickel", null);
        assertFalse(removed.containsKey("nickel"));
        assertNull(removed.get("nickel"));
        assertTrue(removed.isEmpty());
    }

    @Test
    void materialSpecificHubUpdateMatchesFullImmutableUpdate() {
        var iron = new MarketOrder("iron", 10, 2, 4, 0);
        var hub = new CommercialHub("hub", "earth", 0, 100, 13, 10,
                Map.of("iron", iron, "water", new MarketOrder("water", 3, 0, 1, 0)));
        var updatedIron = iron.withSupply(6);
        var fullOrders = new java.util.HashMap<>(hub.activeOrders());
        fullOrders.put("iron", updatedIron);

        var full = hub.withInventory(1, 9, fullOrders);
        var targeted = hub.withMaterialInventory(1, 9, "iron", updatedIron);
        assertEquals(full.activeOrders(), targeted.activeOrders());
        assertEquals(full.stockHistory(), targeted.stockHistory());
        assertEquals(full.currentStoredWeightKg(), targeted.currentStoredWeightKg());
    }

    @Test
    void overlaidHubOrdersRoundTripThroughJson() throws Exception {
        var hub = new CommercialHub("hub", "earth", 0, 100, 10, 10,
                Map.of("iron", new MarketOrder("iron", 10, 0, 4, 0)));
        var updated = hub.withMaterialInventory(1, 8, "iron", hub.activeOrders().get("iron").withSupply(8));
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();

        var restored = mapper.readValue(mapper.writeValueAsString(updated), CommercialHub.class);
        assertEquals(updated.activeOrders(), restored.activeOrders());
        assertEquals(updated.stockHistory(), restored.stockHistory());
    }
}
