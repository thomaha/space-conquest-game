package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.PowerGridState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;

/** Shared daily estimate of station power available to optional service and industrial work. */
public final class StationPowerAvailability {
    private static final double HOURS_PER_DAY = 24.0;

    private StationPowerAvailability() {}

    public static double operatingFraction(GameState state, OrbitalStation station) {
        if (state == null || station == null || !station.isOperational()) return 0;
        PowerGridState grid = state.powerGrids().stream()
                .filter(item -> station.id().equals(item.entityId())).findFirst().orElse(null);
        if (grid != null && grid.combatIndustrySuspended()) return 0;
        double generation = grid == null ? station.currentPowerGenerationKw() : grid.totalGenerationKw();
        double demand = grid == null ? station.currentPowerDemandKw() : grid.totalDemandKw();
        if (demand <= 1e-9) return 1;
        double batteryKw = station.modules().stream().filter(StationModule::isOnline)
                .mapToDouble(StationModule::powerStorageDischargeKw).sum();
        double storedKwh = grid == null ? 0 : Math.max(0, grid.currentStoredKwh());
        double availableKw = Math.max(0, generation)
                + Math.min(batteryKw, storedKwh / HOURS_PER_DAY);
        return Math.clamp(availableKw / demand, 0, 1);
    }
}
