package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.PopulationProcessor;
import com.spaceconquest.engine.Race;
import com.spaceconquest.engine.RespirationPolicy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Shared data-driven daily food and water demand for conscious residents and passengers. */
public final class HouseholdProvisionPolicy {
    public record Reserve(String materialId, double stockKg, double dailyUseKg, double daysRemaining) {}

    private HouseholdProvisionPolicy() {}

    public static Map<String, Double> dailyRequirements(long residents, Race race) {
        return dailyRequirements(residents, race, false);
    }

    public static Map<String, Double> dailyRequirements(long residents, Race race, boolean orbitalWaterDemand) {
        if (race == null || residents <= 0) return Map.of();
        var daily = new java.util.HashMap<>(new PopulationProcessor()
                .calculateDailyNutrientRequirements(residents, race));
        RespirationPolicy.load().forRace(race).requiredKg(residents).forEach((material, amount) ->
                daily.computeIfPresent(material, (key, total) -> Math.max(0, total - amount)));
        daily.values().removeIf(amount -> amount <= 1e-9);
        var water = HouseholdWaterPolicy.load();
        double potableWater = orbitalWaterDemand ? water.requiredOrbitalKg(residents, race) : water.requiredKg(residents, race);
        if (potableWater > 0) daily.merge(water.potableMaterialId(), potableWater, Double::sum);
        return Map.copyOf(daily);
    }

    public static List<Reserve> resupplyStatus(Map<String, Double> cargoKg, long residents, Race race) {
        return resupplyStatus(cargoKg, residents, race, false);
    }

    public static List<Reserve> resupplyStatus(Map<String, Double> cargoKg, long residents, Race race,
                                               boolean orbitalWaterDemand) {
        if (cargoKg == null || race == null || residents <= 0) return List.of();
        List<Reserve> result = new ArrayList<>();
        dailyRequirements(residents, race, orbitalWaterDemand).entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            double stock = Math.max(0, cargoKg.getOrDefault(entry.getKey(), 0.0));
            result.add(new Reserve(entry.getKey(), stock, entry.getValue(), stock / entry.getValue()));
        });
        return List.copyOf(result);
    }
}
