package com.spaceconquest.frontend;

import com.spaceconquest.engine.combat.FleetEngagementRecord;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameHudTest {
    @Test
    void showsChoiceForTheOnlyRemainingBattleWhenFocusedEncounterHasEnded() {
        var endedBattle = encounter("player-a", "enemy-a", "player");
        var activeBattle = encounter("player-b", "enemy-b", "DRAW");

        assertTrue(GameHud.shouldShowCombatBattleChoices(endedBattle, List.of(activeBattle)));
    }

    @Test
    void hidesChoiceWhenTheSingleActiveBattleIsAlreadyFocused() {
        var activeBattle = encounter("player-a", "enemy-a", "DRAW");

        assertFalse(GameHud.shouldShowCombatBattleChoices(activeBattle, List.of(activeBattle)));
    }

    @Test
    void showsChoicesWhenSeveralBattlesRemainActive() {
        var firstBattle = encounter("player-a", "enemy-a", "DRAW");
        var secondBattle = encounter("player-b", "enemy-b", "DRAW");

        assertTrue(GameHud.shouldShowCombatBattleChoices(firstBattle, List.of(firstBattle, secondBattle)));
    }

    private FleetEngagementRecord encounter(String attacker, String defender, String winner) {
        return new FleetEngagementRecord(4, "sol", "DEEP_SPACE", "system_space", attacker, "player",
                defender, "enemy", winner, List.of(), 1, null, List.of(), List.of(), List.of(), List.of());
    }
}
