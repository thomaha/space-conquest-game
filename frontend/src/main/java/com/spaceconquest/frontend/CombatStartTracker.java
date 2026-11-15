package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.FleetEngagementRecord;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.List;

/** Tracks newly started player combat across the incremental campaign encounter history. */
final class CombatStartTracker {
    private final Set<String> activePlayerPairs = new HashSet<>();

    List<FleetEngagementRecord> restoreActiveEncounters(GameState state, String playerEmpireId) {
        activePlayerPairs.clear();
        List<FleetEngagementRecord> active = ongoingPlayerEncounters(state, playerEmpireId);
        active.stream().map(record -> pair(record.attackerFleetId(), record.defenderFleetId()))
                .forEach(activePlayerPairs::add);
        return active;
    }

    static List<FleetEngagementRecord> ongoingPlayerEncounters(GameState state, String playerEmpireId) {
        return latestPlayerEncounters(state, playerEmpireId).stream()
                .filter(record -> "DRAW".equalsIgnoreCase(record.winnerEmpireId())).toList();
    }

    static List<FleetEngagementRecord> latestPlayerEncounters(GameState state, String playerEmpireId) {
        if (state == null || playerEmpireId == null) return List.of();
        Map<String, FleetEngagementRecord> latest = new LinkedHashMap<>();
        for (FleetEngagementRecord record : state.fleetEngagements()) {
            if (!playerEmpireId.equals(record.attackerEmpireId()) && !playerEmpireId.equals(record.defenderEmpireId())) continue;
            String pair = pair(record.attackerFleetId(), record.defenderFleetId());
            latest.remove(pair);
            latest.put(pair, record);
        }
        return List.copyOf(latest.values());
    }

    FleetEngagementRecord combatStarted(GameState before, GameState after, String playerEmpireId) {
        if (before == null || after == null || playerEmpireId == null) return null;
        var priorRecords = new HashMap<String, Integer>();
        before.fleetEngagements().forEach(record -> priorRecords.merge(signature(record), 1, Integer::sum));
        var ongoingNow = new HashSet<String>();
        FleetEngagementRecord startedEncounter = null;
        for (FleetEngagementRecord record : after.fleetEngagements()) {
            String signature = signature(record);
            Integer count = priorRecords.get(signature);
            if (count != null && count > 0) {
                priorRecords.put(signature, count - 1);
                continue;
            }
            String pair = pair(record.attackerFleetId(), record.defenderFleetId());
            boolean playerInvolved = playerEmpireId.equals(record.attackerEmpireId())
                    || playerEmpireId.equals(record.defenderEmpireId());
            if (!"DRAW".equalsIgnoreCase(record.winnerEmpireId())) {
                if (playerInvolved && !activePlayerPairs.contains(pair) && startedEncounter == null) startedEncounter = record;
                activePlayerPairs.remove(pair);
            } else if (playerInvolved) {
                ongoingNow.add(pair);
                if (activePlayerPairs.add(pair) && startedEncounter == null) startedEncounter = record;
            }
        }
        activePlayerPairs.retainAll(ongoingNow);
        return startedEncounter;
    }

    void reset() {
        activePlayerPairs.clear();
    }

    private String signature(FleetEngagementRecord record) {
        return record.turn() + ":" + pair(record.attackerFleetId(), record.defenderFleetId())
                + ":" + record.winnerEmpireId() + ":" + record.destroyedShipIds() + ":" + record.combatEvents();
    }

    private static String pair(String first, String second) {
        return CombatEncounterIdentity.pair(first, second);
    }
}
