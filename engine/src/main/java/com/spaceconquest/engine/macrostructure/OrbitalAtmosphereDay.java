package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.ship.CabinAtmosphereState;

import java.util.HashMap;
import java.util.Map;

/** Daily cabin gas ledger for an orbital station, including local top-up and pressure checks. */
public final class OrbitalAtmosphereDay {
    private final Map<String, OrbitalAtmospherePolicy.ProfilePlan> plans;
    private final Map<String, CabinAtmosphereState> atmosphere = new HashMap<>();

    private OrbitalAtmosphereDay(Map<String, OrbitalAtmospherePolicy.ProfilePlan> plans,
                                 Map<String, CabinAtmosphereState> initial) {
        this.plans = plans;
        atmosphere.putAll(initial);
    }

    public static OrbitalAtmosphereDay begin(OrbitalStation station,
            Map<String, com.spaceconquest.engine.Race> races, Map<String, Double> localCargoKg) {
        var plans = OrbitalAtmospherePolicy.plans(station, station.populations(), races);
        var day = new OrbitalAtmosphereDay(plans, station.cabinAtmosphereByProfile());
        plans.forEach((profile, plan) -> {
            CabinAtmosphereState current = day.atmosphere.getOrDefault(profile, CabinAtmosphereState.empty());
            current = transfer(current, plan.refillTargetKg(), localCargoKg);
            current = current.leak(plan.dailyLeakageKg()).remainingAtmosphere();
            day.atmosphere.put(profile, transfer(current, plan.refillTargetKg(), localCargoKg));
        });
        return day;
    }

    /** Uses cabin gas for respiration first. Any shortage remains a normal locally supplied household need. */
    public Map<String, Double> consume(String profile, Map<String, Double> requirements,
                                       Map<String, Double> respirationNeedKg,
                                       Map<String, Double> localCargoKg) {
        var remaining = new HashMap<>(requirements);
        var current = atmosphere.getOrDefault(profile, CabinAtmosphereState.empty());
        var gases = new HashMap<>(current.gasKg());
        respirationNeedKg.forEach((gas, needed) -> {
            double used = Math.min(needed, gases.getOrDefault(gas, 0.0));
            if (used > 0) {
                double balance = gases.get(gas) - used;
                if (balance <= 1e-9) gases.remove(gas); else gases.put(gas, balance);
                double deficit = Math.max(0, remaining.getOrDefault(gas, 0.0) - used);
                if (deficit <= 1e-9) remaining.remove(gas); else remaining.put(gas, deficit);
            }
        });
        var updated = new CabinAtmosphereState(gases);
        var plan = plans.get(profile);
        if (plan != null) updated = transfer(updated, plan.refillTargetKg(), localCargoKg);
        atmosphere.put(profile, updated);
        return Map.copyOf(remaining);
    }

    public Map<String, Double> pressureDeficitKg(String profile) {
        var plan = plans.get(profile);
        if (plan == null || plan.minimumFraction() <= 0) return Map.of();
        var current = atmosphere.getOrDefault(profile, CabinAtmosphereState.empty()).gasKg();
        var deficits = new HashMap<String, Double>();
        plan.targetGasKg().forEach((gas, target) -> {
            double deficit = target * plan.minimumFraction() - current.getOrDefault(gas, 0.0);
            if (deficit > 1e-9) deficits.put(gas, deficit);
        });
        return Map.copyOf(deficits);
    }

    public Map<String, CabinAtmosphereState> snapshot() {
        return Map.copyOf(atmosphere);
    }

    public long profilePopulation(String profile) {
        var plan = plans.get(profile);
        return plan == null ? 0 : plan.residents();
    }

    private static CabinAtmosphereState transfer(CabinAtmosphereState current,
            Map<String, Double> target, Map<String, Double> cargo) {
        var result = current.replenish(target, cargo);
        cargo.clear();
        cargo.putAll(result.remainingCargoKg());
        return result.atmosphere();
    }
}
