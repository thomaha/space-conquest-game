package com.spaceconquest.frontend;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import java.util.Comparator;
import java.util.List;

/** Resolves and names a facility's assigned local market. */
final class LocalIndustryMarket {
    private LocalIndustryMarket() {}

    static CommercialHub forFacility(GameState state, IndustrialFacility facility) {
        if (state == null || facility == null) return null;
        String hubId = state.facilityMarketHubIds().get(facility.id());
        if (hubId == null || hubId.isBlank()) return null;
        return state.commercialHubs().stream().filter(hub -> hubId.equals(hub.id())
                && facility.planetId().equals(hub.entityId())).findFirst().orElse(null);
    }

    static List<CommercialHub> eligible(GameState state, IndustrialFacility facility) {
        return com.spaceconquest.engine.industry.FacilityMarketAccess.eligibleHubs(state, facility).stream()
                .sorted(Comparator.comparing(CommercialHub::id)).toList();
    }

    static String displayName(GameState state, IndustrialFacility facility, CommercialHub hub) {
        var choices = eligible(state, facility);
        int index = choices.indexOf(hub);
        String place = FleetDisplayNames.body(state, facility.planetId());
        return LocalizationCatalog.format("ui.industry.market.choice", index + 1, place);
    }
}
