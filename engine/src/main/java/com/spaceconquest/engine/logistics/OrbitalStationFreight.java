package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.macrostructure.OrbitalStation;

import java.util.HashMap;
import java.util.Map;

/** Connects station market offers to the station's separate physical cargo storage. */
public final class OrbitalStationFreight {
    private OrbitalStationFreight() {}

    public static void applyMarketStock(Map<String, MarketOrder> orders, String materialId,
                                        OrbitalStation station) {
        double stockKg = station.storedCargoKg().getOrDefault(materialId, 0.0);
        MarketOrder old = orders.get(materialId);
        double price = old == null ? com.spaceconquest.engine.market.MarketProcessor.basePricePerKg(materialId)
                : old.pricePerKg();
        double demand = old == null ? 0 : old.demandKg();
        double shortcoming = old == null ? 0 : old.shortcomingScore();
        OreInventory stock = station.storedOreInventory().take(materialId, stockKg, stockKg);
        orders.put(materialId, new MarketOrder(materialId, stockKg, demand, price, shortcoming, stock));
    }

    public static OrbitalStation remove(OrbitalStation station, String materialId, double quantityKg) {
        if (station == null) return null;
        return station.removeCargo(materialId, quantityKg);
    }

    public static OrbitalStation add(OrbitalStation station, String materialId, double quantityKg,
                                     OreInventory incomingOre) {
        if (station == null || quantityKg <= 0 || quantityKg > station.remainingCargoCapacityKg() + 1e-6)
            return station;
        Map<String, Double> cargo = new HashMap<>(station.storedCargoKg());
        cargo.merge(materialId, quantityKg, Double::sum);
        return station.withCargoAndOre(cargo, incomingOre);
    }

    public static OrbitalStation atHub(GameState state, CommercialHub hub) {
        if (state == null || hub == null) return null;
        return state.orbitalStations().stream().filter(station -> station.id().equals(hub.entityId())
                        && station.marketStorageCapacityKg() > 0)
                .findFirst().orElse(null);
    }

    public static GameState replace(GameState state, OrbitalStation updated) {
        if (state == null || updated == null) return state;
        var stations = state.orbitalStations().stream().map(station -> station.id().equals(updated.id())
                ? updated : station).toList();
        return state.toBuilder().orbitalStations(stations).build();
    }
}
