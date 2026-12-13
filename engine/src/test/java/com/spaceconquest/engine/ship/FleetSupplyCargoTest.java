package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class FleetSupplyCargoTest {
    private ShipDesign design(double capacity) {
        return new ShipDesign("cargo", "Cargo ship", "owner", ShipRole.CARGO_TRANSPORT, "steel", List.of(),
                "steel", 0, 1000, capacity, 0, 0, 1, 0, 0, true, false);
    }

    private ShipInstance ship(String id, String owner, Map<String, Double> cargo) {
        return new ShipInstance(id, "cargo", owner, 100, 0, 0, cargo);
    }

    @Test void transferMovesCarriedGoodsWithoutChangingTheirTotalOrCrossingOwners() {
        var supplier = ship("supply", "owner", Map.of("food_matrix", 80.0));
        var receiver = ship("freighter", "owner", Map.of("water", 10.0));

        var transfer = FleetSupplyCargo.transfer(GameState.builder().build(), supplier, receiver, design(100), "food_matrix", 30);

        assertNotNull(transfer);
        assertEquals(50, transfer.supplier().storedCargoKg().get("food_matrix"));
        assertEquals(30, transfer.receiver().storedCargoKg().get("food_matrix"));
        assertEquals(10, transfer.receiver().storedCargoKg().get("water"));
        assertEquals(90, mass(transfer.supplier()) + mass(transfer.receiver()), 1e-9);
        assertNull(FleetSupplyCargo.transfer(GameState.builder().build(), supplier,
                ship("foreign", "other", Map.of()), design(100), "food_matrix", 1));
    }

    @Test void transferRejectsInsufficientStockAndReceiverCapacity() {
        var supplier = ship("supply", "owner", Map.of("water", 12.0));
        assertNull(FleetSupplyCargo.transfer(GameState.builder().build(), supplier, ship("full", "owner", Map.of("steel", 95.0)),
                design(100), "water", 10));
        assertNull(FleetSupplyCargo.transfer(GameState.builder().build(), supplier, ship("receiver", "owner", Map.of()),
                design(100), "water", 13));
    }

    @Test void transferPreservesAssayedCargoOriginAndComposition() {
        var assay = new OreAssay(Map.of("iron", 80.0, "silica", 20.0));
        var supplier = ship("supply", "owner", Map.of("iron_ore", 80.0)).withOreInventory(
                new OreInventory(List.of(new OreLot("iron_ore", "deposit-7", 80, assay))));
        var receiver = ship("receiver", "owner", Map.of());

        var transfer = FleetSupplyCargo.transfer(GameState.builder().build(), supplier, receiver, design(100), "iron_ore", 30);

        assertNotNull(transfer);
        assertEquals(50, transfer.supplier().oreInventory().massKg("iron_ore"), 1e-9);
        assertEquals(30, transfer.receiver().oreInventory().massKg("iron_ore"), 1e-9);
        var delivered = transfer.receiver().oreInventory().lots().getFirst();
        assertEquals("deposit-7", delivered.originId());
        assertEquals(assay, delivered.assay());
    }

    @Test void committedMarketFreightCannotBeTransferredAsOwnerCargo() {
        var supplier = ship("supply", "owner", Map.of("food_matrix", 80.0));
        var receiver = ship("freighter", "owner", Map.of());
        var route = new com.spaceconquest.engine.logistics.TradeRoute("route", "Freight", "owner",
                "earth", "mars", "food_matrix", 1, 0, 100, List.of(supplier.id()), 0, true)
                .withLoadedCargo(60, 0);
        GameState state = GameState.builder().tradeRoutes(List.of(route)).build();

        assertNull(FleetSupplyCargo.transfer(state, supplier, receiver, design(100), "food_matrix", 30));
        assertNotNull(FleetSupplyCargo.transfer(state, supplier, receiver, design(100), "food_matrix", 20));
    }

    private static double mass(ShipInstance ship) {
        return ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum();
    }
}
