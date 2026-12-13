package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.DiplomaticParticipant;
import com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy;

/** Formats system territorial status from the current game state. */
final class SystemSovereigntyDisplayNames {
    private SystemSovereigntyDisplayNames() {}

    static String summary(GameState state, String systemId) {
        var territory = ConstructionAccessPolicy.territory(state, systemId);
        String status = switch (territory.status()) {
            case UNKNOWN_SYSTEM -> LocalizationCatalog.text("ui.map.system.sovereignty.unknown");
            case UNCLAIMED -> LocalizationCatalog.text("ui.map.system.sovereignty.unclaimed");
            case DISPUTED -> LocalizationCatalog.text("ui.map.system.sovereignty.disputed");
            case SOVEREIGN -> sovereignName(state, territory.sovereign());
        };
        return LocalizationCatalog.format("ui.map.system.sovereignty", status);
    }

    private static String sovereignName(GameState state, DiplomaticParticipant sovereign) {
        if (state == null || sovereign == null) return LocalizationCatalog.text("ui.map.system.sovereignty.unknown");
        if (sovereign.type() == DiplomaticParticipant.Type.EMPIRE)
            return state.empires().stream().filter(empire -> sovereign.id().equals(empire.id()))
                    .map(com.spaceconquest.engine.Empire::name).findFirst()
                    .orElse(LocalizationCatalog.text("ui.map.system.sovereignty.unknown"));
        return state.corporations().stream().filter(corporation -> sovereign.id().equals(corporation.id()))
                .map(com.spaceconquest.engine.Corporation::name).findFirst()
                .orElse(LocalizationCatalog.text("ui.map.system.sovereignty.unknown"));
    }
}
