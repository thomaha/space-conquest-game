package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.DiplomaticPact;
import com.spaceconquest.engine.governance.DiplomaticProposal;
import com.spaceconquest.engine.governance.DiplomacyProcessor;
import com.spaceconquest.engine.governance.DiplomaticParticipant;
import com.spaceconquest.engine.galaxy.SensorSharing;

import java.util.ArrayList;
import java.util.List;

/** Resolves a pending diplomatic proposal on behalf of its receiving empire. */
public record ResolveDiplomaticProposalCommand(
        String proposalId,
        String receiverEmpireId,
        boolean accepted,
        DiplomaticParticipant.Type receiverType
) implements GameCommand {

    public ResolveDiplomaticProposalCommand(String proposalId, String receiverEmpireId, boolean accepted) {
        this(proposalId, receiverEmpireId, accepted, DiplomaticParticipant.Type.EMPIRE);
    }

    public static ResolveDiplomaticProposalCommand forReceiver(String proposalId, DiplomaticParticipant receiver,
                                                                boolean accepted) {
        return new ResolveDiplomaticProposalCommand(proposalId, receiver == null ? null : receiver.id(), accepted,
                receiver == null ? null : receiver.type());
    }

    @Override
    public boolean validate(GameState state) {
        if (state == null || proposalId == null || receiverEmpireId == null || receiverType == null) return false;
        return state.diplomaticProposals().stream().anyMatch(proposal ->
                proposalId.equals(proposal.id())
                        && new DiplomaticParticipant(receiverType, receiverEmpireId).equals(proposal.receiver())
                        && proposal.isPendingAtTurn(state.turn())
                        && validParties(state, proposal)
                        && (!accepted || !DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(
                        new DiplomacyProcessor().getDiplomaticTier(proposal.sender(), proposal.receiver(),
                                state.diplomaticRelations())))
                        && (!accepted || !DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE
                        .equalsIgnoreCase(proposal.proposalType())
                        || com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                        .militaryLicenseTrustSatisfied(state, proposal.sender(), proposal.receiver())));
    }

    private static boolean validParties(GameState state, DiplomaticProposal proposal) {
        if (DiplomaticPact.SENSOR_DATA_SHARING.equalsIgnoreCase(proposal.proposalType())) {
            return proposal.senderType() == DiplomaticParticipant.Type.EMPIRE
                    && proposal.receiverType() == DiplomaticParticipant.Type.EMPIRE
                    && SensorSharing.partyExists(state, proposal.senderEmpireId())
                    && SensorSharing.partyExists(state, proposal.receiverEmpireId());
        }
        return exists(state, proposal.sender()) && exists(state, proposal.receiver());
    }

    private static boolean exists(GameState state, DiplomaticParticipant party) {
        return switch (party.type()) {
            case EMPIRE -> state.empires().stream().anyMatch(empire -> empire.id().equals(party.id()));
            case CORPORATION -> state.corporations().stream().anyMatch(corporation ->
                    corporation.id().equals(party.id()) && corporation.isIndependentNation());
        };
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        DiplomaticProposal selected = state.diplomaticProposals().stream()
                .filter(proposal -> proposalId.equals(proposal.id())).findFirst().orElseThrow();
        String status = accepted ? DiplomaticProposal.STATUS_ACCEPTED : DiplomaticProposal.STATUS_REJECTED;
        List<DiplomaticProposal> updated = new ArrayList<>(state.diplomaticProposals().stream()
                .map(proposal -> proposalId.equals(proposal.id())
                        ? proposal.withStatus(status)
                        : proposal)
                .toList());
        GameState resolved = state.toBuilder().diplomaticProposals(updated).build();
        if (!accepted) return resolved;
        if (DiplomaticPact.SENSOR_DATA_SHARING.equalsIgnoreCase(selected.proposalType())
                || DiplomaticPact.CIVILIAN_CONSTRUCTION_LICENSE.equalsIgnoreCase(selected.proposalType())
                || DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE.equalsIgnoreCase(selected.proposalType())) return resolved;

        String tier = DiplomaticPact.MUTUAL_TRADE_AGREEMENT.equalsIgnoreCase(selected.proposalType())
                ? DiplomacyProcessor.COMMERCIAL_ALLIANCE
                : DiplomacyProcessor.INTEGRATED_FEDERATION;
        return SetDiplomaticTierCommand.forParticipants(selected.sender(), selected.receiver(), tier)
                .apply(resolved);
    }
}
