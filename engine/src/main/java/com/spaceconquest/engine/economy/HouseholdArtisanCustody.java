package com.spaceconquest.engine.economy;

import java.util.HashMap;
import java.util.Map;

/** Moves artisan-owned household stocks with workers entering the shared Artisan profession group. */
final class HouseholdArtisanCustody {
    record Allocation(Map<String, HouseholdArtisanInventory> artisanInputsByRace,
                      Map<String, HouseholdFoodPantry> artisanFoodByRace,
                      Map<String, Map<String, Long>> artisanActivitiesByRace,
                      Map<String, HouseholdArtisanInventory> transferredInputsByRaceProfession,
                      Map<String, HouseholdFoodPantry> transferredFoodByRaceProfession,
                      Map<String, Map<String, Long>> transferredActivitiesByRaceProfession,
                      Map<String, HouseholdArtisanInventory> sourceInputsByHousehold,
                      Map<String, HouseholdFoodPantry> sourceFoodByHousehold,
                      Map<String, Map<String, Long>> sourceActivitiesByHousehold) {
        Allocation {
            artisanInputsByRace = Map.copyOf(artisanInputsByRace);
            artisanFoodByRace = Map.copyOf(artisanFoodByRace);
            artisanActivitiesByRace = immutableNested(artisanActivitiesByRace);
            transferredInputsByRaceProfession = Map.copyOf(transferredInputsByRaceProfession);
            transferredFoodByRaceProfession = Map.copyOf(transferredFoodByRaceProfession);
            transferredActivitiesByRaceProfession = immutableNested(transferredActivitiesByRaceProfession);
            sourceInputsByHousehold = Map.copyOf(sourceInputsByHousehold);
            sourceFoodByHousehold = Map.copyOf(sourceFoodByHousehold);
            sourceActivitiesByHousehold = immutableNested(sourceActivitiesByHousehold);
        }
    }

    private HouseholdArtisanCustody() {}

    static Allocation allocate(String bodyId, Map<String, HouseholdAccount> previous,
                               Map<String, Long> entrantsByRaceProfession,
                               Map<String, Long> exitsByRaceProfession) {
        var transfers = new Transfers(bodyId, entrantsByRaceProfession, exitsByRaceProfession);
        previous.values().forEach(transfers::moveEntrantShare);
        previous.values().forEach(transfers::moveExitShare);
        return transfers.result();
    }

    private static final class Transfers {
        private final String bodyId;
        private final Map<String, Long> entrants;
        private final Map<String, Long> exits;
        private final Map<String, Map<String, Double>> artisanInputs = new HashMap<>();
        private final Map<String, Map<String, Double>> artisanFood = new HashMap<>();
        private final Map<String, Double> artisanLand = new HashMap<>();
        private final Map<String, Map<String, Long>> artisanActivities = new HashMap<>();
        private final Map<String, Map<String, Double>> transferredInputs = new HashMap<>();
        private final Map<String, Map<String, Double>> transferredFood = new HashMap<>();
        private final Map<String, Map<String, Long>> transferredActivities = new HashMap<>();
        private final Map<String, Double> transferredLand = new HashMap<>();
        private final Map<String, HouseholdArtisanInventory> sourceInputs = new HashMap<>();
        private final Map<String, HouseholdFoodPantry> sourceFood = new HashMap<>();
        private final Map<String, Map<String, Long>> sourceActivities = new HashMap<>();

        private Transfers(String bodyId, Map<String, Long> entrants, Map<String, Long> exits) {
            this.bodyId = bodyId;
            this.entrants = entrants;
            this.exits = exits;
        }

        private void moveEntrantShare(HouseholdAccount account) {
            if (!bodyId.equals(account.bodyId()) || "artisan".equals(account.professionId())) return;
            long entrantsForGroup = entrants.getOrDefault(account.raceId() + "/" + account.professionId()
                    + "/" + account.incomeStratum(), 0L);
            long activeArtisans = activityTotal(account);
            if (entrantsForGroup <= 0 || activeArtisans <= 0) return;
            double share = Math.clamp((double) entrantsForGroup / activeArtisans, 0.0, 1.0);
            String raceId = account.raceId();
            Map<String, Double> movedInputs = split(account.artisanInventory().stockKg(), share);
            Map<String, Double> movedFood = split(account.foodPantry().stockKg(), share);
            mergeMass(artisanInputs, raceId, movedInputs);
            mergeMass(artisanFood, raceId, movedFood);
            artisanLand.merge(raceId, account.artisanInventory().farmlandHectares() * share, Double::sum);
            Map<String, Long> movedActivities = proportionalCounts(account.employment().artisanActivityWorkers(), share);
            mergeCounts(artisanActivities, raceId, movedActivities);
            sourceActivities.put(account.key(), subtract(account.employment().artisanActivityWorkers(), movedActivities));
            sourceInputs.put(account.key(), new HouseholdArtisanInventory(
                    remainder(account.artisanInventory().stockKg(), movedInputs),
                    account.artisanInventory().farmlandHectares() * (1.0 - share)));
            sourceFood.put(account.key(), new HouseholdFoodPantry(remainder(account.foodPantry().stockKg(), movedFood)));
        }

        private long activityTotal(HouseholdAccount account) {
            return account.employment().artisanActivityWorkers().values().stream().mapToLong(Long::longValue).sum();
        }

        private void moveExitShare(HouseholdAccount account) {
            if (!bodyId.equals(account.bodyId()) || !"artisan".equals(account.professionId())) return;
            String raceId = account.raceId();
            String sourcePrefix = raceId + "/" + account.incomeStratum() + "/";
            Map<String, Long> raceExits = exits.entrySet().stream()
                    .filter(entry -> entry.getKey().startsWith(sourcePrefix))
                    .collect(java.util.stream.Collectors.toMap(entry -> exitDestination(entry.getKey()),
                            Map.Entry::getValue, Long::sum));
            long totalExits = raceExits.values().stream().mapToLong(Long::longValue).sum();
            if (totalExits <= 0 || account.employment().workingAge() <= 0) return;
            double share = Math.clamp((double) totalExits / account.employment().workingAge(), 0.0, 1.0);
            Map<String, Double> movedInputs = split(account.artisanInventory().stockKg(), share);
            Map<String, Double> movedFood = split(account.foodPantry().stockKg(), share);
            Map<String, Long> movedActivities = proportionalCounts(account.employment().artisanActivityWorkers(), share);
            distributeExitMaterials(raceExits, totalExits, account, movedInputs, movedFood, movedActivities, share);
            sourceActivities.put(account.key(), subtract(account.employment().artisanActivityWorkers(), movedActivities));
            sourceInputs.put(account.key(), new HouseholdArtisanInventory(
                    remainder(account.artisanInventory().stockKg(), movedInputs),
                    account.artisanInventory().farmlandHectares() * (1.0 - share)));
            sourceFood.put(account.key(), new HouseholdFoodPantry(remainder(account.foodPantry().stockKg(), movedFood)));
        }

        private String exitDestination(String exitKey) {
            String[] parts = exitKey.split("/", 4);
            if (parts.length != 4) return exitKey;
            return parts[0] + "/" + parts[2] + "/" + parts[3];
        }

        private void distributeExitMaterials(Map<String, Long> raceExits, long totalExits,
                HouseholdAccount account, Map<String, Double> movedInputs, Map<String, Double> movedFood,
                Map<String, Long> movedActivities, double share) {
            var activitiesByDestination = distributeActivities(movedActivities, raceExits);
            raceExits.forEach((destination, destinationWorkers) -> {
                double destinationShare = (double) destinationWorkers / totalExits;
                mergeMass(transferredInputs, destination, scale(movedInputs, destinationShare));
                mergeMass(transferredFood, destination, scale(movedFood, destinationShare));
                mergeCounts(transferredActivities, destination,
                        activitiesByDestination.getOrDefault(destination, Map.of()));
                transferredLand.merge(destination, account.artisanInventory().farmlandHectares()
                        * share * destinationShare, Double::sum);
            });
        }

        private Allocation result() {
            Map<String, HouseholdArtisanInventory> pooledInputs = new HashMap<>();
            artisanInputs.forEach((race, stock) -> pooledInputs.put(race,
                    new HouseholdArtisanInventory(stock, artisanLand.getOrDefault(race, 0.0))));
            Map<String, HouseholdFoodPantry> pooledFood = new HashMap<>();
            artisanFood.forEach((race, stock) -> pooledFood.put(race, new HouseholdFoodPantry(stock)));
            Map<String, HouseholdArtisanInventory> destinationInputs = new HashMap<>();
            transferredInputs.forEach((key, stock) -> destinationInputs.put(key,
                    new HouseholdArtisanInventory(stock, transferredLand.getOrDefault(key, 0.0))));
            Map<String, HouseholdFoodPantry> destinationFood = new HashMap<>();
            transferredFood.forEach((key, stock) -> destinationFood.put(key, new HouseholdFoodPantry(stock)));
            return new Allocation(pooledInputs, pooledFood, artisanActivities, destinationInputs,
                    destinationFood, transferredActivities, sourceInputs, sourceFood, sourceActivities);
        }

        private void mergeMass(Map<String, Map<String, Double>> destination, String key,
                               Map<String, Double> values) {
            values.forEach((material, amount) -> destination.computeIfAbsent(key, ignored -> new HashMap<>())
                    .merge(material, amount, Double::sum));
        }

        private void mergeCounts(Map<String, Map<String, Long>> destination, String key,
                                 Map<String, Long> values) {
            values.forEach((activity, count) -> destination.computeIfAbsent(key, ignored -> new HashMap<>())
                    .merge(activity, count, Long::sum));
        }

        private Map<String, Double> scale(Map<String, Double> values, double factor) {
            Map<String, Double> scaled = new HashMap<>();
            values.forEach((key, value) -> scaled.put(key, value * factor));
            return scaled;
        }
    }

    private static Map<String, Map<String, Long>> immutableNested(Map<String, Map<String, Long>> source) {
        Map<String, Map<String, Long>> copy = new HashMap<>();
        source.forEach((key, value) -> copy.put(key, Map.copyOf(value)));
        return Map.copyOf(copy);
    }

    private static Map<String, Long> proportionalCounts(Map<String, Long> counts, double share) {
        Map<String, Long> moved = new HashMap<>();
        long sourceTotal = counts.values().stream().mapToLong(Long::longValue).sum();
        long targetTotal = Math.min(sourceTotal, Math.round(sourceTotal * share));
        long assigned = 0;
        Map<String, Double> remainders = new HashMap<>();
        for (var entry : counts.entrySet()) {
            double exact = entry.getValue() * share;
            long whole = (long) Math.floor(exact);
            moved.put(entry.getKey(), whole);
            remainders.put(entry.getKey(), exact - whole);
            assigned += whole;
        }
        long remaining = targetTotal - assigned;
        for (String activity : remainders.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed()
                        .thenComparing(Map.Entry::getKey)).map(Map.Entry::getKey).toList()) {
            if (remaining <= 0) break;
            if (moved.getOrDefault(activity, 0L) >= counts.getOrDefault(activity, 0L)) continue;
            moved.merge(activity, 1L, Long::sum);
            remaining--;
        }
        moved.entrySet().removeIf(entry -> entry.getValue() <= 0);
        return Map.copyOf(moved);
    }

    private static Map<String, Long> subtract(Map<String, Long> source, Map<String, Long> moved) {
        Map<String, Long> remaining = new HashMap<>(source);
        moved.forEach((activity, workers) -> remaining.computeIfPresent(activity,
                (ignored, available) -> Math.max(0, available - workers)));
        remaining.entrySet().removeIf(entry -> entry.getValue() <= 0);
        return Map.copyOf(remaining);
    }

    private static Map<String, Map<String, Long>> distributeActivities(
            Map<String, Long> activities, Map<String, Long> destinationWeights) {
        long totalWeight = destinationWeights.values().stream().mapToLong(Long::longValue).sum();
        if (totalWeight <= 0) return Map.of();
        Map<String, Map<String, Long>> result = new HashMap<>();
        activities.forEach((activity, workers) -> {
            Map<String, Long> distribution = proportionalCounts(destinationWeights,
                    (double) workers / totalWeight);
            distribution.forEach((destination, count) -> result
                    .computeIfAbsent(destination, ignored -> new HashMap<>())
                    .put(activity, count));
        });
        return result;
    }

    private static Map<String, Double> split(Map<String, Double> stocks, double share) {
        Map<String, Double> moved = new HashMap<>();
        stocks.forEach((material, amount) -> {
            double quantity = amount * share;
            if (quantity > 0) moved.put(material, quantity);
        });
        return moved;
    }

    private static Map<String, Double> remainder(Map<String, Double> stocks, Map<String, Double> moved) {
        Map<String, Double> remaining = new HashMap<>(stocks);
        moved.forEach((material, amount) -> remaining.computeIfPresent(material,
                (ignored, available) -> Math.max(0.0, available - amount)));
        return remaining;
    }
}
