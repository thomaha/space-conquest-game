package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;

import java.util.Comparator;

/** Resolves industrial facility IDs to localized application, location and ordinal labels. */
public final class IndustrialFacilityDisplayNames {
    private IndustrialFacilityDisplayNames() {}

    public static String name(GameState state, String facilityId) {
        if (facilityId == null) return "";
        if (DevelopedFactoryCard.NEW_FACILITY.equals(facilityId))
            return LocalizationCatalog.text("ui.industry.new_facility");
        var facility = state.industrialFacilities().stream().filter(item -> item.id().equals(facilityId))
                .findFirst().orElse(null);
        if (facility == null) return LocalizationCatalog.text("ui.industry.unknown_facility");
        long ordinal = state.industrialFacilities().stream()
                .filter(item -> item.applicationId().equals(facility.applicationId())
                        && item.planetId().equals(facility.planetId()))
                .sorted(Comparator.comparing(IndustrialFacility::id))
                .takeWhile(item -> !item.id().equals(facilityId)).count() + 1;
        return LocalizationCatalog.format("ui.industry.facility_choice",
                TechnologyDisplayNames.application(facility.applicationId()),
                CorporateDisplayNames.headquarters(state, facility.planetId()), ordinal);
    }
}
