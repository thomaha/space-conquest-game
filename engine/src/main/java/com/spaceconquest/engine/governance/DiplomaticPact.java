package com.spaceconquest.engine.governance;

/**
 * Represents a ratified bilateral treaty or diplomatic accord active between two sovereign empires.
 *
 * @param id                unique pact identifier
 * @param initiatorEmpireId empire initiating the treaty
 * @param receiverEmpireId  empire co-signing the treaty
 * @param pactType          treaty classification (MUTUAL_TRADE_AGREEMENT, RESEARCH_SHARING_ACCORD, DEFENSIVE_PACT, MILITARY_ACCESS, VASSALIZATION_TREATY)
 * @param durationTurns     remaining active duration in turns
 * @param isActive          true if treaty is ratified and currently in effect
 */
public record DiplomaticPact(
        String id,
        String initiatorEmpireId,
        String receiverEmpireId,
        String pactType,
        double durationTurns,
        boolean isActive,
        DiplomaticParticipant.Type initiatorType,
        DiplomaticParticipant.Type receiverType
) {
    public static final String MUTUAL_TRADE_AGREEMENT = "MUTUAL_TRADE_AGREEMENT";
    public static final String SENSOR_DATA_SHARING = "SENSOR_DATA_SHARING";
    public static final String RESEARCH_SHARING_ACCORD = "RESEARCH_SHARING_ACCORD";
    public static final String DEFENSIVE_PACT = "DEFENSIVE_PACT";
    public static final String MILITARY_ACCESS = "MILITARY_ACCESS";
    public static final String VASSALIZATION_TREATY = "VASSALIZATION_TREATY";
    public static final String CIVILIAN_CONSTRUCTION_LICENSE = "CIVILIAN_CONSTRUCTION_LICENSE";
    public static final String MILITARY_CONSTRUCTION_LICENSE = "MILITARY_CONSTRUCTION_LICENSE";
    /** Compatibility name for existing code paths; this is a civilian license. */
    @Deprecated(forRemoval = false)
    public static final String CONSTRUCTION_LICENSE = CIVILIAN_CONSTRUCTION_LICENSE;

    public DiplomaticPact(String id, String initiatorEmpireId, String receiverEmpireId,
                          String pactType, double durationTurns, boolean isActive) {
        this(id, initiatorEmpireId, receiverEmpireId, pactType, durationTurns, isActive,
                DiplomaticParticipant.Type.EMPIRE, DiplomaticParticipant.Type.EMPIRE);
    }

    public DiplomaticPact(String id, DiplomaticParticipant initiator, DiplomaticParticipant receiver,
                          String pactType, double durationTurns, boolean isActive) {
        this(id, initiator.id(), receiver.id(), pactType, durationTurns, isActive,
                initiator.type(), receiver.type());
    }

    public DiplomaticPact {
        if (initiatorType == null) initiatorType = DiplomaticParticipant.Type.EMPIRE;
        if (receiverType == null) receiverType = DiplomaticParticipant.Type.EMPIRE;
    }

    public boolean involves(String empireId) {
        return (initiatorEmpireId != null && initiatorEmpireId.equals(empireId))
                || (receiverEmpireId != null && receiverEmpireId.equals(empireId));
    }

    public boolean involves(DiplomaticParticipant participant) {
        return participant != null && (participant.equals(new DiplomaticParticipant(initiatorType, initiatorEmpireId))
                || participant.equals(new DiplomaticParticipant(receiverType, receiverEmpireId)));
    }
}
