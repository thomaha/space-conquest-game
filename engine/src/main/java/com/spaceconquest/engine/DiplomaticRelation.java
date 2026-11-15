package com.spaceconquest.engine;

import com.spaceconquest.engine.governance.DiplomaticParticipant;

/**
 * Represents the bilateral diplomatic relationship between two sovereign participants.
 *
 * @param empireAId              first participant identifier; retained name for existing callers
 * @param empireBId              second participant identifier; retained name for existing callers
 * @param tier                   diplomatic tier ("TOTAL_WAR", "COLD_WAR", "NEUTRAL", "COMMERCIAL_ALLIANCE", "INTEGRATED_FEDERATION")
 * @param mutualTariffDiscount   percentage discount applied to mutual trade tariffs
 * @param partyAType             participant type for the first identifier
 * @param partyBType             participant type for the second identifier
 */
public record DiplomaticRelation(
        String empireAId,
        String empireBId,
        String tier,
        double mutualTariffDiscount,
        DiplomaticParticipant.Type partyAType,
        DiplomaticParticipant.Type partyBType
) {
    public DiplomaticRelation(String empireAId, String empireBId, String tier, double mutualTariffDiscount) {
        this(empireAId, empireBId, tier, mutualTariffDiscount,
                DiplomaticParticipant.Type.EMPIRE, DiplomaticParticipant.Type.EMPIRE);
    }

    public DiplomaticRelation {
        if (partyAType == null) partyAType = DiplomaticParticipant.Type.EMPIRE;
        if (partyBType == null) partyBType = DiplomaticParticipant.Type.EMPIRE;
    }

    public DiplomaticParticipant partyA() { return new DiplomaticParticipant(partyAType, empireAId); }
    public DiplomaticParticipant partyB() { return new DiplomaticParticipant(partyBType, empireBId); }
}
