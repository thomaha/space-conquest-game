package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import java.util.List;

/** Resolves a facility's assigned, co-located production market. */
public final class FacilityMarketAccess {
    private FacilityMarketAccess() {}

    public static CommercialHub hub(GameState state, IndustrialFacility facility) {
        if (state == null || facility == null) return null;
        String hubId = state.facilityMarketHubIds().get(facility.id());
        if (hubId == null || hubId.isBlank()) return null;
        return state.commercialHubs().stream().filter(hub -> hub.id().equals(hubId)
                && facility.planetId().equals(hub.entityId())).findFirst().orElse(null);
    }

    public static List<CommercialHub> eligibleHubs(GameState state, IndustrialFacility facility) {
        if (state == null || facility == null) return List.of();
        return state.commercialHubs().stream().filter(hub -> facility.planetId().equals(hub.entityId()))
                .toList();
    }
}
