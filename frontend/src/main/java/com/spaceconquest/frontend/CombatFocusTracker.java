package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.FleetEngagementRecord;

import java.util.List;

/** Keeps the player's chosen battle stable while other encounters advance. */
final class CombatFocusTracker {
    private String focusedEncounterPair;
    private boolean focusedEncounterWasActive;

    void select(FleetEngagementRecord encounter) {
        if (encounter == null) return;
        focusedEncounterPair = CombatPresentationTracker.encounterPair(encounter);
        focusedEncounterWasActive = isActive(encounter);
    }

    FleetEngagementRecord resolve(GameState state, String playerEmpireId) {
        List<FleetEngagementRecord> encounters = CombatStartTracker.latestPlayerEncounters(state, playerEmpireId);
        FleetEngagementRecord focused = encounters.stream()
                .filter(encounter -> CombatPresentationTracker.encounterPair(encounter).equals(focusedEncounterPair))
                .findFirst().orElse(null);
        List<FleetEngagementRecord> active = CombatStartTracker.ongoingPlayerEncounters(state, playerEmpireId);
        if (focused != null && focusedEncounterWasActive && !isActive(focused) && !active.isEmpty()) {
            focused = last(active);
            select(focused);
            return focused;
        }
        if (focused == null) {
            focused = active.isEmpty() ? last(encounters) : last(active);
            select(focused);
        }
        return focused;
    }

    void reset() {
        focusedEncounterPair = null;
        focusedEncounterWasActive = false;
    }

    private FleetEngagementRecord last(List<FleetEngagementRecord> encounters) {
        return encounters.isEmpty() ? null : encounters.getLast();
    }

    private boolean isActive(FleetEngagementRecord encounter) {
        return "DRAW".equalsIgnoreCase(encounter.winnerEmpireId());
    }
}
