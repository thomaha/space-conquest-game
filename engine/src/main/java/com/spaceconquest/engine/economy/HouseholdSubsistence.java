package com.spaceconquest.engine.economy;

import java.util.*;

/** Saved food/water coverage and severe-shortage exposure; quality foods never enter starvation. */
public record HouseholdSubsistence(Map<String, Double> requiredKg, Map<String, Double> unmetKg,
        double foodCoverage, double waterCoverage, double otherEssentialCoverage, int foodShortageDays, int waterShortageDays,
        long assessedTurn, long mortalityTurn, double fractionalDeaths, long deathsToday) {
    public HouseholdSubsistence {
        requiredKg = Map.copyOf(requiredKg); unmetKg = Map.copyOf(unmetKg);
        if (!fraction(foodCoverage) || !fraction(waterCoverage) || !fraction(otherEssentialCoverage)
                || foodShortageDays < 0 || waterShortageDays < 0 || !fraction(fractionalDeaths) || fractionalDeaths >= 1 || deathsToday < 0
                || !requiredKg.keySet().containsAll(unmetKg.keySet())
                || requiredKg.values().stream().anyMatch(v -> !Double.isFinite(v) || v < 0)
                || unmetKg.entrySet().stream().anyMatch(e -> !Double.isFinite(e.getValue()) || e.getValue() < 0))
            throw new IllegalArgumentException("Invalid household subsistence");
        for (var e : unmetKg.entrySet()) if (e.getValue() > requiredKg.get(e.getKey()))
            throw new IllegalArgumentException("Subsistence shortage exceeds requirement");
    }
    private static boolean fraction(double v) { return Double.isFinite(v) && v >= 0 && v <= 1; }
    public static HouseholdSubsistence healthy() { return new HouseholdSubsistence(Map.of(), Map.of(), 1, 1, 1, 0, 0, -1, -1, 0, 0); }
    public double coverage() { return Math.min(foodCoverage, waterCoverage); }
    /** Carries average exposure with local profession moves; newly born residents add no prior exposure. */
    public static HouseholdSubsistence history(String key, long count, Map<String, Long> counts, Map<String, HouseholdAccount> previous) {
        var old = previous.get(key); var base = old == null ? healthy() : old.wellbeing().subsistence();
        long retained = old == null ? 0 : Math.min(count, old.headcount());
        if (retained == count || count == 0) return base;
        String prefix = key.substring(0, key.lastIndexOf('/') + 1);
        double leaving = 0, entering = 0, foodExposure = 0, waterExposure = 0;
        long lastDay = base.assessedTurn();
        for (var account : previous.values()) {
            if (!account.key().startsWith(prefix)) continue;
            long moved = Math.max(0, account.headcount() - counts.getOrDefault(account.key(), 0L));
            leaving += moved;
            foodExposure += moved * (double) account.wellbeing().subsistence().foodShortageDays();
            waterExposure += moved * (double) account.wellbeing().subsistence().waterShortageDays();
            lastDay = Math.max(lastDay, account.wellbeing().subsistence().assessedTurn());
        }
        for (var entry : counts.entrySet()) if (entry.getKey().startsWith(prefix)) {
            var before = previous.get(entry.getKey());
            entering += Math.max(0, entry.getValue() - (before == null ? 0 : before.headcount()));
        }
        double share = leaving <= 0 ? 0 : (count - retained) / Math.max(leaving, entering);
        int foodDays = (int) Math.floor((retained * (double) base.foodShortageDays() + foodExposure * share) / count);
        int waterDays = (int) Math.floor((retained * (double) base.waterShortageDays() + waterExposure * share) / count);
        return new HouseholdSubsistence(base.requiredKg(), base.unmetKg(), base.foodCoverage(), base.waterCoverage(), base.otherEssentialCoverage(),
                foodDays, waterDays, lastDay, base.mortalityTurn(), base.fractionalDeaths(), base.deathsToday());
    }
    public HouseholdSubsistence assess(long turn, Map<String, Double> required, Map<String, Double> unmet) {
        if (turn <= assessedTurn) return this;
        var policy = HouseholdNeedsPolicy.load(); var needs = policy.subsistence(required);
        var missing = new TreeMap<String, Double>();
        needs.forEach((id, kg) -> { double gap = Math.min(kg, unmet.getOrDefault(id, 0.0)); if (gap > 0) missing.put(id, gap); });
        double food = 1, water = 1, other = 1;
        for (var e : required.entrySet()) {
            double coverage = e.getValue() <= 0 ? 1 : Math.clamp(1 - unmet.getOrDefault(e.getKey(), 0.0) / e.getValue(), 0, 1);
            if (policy.waterMaterialId().equals(e.getKey())) water = Math.min(water, coverage);
            else if (policy.nutrientMaterials().contains(e.getKey())) food = Math.min(food, coverage);
            else other = Math.min(other, coverage);
        }
        double severe = policy.mortality().severeCoverageThreshold();
        return new HouseholdSubsistence(needs, missing, food, water, other,
                food < severe ? foodShortageDays + 1 : 0, water < severe ? waterShortageDays + 1 : 0,
                turn, mortalityTurn, fractionalDeaths, 0);
    }
    public HouseholdSubsistence withRequiredHousingCoverage(double coverage) {
        if (!fraction(coverage)) throw new IllegalArgumentException("Invalid required housing coverage");
        return new HouseholdSubsistence(requiredKg, unmetKg, foodCoverage, waterCoverage,
                Math.min(otherEssentialCoverage, coverage), foodShortageDays, waterShortageDays,
                assessedTurn, mortalityTurn, fractionalDeaths, deathsToday);
    }
    public HouseholdSubsistence settleMortality(long turn, long people) {
        if (turn != assessedTurn || turn <= mortalityTurn) return this;
        var p = HouseholdNeedsPolicy.load().mortality(); double severity = p.severeCoverageThreshold();
        double foodRate = foodShortageDays > p.foodGraceDays() ? Math.max(0, 1 - foodCoverage / severity) * p.foodDailyDeathFraction() : 0;
        double waterRate = waterShortageDays > p.waterGraceDays() ? Math.max(0, 1 - waterCoverage / severity) * p.waterDailyDeathFraction() : 0;
        double expected = Math.max(0, people) * Math.max(foodRate, waterRate) + fractionalDeaths;
        long deaths = Math.min(Math.max(0, people), (long) Math.floor(expected));
        return new HouseholdSubsistence(requiredKg, unmetKg, foodCoverage, waterCoverage, otherEssentialCoverage,
                foodShortageDays, waterShortageDays, assessedTurn, turn, people <= deaths ? 0 : expected - deaths, deaths);
    }
}
