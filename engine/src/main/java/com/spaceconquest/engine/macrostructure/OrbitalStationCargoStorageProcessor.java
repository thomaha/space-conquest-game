package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.market.OrePricing;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Automatically moves received station cargo into external ware storage. */
public final class OrbitalStationCargoStorageProcessor {
    private static final double EPSILON = 1e-8;

    public GameState storeCargo(GameState state) {
        var hubs = new HashMap<String, CommercialHub>();
        state.commercialHubs().forEach(hub -> hubs.put(hub.entityId(), hub));
        var stations = new ArrayList<OrbitalStation>();
        for (OrbitalStation station : state.orbitalStations()) {
            CommercialHub hub = hubs.get(station.id());
            if (hub == null || station.marketStorageCapacityKg() <= EPSILON
                    || station.storedCargoKg().isEmpty()) {
                stations.add(station);
                continue;
            }
            StoreResult result = storeAtStation(state.turn(), station, hub);
            stations.add(result.station());
            hubs.put(result.hub().entityId(), result.hub());
        }
        return state.toBuilder().orbitalStations(List.copyOf(stations))
                .commercialHubs(state.commercialHubs().stream()
                        .map(hub -> hubs.getOrDefault(hub.entityId(), hub)).toList()).build();
    }

    private StoreResult storeAtStation(long turn, OrbitalStation station, CommercialHub hub) {
        OrbitalStation updated = station;
        CommercialHub warehouse = hub;
        double marketCapacity = Math.min(hub.storageCapacityKg(), station.marketStorageCapacityKg());
        double remaining = Math.max(0, marketCapacity - hub.currentStoredWeightKg());
        var materials = station.storedCargoKg().keySet().stream().sorted().toList();
        for (String material : materials) {
            if (remaining <= EPSILON) break;
            double cargoKg = updated.storedCargoKg().getOrDefault(material, 0.0);
            double amount = Math.min(remaining, cargoKg);
            if (amount <= EPSILON) continue;
            double trackedKg = updated.storedOreInventory().massKg(material);
            OreInventory moved = trackedKg <= EPSILON ? OreInventory.empty()
                    : updated.storedOreInventory().take(material, amount, cargoKg);
            updated = updated.removeCargo(material, amount);
            warehouse = addToWarehouse(turn, warehouse, material, amount, moved);
            remaining -= amount;
        }
        return new StoreResult(updated, warehouse);
    }

    private CommercialHub addToWarehouse(long turn, CommercialHub hub, String material,
                                         double amount, OreInventory incoming) {
        var orders = new HashMap<>(hub.activeOrders());
        MarketOrder previous = orders.get(material);
        double supply = previous == null ? 0 : previous.supplyKg();
        double demand = previous == null ? 0 : previous.demandKg();
        double price = previous == null ? com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(material)
                : previous.pricePerKg();
        double shortage = previous == null ? 0 : previous.shortcomingScore();
        OreInventory priorOre = previous == null ? OreInventory.empty() : previous.oreInventory();
        MarketOrder incremented = new MarketOrder(material, supply + amount, demand, price, shortage, priorOre);
        orders.put(material, OrePricing.withIncoming(incremented, incoming, hub));
        return hub.withInventory(turn, hub.currentStoredWeightKg() + amount, orders);
    }

    private record StoreResult(OrbitalStation station, CommercialHub hub) {}
}
