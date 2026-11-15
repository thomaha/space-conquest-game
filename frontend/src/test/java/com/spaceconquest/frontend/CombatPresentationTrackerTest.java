package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CombatPresentationTrackerTest {
    @Test
    void returnsEveryChangedBattleAndOnlyTheBattleThatAdvancedOnTheNextUpdate() {
        var tracker = new CombatPresentationTracker();
        var firstBattle = record("player-a", "enemy-a", "round 1");
        var secondBattle = record("player-b", "enemy-b", "round 1");
        var firstUpdate = state(firstBattle, secondBattle);

        assertEquals(List.of(firstBattle, secondBattle), tracker.update(firstUpdate, "player"));
        assertTrue(tracker.update(firstUpdate, "player").isEmpty());

        var firstBattleNextRound = record("player-a", "enemy-a", "round 2");
        var nextUpdate = state(firstBattleNextRound, secondBattle);
        assertEquals(List.of(firstBattleNextRound), tracker.update(nextUpdate, "player"));
    }

    @Test
    void restoringSavedCombatSeedsKeysWithoutReplayingFireEvents() {
        var tracker = new CombatPresentationTracker();
        var firstBattle = record("player-a", "enemy-a", "missile launched");
        var secondBattle = record("player-b", "enemy-b", "laser fired");
        var savedState = state(firstBattle, secondBattle);

        tracker.restore(savedState, "player");

        assertTrue(tracker.update(savedState, "player").isEmpty());
    }

    private FleetEngagementRecord record(String attacker, String defender, String event) {
        return new FleetEngagementRecord(4, "sol", "DEEP_SPACE", "system_space", attacker, "player",
                defender, "enemy", "DRAW", List.of(), 1, null, List.of(), List.of(event), List.of(), List.of());
    }

    private GameState state(FleetEngagementRecord... records) {
        return GameState.builder().fleetEngagements(List.of(records)).build();
    }
}
