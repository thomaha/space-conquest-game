package com.spaceconquest.control.command;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.CasusBelli;
import com.spaceconquest.engine.governance.DiplomaticPact;
import com.spaceconquest.engine.governance.DiplomacyProcessor;
import com.spaceconquest.engine.governance.WarDeclarationRecord;
import com.spaceconquest.engine.governance.DiplomaticParticipant;

import java.util.ArrayList;
import java.util.List;

/**
 * Command to formally declare Total War against a foreign empire.
 */
public record DeclareWarCommand(
        String initiatorEmpireId,
        String targetEmpireId,
        String casusBelliId,
        DiplomaticParticipant.Type initiatorType,
        DiplomaticParticipant.Type targetType
) implements GameCommand {

    public DeclareWarCommand(String initiatorEmpireId, String targetEmpireId, String casusBelliId) {
        this(initiatorEmpireId, targetEmpireId, casusBelliId, DiplomaticParticipant.Type.EMPIRE,
                DiplomaticParticipant.Type.EMPIRE);
    }

    public static DeclareWarCommand forParticipants(DiplomaticParticipant initiator,
                                                     DiplomaticParticipant target, String casusBelliId) {
        return new DeclareWarCommand(initiator == null ? null : initiator.id(),
                target == null ? null : target.id(), casusBelliId,
                initiator == null ? null : initiator.type(), target == null ? null : target.type());
    }

    @Override
    public boolean validate(GameState state) {
        if (state == null || initiatorEmpireId == null || targetEmpireId == null) {
            return false;
        }
        if (initiatorEmpireId.isBlank() || targetEmpireId.isBlank() || initiatorType == null || targetType == null) {
            return false;
        }
        DiplomaticParticipant initiator = new DiplomaticParticipant(initiatorType, initiatorEmpireId);
        DiplomaticParticipant target = new DiplomaticParticipant(targetType, targetEmpireId);
        return !initiator.equals(target) && exists(state, initiator) && exists(state, target)
                && !DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(new DiplomacyProcessor()
                .getDiplomaticTier(initiator, target, state.diplomaticRelations()));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) {
            return state;
        }

        DiplomaticParticipant initiatorParty = new DiplomaticParticipant(initiatorType, initiatorEmpireId);
        DiplomaticParticipant targetParty = new DiplomaticParticipant(targetType, targetEmpireId);
        Empire initiator = empire(state, initiatorParty);
        Empire target = empire(state, targetParty);

        List<CasusBelli> casusBelliList = List.of();
        if (initiator != null && target != null && casusBelliId != null && !casusBelliId.isEmpty()) {
            casusBelliList = List.of(new CasusBelli(casusBelliId, initiatorEmpireId, targetEmpireId, CasusBelli.BORDER_FRICTION, 50.0, 10.0));
        }

        DiplomacyProcessor processor = new DiplomacyProcessor();
        String currentTier = processor.getDiplomaticTier(
                initiatorParty, targetParty, state.diplomaticRelations());
        List<DiplomaticPact> activePacts = switch (currentTier.toUpperCase()) {
            case DiplomacyProcessor.COMMERCIAL_ALLIANCE -> List.of(new DiplomaticPact(
                    "pact_" + initiatorEmpireId + "_" + targetEmpireId, initiatorParty,
                    targetParty, DiplomaticPact.MUTUAL_TRADE_AGREEMENT, 1.0, true));
            case DiplomacyProcessor.INTEGRATED_FEDERATION -> List.of(new DiplomaticPact(
                    "pact_" + initiatorEmpireId + "_" + targetEmpireId, initiatorParty,
                    targetParty, DiplomaticPact.DEFENSIVE_PACT, 1.0, true));
            default -> List.of();
        };
        DiplomacyProcessor.WarDeclarationResult warRes = initiator != null && target != null
                ? processor.evaluateWarDeclarationImpact(initiator, target, casusBelliList, activePacts)
                : corporateWarOutcome(initiator, activePacts);

        GameState atWar = SetDiplomaticTierCommand.forParticipants(
                initiatorParty, targetParty, DiplomacyProcessor.TOTAL_WAR).apply(state);
        List<WarDeclarationRecord> declarations = new ArrayList<>(atWar.warDeclarations());
        declarations.add(new WarDeclarationRecord(
                atWar.turn(), initiatorEmpireId, targetEmpireId, casusBelliId,
                warRes.isJustified(), warRes.civilianHappinessPenalty(),
                warRes.corporateTrustPenalty(), warRes.justificationSummary(), initiatorType, targetType
        ));
        return atWar.toBuilder().warDeclarations(declarations).build();
    }

    private static DiplomacyProcessor.WarDeclarationResult corporateWarOutcome(Empire initiator,
            List<DiplomaticPact> pacts) {
        double happinessPenalty = initiator != null
                && "Individualist".equalsIgnoreCase(initiator.societyStructure()) ? -0.40 : 0.0;
        double trustPenalty = initiator == null || pacts.isEmpty() ? 0.0 : -50.0;
        return new DiplomacyProcessor.WarDeclarationResult(false, happinessPenalty, trustPenalty,
                "Formal war involving an independent corporation; corporation-specific penalties are not modeled");
    }

    private static Empire empire(GameState state, DiplomaticParticipant participant) {
        if (participant.type() != DiplomaticParticipant.Type.EMPIRE) return null;
        return state.empires().stream().filter(candidate -> candidate.id().equals(participant.id()))
                .findFirst().orElse(null);
    }

    private static boolean exists(GameState state, DiplomaticParticipant participant) {
        return switch (participant.type()) {
            case EMPIRE -> empire(state, participant) != null;
            case CORPORATION -> state.corporations().stream().anyMatch(corporation ->
                    corporation.id().equals(participant.id()) && corporation.isIndependentNation());
        };
    }
}
