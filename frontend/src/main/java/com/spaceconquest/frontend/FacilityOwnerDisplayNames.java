package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;

/** Resolves facility owner identifiers to the empire or corporation name shown in the UI. */
final class FacilityOwnerDisplayNames {
    private FacilityOwnerDisplayNames() {}

    static String name(GameState state, String ownerId) {
        if (state == null || ownerId == null || ownerId.isBlank())
            return LocalizationCatalog.text("ui.industry.owner.unknown");
        var empire = state.empires().stream().filter(candidate -> candidate.id().equals(ownerId)).findFirst().orElse(null);
        if (empire != null) return empire.name();
        return state.corporations().stream().filter(candidate -> candidate.id().equals(ownerId))
                .map(com.spaceconquest.engine.Corporation::name).findFirst()
                .orElse(LocalizationCatalog.text("ui.industry.owner.unknown"));
    }
}
