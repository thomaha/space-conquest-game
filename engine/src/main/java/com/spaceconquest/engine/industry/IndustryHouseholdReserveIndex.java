package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.economy.HouseholdAccount;
import java.util.HashMap;
import java.util.Map;

/** Household stock and artisan counts indexed once for factory reserve calculations. */
final class IndustryHouseholdReserveIndex {
    record Totals(long residents, long artisanWorkers, Map<String, Double> foodKg,
                  Map<String, Double> artisanInputsKg) {
        private static final Totals EMPTY = new Totals(0, 0, Map.of(), Map.of());

        Totals {
            foodKg = Map.copyOf(foodKg);
            artisanInputsKg = Map.copyOf(artisanInputsKg);
        }
    }

    private record GroupKey(String bodyId, String professionId) {}

    private static final class MutableTotals {
        private long residents;
        private long artisanWorkers;
        private final Map<String, Double> foodKg = new HashMap<>();
        private final Map<String, Double> artisanInputsKg = new HashMap<>();

        private void add(HouseholdAccount household) {
            residents += household.headcount();
            artisanWorkers += household.employment().artisanWorkers();
            household.foodPantry().stockKg().forEach((id, kg) -> foodKg.merge(id, kg, Double::sum));
            household.artisanInventory().stockKg().forEach((id, kg) ->
                    artisanInputsKg.merge(id, kg, Double::sum));
        }

        private Totals freeze() {
            return new Totals(residents, artisanWorkers, foodKg, artisanInputsKg);
        }
    }

    private final Map<GroupKey, Totals> groups;

    private IndustryHouseholdReserveIndex(Map<GroupKey, Totals> groups) {
        this.groups = Map.copyOf(groups);
    }

    static IndustryHouseholdReserveIndex from(Iterable<HouseholdAccount> households) {
        var grouped = new HashMap<GroupKey, MutableTotals>();
        for (var household : households) {
            var key = new GroupKey(household.bodyId(), household.professionId());
            grouped.computeIfAbsent(key, ignored -> new MutableTotals()).add(household);
        }
        var totals = new HashMap<GroupKey, Totals>(grouped.size());
        grouped.forEach((key, value) -> totals.put(key, value.freeze()));
        return new IndustryHouseholdReserveIndex(totals);
    }

    Totals forGroup(String bodyId, String professionId) {
        return groups.getOrDefault(new GroupKey(bodyId, professionId), Totals.EMPTY);
    }
}
