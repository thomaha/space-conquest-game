package com.spaceconquest.engine.economy;

import java.util.Map;
import java.util.TreeMap;

/** Assigns full-day activity subgroups while their parent household account remains shared. */
public record ArtisanWorkdayAllocation(Map<String, Double> workerShareByActivity) {
    private static final double SHARE_TOLERANCE = 1e-9;

    public ArtisanWorkdayAllocation {
        if (workerShareByActivity == null || workerShareByActivity.isEmpty())
            throw new IllegalArgumentException("At least one artisan activity share is required");
        var shares = new TreeMap<String, Double>();
        double total = 0;
        for (var entry : workerShareByActivity.entrySet()) {
            String activity = entry.getKey();
            Double share = entry.getValue();
            if (activity == null || activity.isBlank() || share == null
                    || !Double.isFinite(share) || share < 0 || share > 1)
                throw new IllegalArgumentException("Invalid artisan activity worker share");
            shares.put(activity, share);
            total += share;
        }
        if (total > 1 + SHARE_TOLERANCE)
            throw new IllegalArgumentException("Artisan worker shares cannot exceed the available cohort");
        workerShareByActivity = Map.copyOf(shares);
    }

    /** Assigns whole workers by largest remainder so no worker is split across same-day activities. */
    public Map<String, Long> workersByActivity(long availableResidents) {
        if (availableResidents < 0) throw new IllegalArgumentException("Resident count cannot be negative");
        var result = new TreeMap<String, Long>();
        var remainders = new TreeMap<String, Double>();
        long assigned = 0;
        for (var entry : workerShareByActivity.entrySet()) {
            double exact = availableResidents * entry.getValue();
            long whole = (long) Math.floor(exact);
            result.put(entry.getKey(), whole);
            remainders.put(entry.getKey(), exact - whole);
            assigned += whole;
        }
        long unassigned = Math.min(availableResidents - assigned,
                Math.round(availableResidents * workerShareByActivity.values().stream()
                        .mapToDouble(Double::doubleValue).sum()) - assigned);
        for (String activity : remainders.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed()
                        .thenComparing(Map.Entry::getKey)).map(Map.Entry::getKey).toList()) {
            if (unassigned <= 0) break;
            result.merge(activity, 1L, Long::sum);
            unassigned--;
        }
        return Map.copyOf(result);
    }

    /** Fills eligible activity capacity by configured shares, redistributing workdays lost to caps. */
    public Map<String, Long> workersByActivity(long availableResidents, Map<String, Long> capacities) {
        if (availableResidents < 0 || capacities == null || capacities.values().stream()
                .anyMatch(capacity -> capacity == null || capacity < 0))
            throw new IllegalArgumentException("Invalid artisan activity capacities");
        var result = new TreeMap<String, Long>();
        workerShareByActivity.keySet().forEach(activity -> result.put(activity, 0L));
        var weights = workerShareByActivity.entrySet().stream()
                .filter(entry -> entry.getValue() > 0 && capacities.getOrDefault(entry.getKey(), 0L) > 0)
                .toList();
        if (availableResidents == 0 || weights.isEmpty()) return Map.copyOf(result);
        double minWeight = weights.stream().mapToDouble(Map.Entry::getValue).min().orElse(1);
        double low = 0;
        double high = availableResidents / minWeight;
        for (int i = 0; i < 64; i++) {
            double midpoint = (low + high) / 2;
            double assigned = weights.stream().mapToDouble(entry -> Math.min(
                    capacities.get(entry.getKey()), midpoint * entry.getValue())).sum();
            if (assigned < availableResidents) low = midpoint;
            else high = midpoint;
        }
        var remainders = new TreeMap<String, Double>();
        long assigned = 0;
        for (var entry : weights) {
            double exact = Math.min(capacities.get(entry.getKey()), high * entry.getValue());
            long whole = Math.min(capacities.get(entry.getKey()), (long) Math.floor(exact));
            result.put(entry.getKey(), whole);
            remainders.put(entry.getKey(), exact - whole);
            assigned += whole;
        }
        long remaining = Math.max(0, Math.min(availableResidents, totalCapacity(capacities)) - assigned);
        for (String activity : remainders.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed()
                        .thenComparing(Map.Entry::getKey)).map(Map.Entry::getKey).toList()) {
            if (remaining <= 0) break;
            if (result.get(activity) >= capacities.get(activity)) continue;
            result.merge(activity, 1L, Long::sum);
            remaining--;
        }
        return Map.copyOf(result);
    }

    private static long totalCapacity(Map<String, Long> capacities) {
        long total = 0;
        for (long capacity : capacities.values()) {
            if (Long.MAX_VALUE - total < capacity) return Long.MAX_VALUE;
            total += capacity;
        }
        return total;
    }

    /** Scales production workdays to the employed artisan count for employment reporting. */
    public static Map<String, Long> limitToWorkers(Map<String, Long> activityWorkers, long maximumWorkers) {
        if (activityWorkers == null || maximumWorkers < 0 || activityWorkers.values().stream()
                .anyMatch(workers -> workers == null || workers < 0))
            throw new IllegalArgumentException("Invalid artisan employment counts");
        var result = new TreeMap<String, Long>();
        long total = totalCapacity(activityWorkers);
        if (total <= maximumWorkers) {
            result.putAll(activityWorkers);
            return Map.copyOf(result);
        }
        if (maximumWorkers == 0 || total == 0) return Map.of();
        var remainders = new TreeMap<String, Double>();
        long assigned = 0;
        for (var entry : activityWorkers.entrySet()) {
            double exact = (double) entry.getValue() * maximumWorkers / total;
            long whole = (long) Math.floor(exact);
            result.put(entry.getKey(), whole);
            remainders.put(entry.getKey(), exact - whole);
            assigned += whole;
        }
        long remaining = maximumWorkers - assigned;
        for (String activity : remainders.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed()
                        .thenComparing(Map.Entry::getKey)).map(Map.Entry::getKey).toList()) {
            if (remaining <= 0) break;
            result.merge(activity, 1L, Long::sum);
            remaining--;
        }
        return Map.copyOf(result);
    }

    /** Combines activity subgroups under the same household cohort and workforce cap. */
    public static ArtisanWorkdayAllocation householdProduction(ArtisanFarmingPolicy farming,
                                                               ArtisanConsumerGoodsPolicy consumerGoods) {
        return householdProduction(farming, consumerGoods, ArtisanForestryPolicy.load());
    }

    public static ArtisanWorkdayAllocation householdProduction(ArtisanFarmingPolicy farming,
            ArtisanConsumerGoodsPolicy consumerGoods, ArtisanForestryPolicy forestry) {
        if (farming == null || consumerGoods == null || forestry == null)
            throw new IllegalArgumentException("Household artisan policies are required");
        var shares = new TreeMap<String, Double>();
        shares.put("farming", farming.farmerWorkerShare());
        for (var route : farming.foodProcessingRoutes())
            shares.put("food_processing:" + route.foodMaterialId(), route.workerShare());
        shares.put("consumer_goods", consumerGoods.consumerGoodsWorkerShare());
        shares.put("forestry", forestry.workerShare());
        return new ArtisanWorkdayAllocation(shares);
    }

    public static ArtisanWorkdayAllocation householdProduction(ArtisanFarmingPolicy farming,
            ArtisanConsumerGoodsPolicy consumerGoods, ArtisanForestryPolicy forestry,
            ArtisanMiningPolicy mining) {
        if (mining == null) throw new IllegalArgumentException("Household mining policy is required");
        var shares = new TreeMap<>(householdProduction(farming, consumerGoods, forestry)
                .workerShareByActivity());
        shares.put("mining", mining.workerShare());
        return new ArtisanWorkdayAllocation(shares);
    }

    public static ArtisanWorkdayAllocation mixedHousehold(ArtisanFarmingPolicy farming,
            ArtisanConsumerGoodsPolicy consumerGoods, ArtisanForestryPolicy forestry,
            ArtisanHuntingPolicy hunting, ArtisanMiningPolicy mining, ArtisanFishingPolicy fishing,
            boolean farmOpportunity, boolean forestOpportunity, boolean huntingOpportunity,
            boolean miningOpportunity, boolean fishingOpportunity) {
        var shares = new TreeMap<String, Double>();
        double fixed = farmOpportunity ? farming.farmerWorkerShare() : 0;
        shares.put("farming", farmOpportunity ? farming.farmerWorkerShare() : 0);
        for (var route : farming.foodProcessingRoutes()) {
            shares.put("food_processing:" + route.foodMaterialId(), route.workerShare());
            fixed += route.workerShare();
        }
        shares.put("consumer_goods", consumerGoods.consumerGoodsWorkerShare());
        fixed += consumerGoods.consumerGoodsWorkerShare();
        var flexible = new TreeMap<String, Double>();
        if (forestOpportunity) flexible.put("forestry", forestry.workerShare());
        if (huntingOpportunity) flexible.put("hunting", hunting.workerShare());
        if (miningOpportunity) flexible.put("mining", mining.workerShare());
        if (fishingOpportunity) flexible.put("fishing", fishing.workerShare());
        double flexibleTotal = flexible.values().stream().mapToDouble(Double::doubleValue).sum();
        double scale = flexibleTotal <= 0 ? 0 : Math.min(1, Math.max(0, 1 - fixed) / flexibleTotal);
        flexible.forEach((activity, share) -> shares.put(activity, share * scale));
        if (!shares.containsKey("forestry")) shares.put("forestry", 0.0);
        if (!shares.containsKey("hunting")) shares.put("hunting", 0.0);
        if (!shares.containsKey("mining")) shares.put("mining", 0.0);
        if (!shares.containsKey("fishing")) shares.put("fishing", 0.0);
        return new ArtisanWorkdayAllocation(shares);
    }

    public double workerShare(String activity) {
        return workerShareByActivity.getOrDefault(activity, 0.0);
    }

    public double unallocatedWorkerShare() {
        return Math.max(0, 1 - workerShareByActivity.values().stream().mapToDouble(Double::doubleValue).sum());
    }
}
