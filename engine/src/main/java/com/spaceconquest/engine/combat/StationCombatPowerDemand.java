package com.spaceconquest.engine.combat;

import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;

/** Shared estimate of the additional electrical load when station combat systems operate at rated activity. */
public final class StationCombatPowerDemand {
    private StationCombatPowerDemand() {}

    public static double moduleLoadKw(StationModule module) {
        if (module == null || module.combatModule() == null) return 0;
        var combat = module.combatModule();
        var stats = combat.operationalStats();
        double weaponAndPointDefenseKwh = stats.getOrDefault("weaponSalvoKwh", 0.0)
                + stats.getOrDefault("pointDefenseCapacity", 0.0)
                * stats.getOrDefault("pointDefenseShotKwh", 0.0);
        double shieldRechargeKw = stats.getOrDefault("shieldRechargePointsPerHour", 0.0)
                * stats.getOrDefault("shieldRechargeKwhPerPoint", 0.0);
        return Math.max(0, combat.powerDrawKw() - module.powerDrawKw())
                + weaponAndPointDefenseKwh * 60 + shieldRechargeKw;
    }

    public static double activeLoadKw(OrbitalStation station) {
        if (station == null) return 0;
        return station.modules().stream().filter(StationModule::isOnline)
                .mapToDouble(StationCombatPowerDemand::moduleLoadKw).sum();
    }
}
