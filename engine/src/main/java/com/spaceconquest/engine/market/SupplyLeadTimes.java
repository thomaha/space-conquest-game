package com.spaceconquest.engine.market;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.util.*;

/** Bounded local production schedules. Estimates reserve time, never inputs or guaranteed deliveries. */
public final class SupplyLeadTimes {
    private SupplyLeadTimes() {}
    public static Map<String, Double> local(GameState state, CommercialHub hub) {
        var facilities = state.industrialFacilities().stream().filter(f -> f.planetId().equals(hub.entityId())
                && hub.id().equals(state.facilityMarketHubIds().get(f.id()))).toList();
        var accountsByFacility = new HashMap<String, IndustryAccount>();
        state.industryAccounts().forEach(account -> accountsByFacility.putIfAbsent(account.facilityId(), account));
        return local(state, hub, facilities, accountsByFacility);
    }

    static Map<String, Double> local(GameState state, CommercialHub hub,
                                     List<IndustrialFacility> hubFacilities,
                                     Map<String, IndustryAccount> accountsByFacility) {
        var facilities = hubFacilities.stream().filter(f -> f.planetId().equals(hub.entityId())
                && hub.id().equals(state.facilityMarketHubIds().get(f.id())) && f.tier() > 0
                && !f.isUndergoingExpansion() && FacilityManufacturingCapacity.canOperate(state, f))
                .filter(f -> IndustryRecipeCatalog.isUnlocked(state, f)).toList();
        var times = new HashMap<String, Double>();
        // Eight upstream stages bound cycles and ordinary tick cost. Missing suppliers add no invented capability.
        for (int pass = 0; pass < 8; pass++) {
            var previous = times; var next = new HashMap<String, Double>();
            for (var facility : facilities) {
                var recipe = IndustryRecipeCatalog.forFacility(state, facility);
                if (recipe == null) continue;
                double upstream = recipe.inputsKg().keySet().stream().mapToDouble(id -> previous.getOrDefault(id, 0.0)).max().orElse(0);
                var account = accountsByFacility.get(facility.id());
                var growth = account == null ? FarmingState.empty() : account.farmingState();
                double own = recipe.farming() == null ? recipe.work() == null ? 1
                        : Math.max(1, recipe.work().minimumProcessingDays())
                        : growth.nextHarvestLeadDays(state.turn(), recipe.farming().growingDays());
                double upstreamLead = recipe.farming() != null && !growth.scheduledHarvestBatches().isEmpty()
                        ? 0 : upstream;
                double lead = Math.min(360, own + upstreamLead);
                recipe.outputsKg().keySet().forEach(id -> next.merge(id, lead, Math::min));
            }
            if (next.equals(times)) break;
            times = next;
        }
        return Map.copyOf(times);
    }
}
