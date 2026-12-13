package com.spaceconquest.engine.ecology;

/** Persistent renewable biomass on a body, distinct from geological deposits. */
public record WildResourceStock(String id, String bodyId, String resourceId, double biomassKg,
                                double carryingCapacityKg, double dailyGrowthRate,
                                double dailyHarvestLimitFraction, double dailyHarvestRemainingKg,
                                long lastUpdatedTurn, int artisanSeasonStartDay, int artisanSeasonDays) {
    public WildResourceStock(String id, String bodyId, String resourceId, double biomassKg,
            double carryingCapacityKg, double dailyGrowthRate, double dailyHarvestLimitFraction,
            double dailyHarvestRemainingKg, long lastUpdatedTurn) {
        this(id, bodyId, resourceId, biomassKg, carryingCapacityKg, dailyGrowthRate,
                dailyHarvestLimitFraction, dailyHarvestRemainingKg, lastUpdatedTurn, 0, 365);
    }

    public WildResourceStock {
        biomassKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(biomassKg);
        carryingCapacityKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(carryingCapacityKg);
        dailyHarvestRemainingKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(dailyHarvestRemainingKg);
        if (id == null || id.isBlank() || bodyId == null || bodyId.isBlank()
                || resourceId == null || resourceId.isBlank()
                || !Double.isFinite(biomassKg) || biomassKg < 0
                || !Double.isFinite(carryingCapacityKg) || carryingCapacityKg <= 0
                || biomassKg > carryingCapacityKg
                || !fraction(dailyGrowthRate) || !fraction(dailyHarvestLimitFraction)
                || !Double.isFinite(dailyHarvestRemainingKg) || dailyHarvestRemainingKg < 0
                || dailyHarvestRemainingKg > biomassKg
                || lastUpdatedTurn < 0 || artisanSeasonStartDay < 0 || artisanSeasonStartDay >= 365
                || artisanSeasonDays < 1 || artisanSeasonDays > 365)
            throw new IllegalArgumentException("Invalid renewable wild resource stock");
    }

    public WildResourceStock advanceToTurn(long turn) {
        if (turn <= lastUpdatedTurn) return this;
        double biomass = biomassKg;
        for (long day = lastUpdatedTurn; day < turn; day++) {
            double unfilledFraction = Math.max(0, 1.0 - biomass / carryingCapacityKg);
            biomass = Math.min(carryingCapacityKg,
                    biomass + dailyGrowthRate * biomass * unfilledFraction);
        }
        return new WildResourceStock(id, bodyId, resourceId, biomass, carryingCapacityKg,
                dailyGrowthRate, dailyHarvestLimitFraction, biomass * dailyHarvestLimitFraction, turn,
                artisanSeasonStartDay, artisanSeasonDays);
    }

    public Harvest harvest(double requestedKg) {
        if (!Double.isFinite(requestedKg) || requestedKg < 0)
            throw new IllegalArgumentException("Harvest request must be finite and non-negative");
        double harvested = Math.min(requestedKg, Math.min(biomassKg, dailyHarvestRemainingKg));
        return new Harvest(new WildResourceStock(id, bodyId, resourceId, biomassKg - harvested,
                carryingCapacityKg, dailyGrowthRate, dailyHarvestLimitFraction,
                dailyHarvestRemainingKg - harvested, lastUpdatedTurn, artisanSeasonStartDay,
                artisanSeasonDays), harvested);
    }

    public boolean artisanFishingOpen(long turn) {
        int dayOfYear = Math.floorMod(turn, 365);
        return Math.floorMod(dayOfYear - artisanSeasonStartDay, 365) < artisanSeasonDays;
    }

    private static boolean fraction(double value) {
        return Double.isFinite(value) && value >= 0 && value <= 1;
    }

    public record Harvest(WildResourceStock remainingStock, double harvestedKg) {}
}
