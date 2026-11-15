package com.spaceconquest.engine.market;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Groups local industrial facilities once for market calculations across many hubs. */
final class MarketFacilityIndex {
    private MarketFacilityIndex() {}

    static Map<String, List<IndustrialFacility>> byHub(GameState state, List<CommercialHub> hubs) {
        Map<String, CommercialHub> hubsById = hubs.stream()
                .collect(Collectors.toMap(CommercialHub::id, Function.identity(), (first, ignored) -> first));
        Map<String, List<IndustrialFacility>> facilities = new java.util.HashMap<>();
        for (IndustrialFacility facility : state.industrialFacilities()) {
            String hubId = state.facilityMarketHubIds().get(facility.id());
            CommercialHub hub = hubsById.get(hubId);
            if (hub == null || !hub.entityId().equals(facility.planetId())) continue;
            facilities.computeIfAbsent(hubId, ignored -> new ArrayList<>()).add(facility);
        }
        facilities.replaceAll((hubId, local) -> List.copyOf(local));
        return Map.copyOf(facilities);
    }
}
