package com.spaceconquest.control.command;

import com.spaceconquest.engine.DiplomaticRelation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.DiplomacyProcessor;
import com.spaceconquest.engine.governance.DiplomaticProposal;
import com.spaceconquest.engine.governance.DiplomaticParticipant;

import java.util.List;

/**
 * Command to set or transition the bilateral diplomatic relation tier between two empires.
 */
public record SetDiplomaticTierCommand(
        String empireAId,
        String empireBId,
        String newTier,
        DiplomaticParticipant.Type partyAType,
        DiplomaticParticipant.Type partyBType
) implements GameCommand {

    public SetDiplomaticTierCommand(String empireAId, String empireBId, String newTier) {
        this(empireAId, empireBId, newTier, DiplomaticParticipant.Type.EMPIRE,
                DiplomaticParticipant.Type.EMPIRE);
    }

    public static SetDiplomaticTierCommand forParticipants(DiplomaticParticipant partyA,
                                                            DiplomaticParticipant partyB, String newTier) {
        return new SetDiplomaticTierCommand(partyA == null ? null : partyA.id(),
                partyB == null ? null : partyB.id(), newTier,
                partyA == null ? null : partyA.type(), partyB == null ? null : partyB.type());
    }

    private static final DiplomacyProcessor diplomacyProcessor = new DiplomacyProcessor();

    @Override
    public boolean validate(GameState state) {
        if (state == null || empireAId == null || empireBId == null || newTier == null) return false;
        if (empireAId.isBlank() || empireBId.isBlank()) return false;
        if (partyAType == null || partyBType == null) return false;
        DiplomaticParticipant partyA = new DiplomaticParticipant(partyAType, empireAId);
        DiplomaticParticipant partyB = new DiplomaticParticipant(partyBType, empireBId);
        if (partyA.equals(partyB)) return false;
        return exists(state, partyA) && exists(state, partyB);
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;

        List<DiplomaticRelation> updatedRelations = diplomacyProcessor.setDiplomaticTier(
                new DiplomaticParticipant(partyAType, empireAId),
                new DiplomaticParticipant(partyBType, empireBId),
                newTier,
                state.diplomaticRelations()
        );

        GameState updated = state.toBuilder()
                .diplomaticRelations(updatedRelations)
                .build();
        if (!DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(newTier)) return updated;

        List<DiplomaticProposal> proposals = updated.diplomaticProposals().stream()
                .map(proposal -> com.spaceconquest.engine.governance.DiplomaticPact.SENSOR_DATA_SHARING.equalsIgnoreCase(proposal.proposalType())
                        && DiplomaticProposal.STATUS_ACCEPTED.equals(proposal.status())
                        && proposal.senderType() == partyAType && proposal.receiverType() == partyBType
                        && com.spaceconquest.engine.galaxy.SensorSharing.atWar(updated, proposal.senderEmpireId(), proposal.receiverEmpireId())
                        ? proposal.withStatus(DiplomaticProposal.STATUS_REVOKED)
                        : isPendingProposalBetween(proposal, empireAId, empireBId, updated.turn())
                        ? proposal.withStatus(DiplomaticProposal.STATUS_REJECTED)
                        : proposal)
                .toList();
        return updated.toBuilder().diplomaticProposals(proposals).build();
    }

    private boolean isPendingProposalBetween(DiplomaticProposal proposal, String empireAId, String empireBId,
                                             long currentTurn) {
        if (!proposal.isPendingAtTurn(currentTurn)) return false;
        DiplomaticParticipant partyA = new DiplomaticParticipant(partyAType, empireAId);
        DiplomaticParticipant partyB = new DiplomaticParticipant(partyBType, empireBId);
        return (partyA.equals(proposal.sender()) && partyB.equals(proposal.receiver()))
                || (partyB.equals(proposal.sender()) && partyA.equals(proposal.receiver()));
    }

    private static boolean exists(GameState state, DiplomaticParticipant party) {
        return switch (party.type()) {
            case EMPIRE -> state.empires().stream().anyMatch(empire -> empire.id().equals(party.id()));
            case CORPORATION -> state.corporations().stream().anyMatch(corporation ->
                    corporation.id().equals(party.id()) && corporation.isIndependentNation());
        };
    }
}
