package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CombatFocusTrackerTest {
    @Test
    void keepsSelectedBattleFocusedWhileAnotherBattleAdvances() {
        var tracker = new CombatFocusTracker();
        var selectedBattle = record("player-a", "enemy-a", "round 1");
        var otherBattle = record("player-b", "enemy-b", "round 1");
        tracker.select(selectedBattle);

        var selectedBattleNext = record("player-a", "enemy-a", "round 2");
        var otherBattleNext = record("player-b", "enemy-b", "round 2");
        var state = state(selectedBattleNext, otherBattleNext);

        assertEquals(selectedBattleNext, tracker.resolve(state, "player"));
    }

    @Test
    void movesFocusWhenPlayerSelectsAnotherBattle() {
        var tracker = new CombatFocusTracker();
        var firstBattle = record("player-a", "enemy-a", "round 1");
        var secondBattle = record("player-b", "enemy-b", "round 1");
        tracker.select(firstBattle);
        tracker.select(secondBattle);

        assertEquals(secondBattle, tracker.resolve(state(firstBattle, secondBattle), "player"));
    }

    @Test
    void movesToAnotherActiveBattleWhenTheFocusedBattleEnds() {
        var tracker = new CombatFocusTracker();
        var focusedBattle = record("player-a", "enemy-a", "DRAW", "round 1");
        var otherBattle = record("player-b", "enemy-b", "DRAW", "round 1");
        tracker.select(focusedBattle);

        var finishedBattle = record("player-a", "enemy-a", "player", "round 2");

        assertEquals(otherBattle, tracker.resolve(state(finishedBattle, otherBattle), "player"));
    }

    @Test
    void keepsACompletedBattleFocusedWhenThePlayerSelectsItsResult() {
        var tracker = new CombatFocusTracker();
        var completedBattle = record("player-a", "enemy-a", "player", "combat ended");
        var activeBattle = record("player-b", "enemy-b", "DRAW", "round 1");
        tracker.select(completedBattle);

        assertEquals(completedBattle, tracker.resolve(state(completedBattle, activeBattle), "player"));
    }

    private FleetEngagementRecord record(String attacker, String defender, String event) {
        return record(attacker, defender, "DRAW", event);
    }

    private FleetEngagementRecord record(String attacker, String defender, String winner, String event) {
        return new FleetEngagementRecord(4, "sol", "DEEP_SPACE", "system_space", attacker, "player",
                defender, "enemy", winner, List.of(), 1, null, List.of(), List.of(event), List.of(), List.of());
    }

    private GameState state(FleetEngagementRecord... records) {
        return GameState.builder().fleetEngagements(List.of(records)).build();
    }
}
