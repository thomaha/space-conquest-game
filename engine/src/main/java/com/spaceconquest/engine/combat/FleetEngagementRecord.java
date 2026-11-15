package com.spaceconquest.engine.combat;

import java.util.List;

/** Compact campaign history entry for one campaign combat update. */
public record FleetEngagementRecord(
        long turn,
        String systemId,
        String siteKind,
        String siteEntityId,
        String attackerFleetId,
        String attackerEmpireId,
        String defenderFleetId,
        String defenderEmpireId,
        String winnerEmpireId,
        List<String> destroyedShipIds,
        int rounds,
        SurfaceCombatSummary surfaceCombat,
        List<TargetingDecision> targetingDecisions,
        List<String> combatEvents,
        List<InFlightCombatProjectile> activeProjectiles,
        List<CombatProjectileEvent> projectileEvents,
        List<SpaceDebrisField> debrisFields
) {
    public FleetEngagementRecord(long turn, String systemId, String siteKind, String siteEntityId,
            String attackerFleetId, String attackerEmpireId, String defenderFleetId, String defenderEmpireId,
            String winnerEmpireId, List<String> destroyedShipIds, int rounds, SurfaceCombatSummary surfaceCombat,
            List<TargetingDecision> targetingDecisions, List<String> combatEvents,
            List<InFlightCombatProjectile> activeProjectiles, List<CombatProjectileEvent> projectileEvents) {
        this(turn, systemId, siteKind, siteEntityId, attackerFleetId, attackerEmpireId, defenderFleetId,
                defenderEmpireId, winnerEmpireId, destroyedShipIds, rounds, surfaceCombat, targetingDecisions,
                combatEvents, activeProjectiles, projectileEvents, List.of());
    }
    public record TargetingDecision(int round, String targetId, String explanation) {}
    public FleetEngagementRecord(long turn, String system, String kind, String site, String attacker, String attackerOwner,
            String defender, String defenderOwner, String winner, List<String> destroyed, int rounds, SurfaceCombatSummary surface) {
        this(turn, system, kind, site, attacker, attackerOwner, defender, defenderOwner, winner, destroyed, rounds, surface, List.of(), List.of(), List.of(), List.of());
    }
    public FleetEngagementRecord(long turn, String system, String kind, String site, String attacker, String attackerOwner,
            String defender, String defenderOwner, String winner, List<String> destroyed, int rounds, SurfaceCombatSummary surface,
            List<TargetingDecision> decisions) {
        this(turn, system, kind, site, attacker, attackerOwner, defender, defenderOwner, winner, destroyed, rounds, surface, decisions, List.of(), List.of(), List.of());
    }
    public FleetEngagementRecord(long turn, String system, String kind, String site, String attacker, String attackerOwner,
            String defender, String defenderOwner, String winner, List<String> destroyed, int rounds, SurfaceCombatSummary surface,
            List<TargetingDecision> decisions, List<String> combatEvents) {
        this(turn, system, kind, site, attacker, attackerOwner, defender, defenderOwner, winner, destroyed, rounds,
                surface, decisions, combatEvents, List.of(), List.of());
    }
    public FleetEngagementRecord(long turn, String system, String kind, String site, String attacker, String attackerOwner,
            String defender, String defenderOwner, String winner, List<String> destroyed, int rounds) {
        this(turn, system, kind, site, attacker, attackerOwner, defender, defenderOwner, winner, destroyed, rounds, null, List.of(), List.of(), List.of(), List.of());
    }
    public FleetEngagementRecord {
        destroyedShipIds = destroyedShipIds == null ? List.of() : List.copyOf(destroyedShipIds);
        targetingDecisions = targetingDecisions == null ? List.of() : List.copyOf(targetingDecisions);
        combatEvents = combatEvents == null ? List.of() : List.copyOf(combatEvents);
        activeProjectiles = activeProjectiles == null ? List.of() : List.copyOf(activeProjectiles);
        projectileEvents = projectileEvents == null ? List.of() : List.copyOf(projectileEvents);
        debrisFields = debrisFields == null ? List.of() : List.copyOf(debrisFields);
        if (targetingDecisions.size() > 64) targetingDecisions = List.copyOf(targetingDecisions.subList(targetingDecisions.size() - 64, targetingDecisions.size()));
        if (combatEvents.size() > 32) combatEvents = List.copyOf(combatEvents.subList(combatEvents.size() - 32, combatEvents.size()));
    }

    public FleetEngagementRecord withDebrisFields(List<SpaceDebrisField> value) {
        return new FleetEngagementRecord(turn, systemId, siteKind, siteEntityId, attackerFleetId, attackerEmpireId,
                defenderFleetId, defenderEmpireId, winnerEmpireId, destroyedShipIds, rounds, surfaceCombat,
                targetingDecisions, combatEvents, activeProjectiles, projectileEvents, value);
    }
    public static List<TargetingDecision> targeting(TacticalCombatProcessor.CombatEngagementResult result) {
        var decisions = new java.util.ArrayDeque<TargetingDecision>();
        for (var round : result.roundReports()) for (var action : round.detailedActions()) {
            if (!"TARGET_SELECTION".equals(action.phase())) continue;
            if (decisions.size() == 64) decisions.removeFirst();
            decisions.addLast(new TargetingDecision(round.roundNumber(), action.targetEntityId(), action.description()));
        }
        return List.copyOf(decisions);
    }

    public static List<String> combatEvents(TacticalCombatProcessor.CombatEngagementResult result) {
        if (result == null || result.visualRounds() == null) return List.of();
        var events = new java.util.ArrayDeque<String>();
        for (var round : result.visualRounds()) for (String event : round.eventLogs()) {
            if (events.size() == 32) events.removeFirst();
            events.addLast(event);
        }
        return List.copyOf(events);
    }

    public static List<CombatProjectileEvent> projectileEvents(TacticalCombatProcessor.CombatEngagementResult result) {
        return result == null ? List.of() : result.projectileEvents();
    }
}
