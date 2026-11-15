package com.spaceconquest.frontend;

import com.spaceconquest.engine.combat.FleetEngagementRecord;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CombatMarkerLayoutTest {
    @Test
    void offsetsOnlyParticipantsRepeatedAcrossBattlesInTheSameSystem() {
        var firstBattle = record("station", "raider-a", "sol");
        var secondBattle = record("station", "raider-b", "sol");
        var otherSystemBattle = record("station", "raider-c", "luna");
        var encounters = List.of(firstBattle, secondBattle, otherSystemBattle);

        assertEquals(0, CombatMarkerLayout.verticalOffset(encounters, firstBattle, "station"));
        assertEquals(20, CombatMarkerLayout.verticalOffset(encounters, secondBattle, "station"));
        assertEquals(20, CombatMarkerLayout.verticalOffset(encounters, secondBattle, "raider-b"));
        assertEquals(0, CombatMarkerLayout.verticalOffset(encounters, otherSystemBattle, "station"));
        assertEquals(-10, CombatMarkerLayout.horizontalOffset(firstBattle, "station"));
        assertEquals(10, CombatMarkerLayout.horizontalOffset(firstBattle, "raider-a"));
    }

    private FleetEngagementRecord record(String attacker, String defender, String systemId) {
        return new FleetEngagementRecord(4, systemId, "DEEP_SPACE", "system_space", attacker, "player",
                defender, "enemy", "DRAW", List.of(), 1, null, List.of(), List.of(), List.of(), List.of());
    }
}
