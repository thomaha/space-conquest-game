package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;

/** Read-only battery charge and installed rate summary for station views. */
public record OrbitalBatteryStatus(double storedKwh, double capacityKwh,
                                   double chargeLimitKw, double dischargeLimitKw) {
    public static OrbitalBatteryStatus forStation(GameState state, OrbitalStation station) {
        if (station == null) return null;
        double capacity = station.modules().stream()
                .mapToDouble(com.spaceconquest.engine.macrostructure.StationModule::powerStorageCapacityKwh)
                .sum();
        var grid = state == null ? null : state.powerGrids().stream()
                .filter(item -> station.id().equals(item.entityId())).findFirst().orElse(null);
        if (capacity <= 0) return null;
        double stored = grid == null ? 0 : grid.currentStoredKwh();
        double chargeLimitKw = station.modules().stream().filter(com.spaceconquest.engine.macrostructure.StationModule::isOnline)
                .mapToDouble(com.spaceconquest.engine.macrostructure.StationModule::powerStorageChargeKw).sum();
        double dischargeLimitKw = station.modules().stream().filter(com.spaceconquest.engine.macrostructure.StationModule::isOnline)
                .mapToDouble(com.spaceconquest.engine.macrostructure.StationModule::powerStorageDischargeKw).sum();
        return new OrbitalBatteryStatus(Math.clamp(stored, 0, capacity), capacity, chargeLimitKw, dischargeLimitKw);
    }

    public String displayText() {
        return LocalizationCatalog.format("ui.stations.battery_status", storedKwh, capacityKwh,
                chargeLimitKw, dischargeLimitKw);
    }
}
