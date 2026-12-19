package com.spaceconquest.engine.economy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.TreeMap;

/** Data-defined allocation of retained food output between household reserves and sale. */
public record ArtisanFoodReservePolicy(double householdReserveDays) {
    public record HarvestPlan(Map<String, Double> retainedForHouseholdKg,
                              Map<String, Double> retainedForProcessingKg,
                              Map<String, Double> saleableSurplusKg) {
        public HarvestPlan {
            retainedForHouseholdKg = Map.copyOf(retainedForHouseholdKg);
            retainedForProcessingKg = Map.copyOf(retainedForProcessingKg);
            saleableSurplusKg = Map.copyOf(saleableSurplusKg);
        }
    }

    public ArtisanFoodReservePolicy {
        if (!Double.isFinite(householdReserveDays) || householdReserveDays < 0)
            throw new IllegalArgumentException("Invalid artisan household food reserve period");
    }

    public static ArtisanFoodReservePolicy load() {
        return Loaded.VALUE;
    }

    private static final class Loaded {
        private static final ArtisanFoodReservePolicy VALUE = read();
    }

    private static ArtisanFoodReservePolicy read() {
        try (var input = ArtisanFoodReservePolicy.class.getResourceAsStream("/artisan_food_reserve_policy.json")) {
            if (input == null) throw new IOException("Missing artisan food reserve policy");
            return new ObjectMapper().readValue(input, ArtisanFoodReservePolicy.class);
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }

    /** Retains eligible output only until saved stock reaches its annual household target. */
    public double householdRetentionKg(double harvestKg, double dailyNeedKg,
                                      double existingStockKg, double maximumOutputShare) {
        if (!nonnegative(harvestKg) || !nonnegative(dailyNeedKg) || !nonnegative(existingStockKg)
                || !Double.isFinite(maximumOutputShare) || maximumOutputShare < 0 || maximumOutputShare > 1)
            throw new IllegalArgumentException("Invalid artisan household reserve inputs");
        double targetKg = dailyNeedKg * (householdReserveDays + 1.0);
        return Math.min(harvestKg * maximumOutputShare, Math.max(0, targetKg - existingStockKg));
    }

    /** Reserves daily household needs first, then only the processing inputs backed by real demand. */
    public HarvestPlan allocate(Map<String, Double> currentStockKg, Map<String, Double> harvestKg,
                                Map<String, Double> dailyHouseholdNeedKg,
                                Map<String, Double> processingInputDemandKg) {
        var stock = quantities(currentStockKg);
        var harvest = quantities(harvestKg);
        var householdNeeds = quantities(dailyHouseholdNeedKg);
        var processingNeeds = quantities(processingInputDemandKg);
        var household = new TreeMap<String, Double>();
        var processing = new TreeMap<String, Double>();
        var surplus = new TreeMap<String, Double>();
        var materials = new java.util.TreeSet<String>();
        materials.addAll(harvest.keySet());
        materials.addAll(householdNeeds.keySet());
        materials.addAll(processingNeeds.keySet());
        for (String material : materials) {
            double made = harvest.getOrDefault(material, 0.0);
            double available = stock.getOrDefault(material, 0.0) + made;
            double householdTarget = householdNeeds.getOrDefault(material, 0.0)
                    * (householdReserveDays + 1.0);
            double householdReserve = Math.min(made, Math.max(0, householdTarget - stock.getOrDefault(material, 0.0)));
            household.put(material, householdReserve);
            available -= householdReserve;
            double processingReserve = Math.min(available,
                    Math.max(0, processingNeeds.getOrDefault(material, 0.0) - Math.max(0, stock.getOrDefault(material, 0.0) - householdTarget)));
            processing.put(material, processingReserve);
            surplus.put(material, Math.max(0, made - householdReserve - processingReserve));
        }
        return new HarvestPlan(nonzero(household), nonzero(processing), nonzero(surplus));
    }

    private static Map<String, Double> quantities(Map<String, Double> values) {
        var result = new TreeMap<String, Double>();
        if (values != null) values.forEach((id, kg) -> {
            if (id == null || id.isBlank() || kg == null || !Double.isFinite(kg) || kg < 0)
                throw new IllegalArgumentException("Invalid artisan food reserve quantity");
            if (kg > 0) result.put(id, kg);
        });
        return result;
    }

    private static boolean nonnegative(double value) { return Double.isFinite(value) && value >= 0; }

    private static Map<String, Double> nonzero(Map<String, Double> values) {
        values.entrySet().removeIf(entry -> entry.getValue() <= 0);
        return Map.copyOf(values);
    }
}
