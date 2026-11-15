package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Moves locally delivered market fuel into orbital reactor tanks automatically. */
public final class OrbitalReactorFuelResupply {
    private static final double RESERVE_DAYS = 30.0;

    private OrbitalReactorFuelResupply() {}

    public static Map<String, Double> dailyFuelDemand(OrbitalStation station) {
        var demand = new HashMap<String, Double>();
        if (station == null || !station.isOperational()) return Map.of();
        station.modules().stream().filter(StationModule::isOnline)
                .filter(module -> module.powerFuelMaterialId() != null)
                .forEach(module -> {
                    double staffing = module.requiredWorkers() <= 0 ? 1.0 : Math.clamp(
                            (double) module.paidWorkers() / module.requiredWorkers(), 0.0, 1.0);
                    demand.merge(module.powerFuelMaterialId(), module.powerFuelKgPerDay() * staffing, Double::sum);
                });
        demand.values().removeIf(kg -> kg <= 0.0);
        return Map.copyOf(demand);
    }

    public static GameState transferDeliveredFuel(GameState state, long turn) {
        if (state == null) return state;
        var stations = new java.util.ArrayList<>(state.orbitalStations());
        var hubs = new java.util.ArrayList<>(state.commercialHubs());
        for (int stationIndex = 0; stationIndex < stations.size(); stationIndex++) {
            OrbitalStation station = stations.get(stationIndex);
            Map<String, Double> dailyDemand = dailyFuelDemand(station);
            if (dailyDemand.isEmpty() || station.remainingFuelStorageKg() <= 1e-9) continue;
            int hubIndex = indexOfHub(hubs, station.id());
            if (hubIndex < 0) continue;
            CommercialHub hub = hubs.get(hubIndex);
            var orders = new HashMap<>(hub.activeOrders());
            var deliveries = new HashMap<String, Double>();
            double tankRoom = station.remainingFuelStorageKg();
            for (var entry : dailyDemand.entrySet().stream().sorted(Map.Entry.comparingByKey()).toList()) {
                if (tankRoom <= 1e-9) break;
                double target = Math.min(station.fuelStorageCapacityKg(), entry.getValue() * RESERVE_DAYS);
                double tankNeed = Math.max(0.0, target - station.storedFuelKg().getOrDefault(entry.getKey(), 0.0));
                MarketOrder order = orders.get(entry.getKey());
                if (order == null || tankNeed <= 1e-9) continue;
                double moved = Math.min(tankRoom, Math.min(tankNeed, Math.max(0.0, order.supplyKg())));
                if (moved <= 1e-9) continue;
                deliveries.put(entry.getKey(), moved);
                orders.put(entry.getKey(), order.withSupply(order.supplyKg() - moved));
                tankRoom -= moved;
            }
            if (deliveries.isEmpty()) continue;
            station = station.addFuel(deliveries);
            stations.set(stationIndex, station);
            double movedKg = deliveries.values().stream().mapToDouble(Double::doubleValue).sum();
            hubs.set(hubIndex, hub.withInventory(turn, Math.max(0.0, hub.currentStoredWeightKg() - movedKg), orders));
        }
        return state.toBuilder().orbitalStations(stations).commercialHubs(hubs).build();
    }

    private static int indexOfHub(List<CommercialHub> hubs, String stationId) {
        for (int index = 0; index < hubs.size(); index++)
            if (stationId.equals(hubs.get(index).entityId())) return index;
        return -1;
    }
}
