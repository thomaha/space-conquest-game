package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.StationCombatPowerDemand;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.SensorModuleCatalog;

/** Read-only estimate of station power demand with its installed combat systems active. */
public record OrbitalCombatPowerStatus(double projectedDemandKw, double generationKw,
                                       double requiredBatterySupportKw, double availableBatteryDischargeKw,
                                       double batteryUsedLastUpdateKwh,
                                       boolean emergencyPowerActive) {
    public static OrbitalCombatPowerStatus forStation(GameState state, OrbitalStation station) {
        if (station == null) return null;
        double offlineSupportKw = station.modules().stream().filter(module -> !module.isOnline())
                .mapToDouble(module -> isCombatSupport(module) ? module.powerDrawKw()
                        + (module.combatModule() == null ? 0 : StationCombatPowerDemand.moduleLoadKw(module)) : 0).sum();
        double projectedDemandKw = station.currentPowerDemandKw() + offlineSupportKw
                + StationCombatPowerDemand.activeLoadKw(station);
        if (projectedDemandKw <= station.currentPowerDemandKw() + 1e-9) return null;
        var grid = state == null ? null : state.powerGrids().stream()
                .filter(candidate -> station.id().equals(candidate.entityId()))
                .findFirst().orElse(null);
        double batteryUsed = grid == null ? 0 : grid.lastCombatBatteryDrawKwh();
        double combatEquipmentDischargeKw = com.spaceconquest.engine.ship.ShipPowerProfile.capture(
                station.modules().stream().filter(StationModule::isOnline).map(StationModule::combatModule)
                        .filter(java.util.Objects::nonNull).toList()).dischargeKw();
        double availableBatteryDischargeKw = combatEquipmentDischargeKw + station.modules().stream()
                .filter(StationModule::isOnline)
                .mapToDouble(StationModule::powerStorageDischargeKw).sum();
        return new OrbitalCombatPowerStatus(projectedDemandKw, station.currentPowerGenerationKw(),
                Math.max(0, projectedDemandKw - station.currentPowerGenerationKw()),
                availableBatteryDischargeKw, batteryUsed,
                grid != null && grid.isDeficitBrownoutActive());
    }

    public String displayText() {
        return LocalizationCatalog.format("ui.stations.combat_power_status", projectedDemandKw, generationKw,
                requiredBatterySupportKw, availableBatteryDischargeKw, batteryUsedLastUpdateKwh,
                LocalizationCatalog.text(emergencyPowerActive
                        ? "ui.stations.emergency_power.active" : "ui.stations.emergency_power.inactive"));
    }

    private static boolean isCombatSupport(StationModule module) {
        return module.combatModule() != null || SensorModuleCatalog.module(module.type()) != null;
    }
}
