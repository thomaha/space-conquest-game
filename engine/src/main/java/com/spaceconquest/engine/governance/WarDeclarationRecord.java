package com.spaceconquest.engine.governance;

/**
 * Persisted outcome of a formal declaration of war.
 */
public record WarDeclarationRecord(
        long turn,
        String initiatorEmpireId,
        String targetEmpireId,
        String casusBelliId,
        boolean justified,
        double civilianHappinessPenalty,
        double corporateTrustPenalty,
        String justificationSummary,
        DiplomaticParticipant.Type initiatorType,
        DiplomaticParticipant.Type targetType
) {
    public WarDeclarationRecord(long turn, String initiatorEmpireId, String targetEmpireId,
                                String casusBelliId, boolean justified, double civilianHappinessPenalty,
                                double corporateTrustPenalty, String justificationSummary) {
        this(turn, initiatorEmpireId, targetEmpireId, casusBelliId, justified, civilianHappinessPenalty,
                corporateTrustPenalty, justificationSummary, DiplomaticParticipant.Type.EMPIRE,
                DiplomaticParticipant.Type.EMPIRE);
    }

    public WarDeclarationRecord {
        if (initiatorType == null) initiatorType = DiplomaticParticipant.Type.EMPIRE;
        if (targetType == null) targetType = DiplomaticParticipant.Type.EMPIRE;
    }

    public DiplomaticParticipant initiator() {
        return new DiplomaticParticipant(initiatorType, initiatorEmpireId);
    }

    public DiplomaticParticipant target() {
        return new DiplomaticParticipant(targetType, targetEmpireId);
    }
}
