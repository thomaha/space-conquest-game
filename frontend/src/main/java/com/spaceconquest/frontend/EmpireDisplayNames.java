package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;

/** Resolves empire identifiers to the display names carried by the current game snapshot. */
final class EmpireDisplayNames {
    private EmpireDisplayNames() {}

    static String name(GameState state, String empireId) {
        if (state == null || empireId == null) return LocalizationCatalog.text("ui.empires.unknown");
        return state.empires().stream().filter(empire -> empire.id().equals(empireId))
                .map(empire -> empire.name()).findFirst().orElse(LocalizationCatalog.text("ui.empires.unknown"));
    }
}
