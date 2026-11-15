package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.InFlightCombatProjectile;
import com.spaceconquest.engine.combat.CombatProjectileEvent;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import com.spaceconquest.engine.ship.CombatModuleCatalog;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CombatStartTrackerTest {
    @Test void playerGroundDefenseEncounterStartsAutoPauseAndContinuationDoesNotRestartIt() {
        var tracker = new CombatStartTracker();
        var initial = GameState.builder().build();
        var firstRound = state(record("surface-defense-player::earth", "player-fleet", "DRAW", List.of("round-1")));
        assertEquals("sol", tracker.combatStarted(initial, firstRound, "player").systemId());

        var secondRound = state(record("surface-defense-player::earth", "player-fleet", "DRAW", List.of("round-1")),
                record("surface-defense-player::earth", "player-fleet", "DRAW", List.of("round-2")));
        assertNull(tracker.combatStarted(firstRound, secondRound, "player"));
    }

    @Test void playerStationEncounterStartsPauseAndResetAllowsSamePairInNewCampaign() {
        var tracker = new CombatStartTracker();
        var initial = GameState.builder().build();
        var encounter = state(record("station-17", "raider-fleet", "raider", List.of()));
        assertEquals("sol", tracker.combatStarted(initial, encounter, "player").systemId());
        tracker.reset();
        assertEquals("sol", tracker.combatStarted(initial, encounter, "player").systemId());
        assertNull(tracker.combatStarted(initial, encounter, "other-player"));
    }

    @Test void restoringAnOngoingEncounterPreventsTheNextRoundFromBeingTreatedAsNewCombat() {
        var tracker = new CombatStartTracker();
        var firstRound = state(record("player-fleet", "enemy-fleet", "DRAW", List.of("round-1")));
        var restored = tracker.restoreActiveEncounters(firstRound, "player");
        assertEquals(1, restored.size());
        assertEquals("sol", restored.getFirst().systemId());

        var secondRound = state(record("player-fleet", "enemy-fleet", "DRAW", List.of("round-1")),
                record("player-fleet", "enemy-fleet", "DRAW", List.of("round-2")));
        assertNull(tracker.combatStarted(firstRound, secondRound, "player"));
    }

    @Test void restoringCombatIgnoresAnEncounterThatLaterEnded() {
        var tracker = new CombatStartTracker();
        var history = state(record("player-fleet", "enemy-fleet", "DRAW", List.of("round-1")),
                record("player-fleet", "enemy-fleet", "player", List.of("round-2", "combat ended")));
        assertTrue(tracker.restoreActiveEncounters(history, "player").isEmpty());
    }

    @Test void restoringCombatKeepsEveryOngoingPlayerEncounterActive() {
        var tracker = new CombatStartTracker();
        var firstBattle = record("player-fleet-a", "enemy-fleet-a", "DRAW", List.of("round-1"));
        var secondBattle = record("player-fleet-b", "enemy-fleet-b", "DRAW", List.of("round-1"));
        var restored = tracker.restoreActiveEncounters(state(firstBattle, secondBattle), "player");
        assertEquals(List.of(firstBattle, secondBattle), restored);

        var nextTick = state(firstBattle, secondBattle,
                record("player-fleet-a", "enemy-fleet-a", "DRAW", List.of("round-2")),
                record("player-fleet-b", "enemy-fleet-b", "DRAW", List.of("round-2")));
        assertNull(tracker.combatStarted(state(firstBattle, secondBattle), nextTick, "player"));
    }

    @Test void concurrentBattleSnapshotsKeepTheirOwnProjectilesForMapPresentation() {
        var missile = CombatModuleCatalog.module(CombatModuleCatalog.MISSILE);
        var firstProjectile = new InFlightCombatProjectile("30000000-0000-0000-0000-000000000003",
                "player-fleet-a", "enemy-fleet-a", "ship-a", missile, 10, 100_000, 1_000, 120, 60, false);
        var secondProjectile = new InFlightCombatProjectile("40000000-0000-0000-0000-000000000004",
                "player-fleet-b", "enemy-fleet-b", "ship-b", missile, 10, 100_000, 1_000, 120, 60, false);
        var firstBattle = ongoingRecord("player-fleet-a", "enemy-fleet-a", firstProjectile);
        var secondBattle = ongoingRecord("player-fleet-b", "enemy-fleet-b", secondProjectile);

        List<FleetEngagementRecord> active = CombatStartTracker.ongoingPlayerEncounters(
                state(firstBattle, secondBattle), "player");

        assertEquals(List.of(firstBattle, secondBattle), active);
        assertEquals(firstProjectile.id(), active.getFirst().activeProjectiles().getFirst().id());
        assertEquals(secondProjectile.id(), active.getLast().activeProjectiles().getFirst().id());
    }

    @Test void startingAnotherBattleDuringAnOngoingBattleStillTriggersCombatStart() {
        var tracker = new CombatStartTracker();
        var firstBattle = record("player-fleet-a", "enemy-fleet-a", "DRAW", List.of("round-1"));
        var priorState = state(firstBattle);
        assertEquals(firstBattle, tracker.combatStarted(GameState.builder().build(), priorState, "player"));

        var secondBattle = record("player-fleet-b", "enemy-fleet-b", "DRAW", List.of("round-1"));
        var nextState = state(firstBattle, secondBattle);

        assertEquals(secondBattle, tracker.combatStarted(priorState, nextState, "player"));
    }

    @Test void simultaneousBattleStartsShareOnePauseAndRemainSelectable() {
        var tracker = new CombatStartTracker();
        var firstBattle = record("player-fleet-a", "enemy-fleet-a", "DRAW", List.of("round-1"));
        var secondBattle = record("player-fleet-b", "enemy-fleet-b", "DRAW", List.of("round-1"));
        var after = state(firstBattle, secondBattle);

        assertEquals(firstBattle, tracker.combatStarted(GameState.builder().build(), after, "player"));
        assertEquals(List.of(firstBattle, secondBattle), CombatStartTracker.ongoingPlayerEncounters(after, "player"));
    }

    @Test void endingOneConcurrentBattleKeepsTheOtherActive() {
        var continuingBattle = record("player-fleet-a", "enemy-fleet-a", "DRAW", List.of("round-1"));
        var endedBattle = record("player-fleet-b", "enemy-fleet-b", "DRAW", List.of("round-1"));
        var battleResult = new FleetEngagementRecord(4, "sol", "DEEP_SPACE", "system_space", "player-fleet-b", "player",
                "enemy-fleet-b", "enemy", "player", List.of(), 1, null, List.of(), List.of("round-2", "combat ended"),
                List.of(), List.of(new CombatProjectileEvent("50000000-0000-0000-0000-000000000005",
                CombatProjectileEvent.Status.IMPACTED, "player-fleet-b", "enemy-fleet-b", "missile", 0)));
        var history = state(continuingBattle, endedBattle, battleResult);

        assertEquals(List.of(continuingBattle), CombatStartTracker.ongoingPlayerEncounters(history, "player"));
        assertEquals(List.of(continuingBattle, battleResult), CombatStartTracker.latestPlayerEncounters(history, "player"));
    }

    @Test void participantIdsContainingSeparatorsKeepBattlePairsDistinct() {
        var firstBattle = record("a", "b:c", "DRAW", List.of("round-1"));
        var secondBattle = record("a:b", "c", "DRAW", List.of("round-1"));

        assertEquals(List.of(firstBattle, secondBattle), CombatStartTracker.latestPlayerEncounters(
                state(firstBattle, secondBattle), "player"));
        assertTrue(!CombatPresentationTracker.encounterPair(firstBattle)
                .equals(CombatPresentationTracker.encounterPair(secondBattle)));
    }

    private FleetEngagementRecord ongoingRecord(String attackerId, String defenderId,
            InFlightCombatProjectile projectile) {
        return new FleetEngagementRecord(4, "sol", "DEEP_SPACE", "system_space", attackerId, "player",
                defenderId, "enemy", "DRAW", List.of(), 1, null, List.of(), List.of(), List.of(projectile), List.of());
    }

    private FleetEngagementRecord record(String attackerId, String defenderId, String winner, List<String> events) {
        String siteKind = attackerId.startsWith("surface-defense-") ? "SURFACE_BATTERY" : "ORBITAL_STATION";
        return new FleetEngagementRecord(4, "sol", siteKind, "earth", attackerId, "player",
                defenderId, "enemy", winner, List.of(), 1, null, List.of(), events);
    }

    private GameState state(FleetEngagementRecord... records) {
        return GameState.builder().fleetEngagements(List.of(records)).build();
    }
}
