package com.spaceconquest.frontend;

import com.spaceconquest.engine.combat.FleetEngagementRecord;

import java.util.List;

/** Assigns small stable offsets when a participant appears in several battles. */
final class CombatMarkerLayout {
    private static final double REPEATED_PARTICIPANT_SPACING = 20.0;
    private static final double ENCOUNTER_SIDE_SPACING = 10.0;

    private CombatMarkerLayout() {}

    static double verticalOffset(List<FleetEngagementRecord> encounters,
                                 FleetEngagementRecord target,
                                 String participantId) {
        int occurrence = 0;
        for (FleetEngagementRecord encounter : encounters) {
            if (sameEncounter(encounter, target)) break;
            if (encounter.systemId().equals(target.systemId())) occurrence++;
        }
        return occurrence * REPEATED_PARTICIPANT_SPACING;
    }

    static double horizontalOffset(FleetEngagementRecord encounter, String participantId) {
        return encounter.attackerFleetId().equals(participantId)
                ? -ENCOUNTER_SIDE_SPACING : ENCOUNTER_SIDE_SPACING;
    }

    private static boolean sameEncounter(FleetEngagementRecord first, FleetEngagementRecord second) {
        return CombatPresentationTracker.encounterPair(first).equals(CombatPresentationTracker.encounterPair(second));
    }
}
