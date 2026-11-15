package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.FleetEngagementRecord;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

/** Identifies encounter records whose visual combat events have changed since the prior presentation. */
final class CombatPresentationTracker {
    private final Map<String, String> presentedEncounterKeys = new HashMap<>();

    List<FleetEngagementRecord> update(GameState state, String playerEmpireId) {
        List<FleetEngagementRecord> latestEncounters = CombatStartTracker.latestPlayerEncounters(state, playerEmpireId);
        List<FleetEngagementRecord> updated = new ArrayList<>();
        var latestPairs = new HashSet<String>();
        for (FleetEngagementRecord encounter : latestEncounters) {
            String pair = encounterPair(encounter);
            latestPairs.add(pair);
            String key = presentationKey(encounter);
            if (!key.equals(presentedEncounterKeys.get(pair))) updated.add(encounter);
            presentedEncounterKeys.put(pair, key);
        }
        presentedEncounterKeys.keySet().retainAll(latestPairs);
        return List.copyOf(updated);
    }

    void restore(GameState state, String playerEmpireId) {
        presentedEncounterKeys.clear();
        for (FleetEngagementRecord encounter : CombatStartTracker.latestPlayerEncounters(state, playerEmpireId)) {
            presentedEncounterKeys.put(encounterPair(encounter), presentationKey(encounter));
        }
    }

    void reset() {
        presentedEncounterKeys.clear();
    }

    static String encounterPair(FleetEngagementRecord encounter) {
        return CombatEncounterIdentity.pair(encounter.attackerFleetId(), encounter.defenderFleetId());
    }

    static String presentationKey(FleetEngagementRecord encounter) {
        return encounter.turn() + ":" + encounterPair(encounter) + ":" + encounter.winnerEmpireId()
                + ":" + encounter.destroyedShipIds() + ":" + encounter.rounds()
                + ":" + encounter.combatEvents() + ":" + encounter.projectileEvents() + ":" + encounter.activeProjectiles();
    }
}
