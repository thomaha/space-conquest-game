package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.DiplomacyProcessor;
import com.spaceconquest.engine.governance.DiplomaticPact;
import com.spaceconquest.engine.governance.DiplomaticProposal;
import com.spaceconquest.engine.governance.DiplomaticParticipant;
import com.spaceconquest.engine.galaxy.SensorSharing;

import java.util.ArrayList;
import java.util.UUID;

/**
 * Command to dispatch an official diplomatic proposal seeking to ratify a bilateral treaty.
 */
public record ProposeDiplomaticPactCommand(
        String senderEmpireId,
        String receiverEmpireId,
        String pactType,
        DiplomaticParticipant.Type senderType,
        DiplomaticParticipant.Type receiverType
) implements GameCommand {

    public ProposeDiplomaticPactCommand(String senderEmpireId, String receiverEmpireId, String pactType) {
        this(senderEmpireId, receiverEmpireId, pactType, DiplomaticParticipant.Type.EMPIRE,
                DiplomaticParticipant.Type.EMPIRE);
    }

    public static ProposeDiplomaticPactCommand forParties(DiplomaticParticipant sender,
                                                           DiplomaticParticipant receiver, String pactType) {
        return new ProposeDiplomaticPactCommand(sender == null ? null : sender.id(),
                receiver == null ? null : receiver.id(), pactType,
                sender == null ? null : sender.type(), receiver == null ? null : receiver.type());
    }

    @Override
    public boolean validate(GameState state) {
        if (state == null || senderEmpireId == null || receiverEmpireId == null || pactType == null) {
            return false;
        }
        if (senderEmpireId.isBlank() || receiverEmpireId.isBlank() || senderType == null || receiverType == null
                || senderEmpireId.equals(receiverEmpireId) && senderType == receiverType) return false;
        if (DiplomaticPact.SENSOR_DATA_SHARING.equalsIgnoreCase(pactType)) {
            if (senderType != DiplomaticParticipant.Type.EMPIRE || receiverType != DiplomaticParticipant.Type.EMPIRE) {
                return false;
            }
            boolean empireParty = state.empires().stream().anyMatch(empire -> empire.id().equals(senderEmpireId) || empire.id().equals(receiverEmpireId));
            return empireParty && SensorSharing.partyExists(state, senderEmpireId) && SensorSharing.partyExists(state, receiverEmpireId)
                    && !SensorSharing.atWar(state, senderEmpireId, receiverEmpireId)
                    && !SensorSharing.agreement(state, senderEmpireId, receiverEmpireId)
                    && state.diplomaticProposals().stream().noneMatch(proposal -> proposal.isPendingAtTurn(state.turn())
                    && SensorSharing.between(proposal, senderEmpireId, receiverEmpireId));
        }

        boolean senderExists = exists(state, new DiplomaticParticipant(senderType, senderEmpireId));
        boolean receiverExists = exists(state, new DiplomaticParticipant(receiverType, receiverEmpireId));
        boolean supportedPact = DiplomaticPact.MUTUAL_TRADE_AGREEMENT.equalsIgnoreCase(pactType)
                || DiplomaticPact.DEFENSIVE_PACT.equalsIgnoreCase(pactType)
                || DiplomaticPact.CIVILIAN_CONSTRUCTION_LICENSE.equalsIgnoreCase(pactType)
                || DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE.equalsIgnoreCase(pactType)
                || DiplomacyProcessor.INTEGRATED_FEDERATION.equalsIgnoreCase(pactType);
        boolean atWar = DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(
                new DiplomacyProcessor().getDiplomaticTier(new DiplomaticParticipant(senderType, senderEmpireId),
                        new DiplomaticParticipant(receiverType, receiverEmpireId),
                        state.diplomaticRelations()));
        boolean alreadyPending = state.diplomaticProposals().stream().anyMatch(proposal ->
                proposal.isPendingAtTurn(state.turn())
                        && ((proposal.sender().equals(new DiplomaticParticipant(senderType, senderEmpireId))
                        && proposal.receiver().equals(new DiplomaticParticipant(receiverType, receiverEmpireId)))
                        || (proposal.sender().equals(new DiplomaticParticipant(receiverType, receiverEmpireId))
                        && proposal.receiver().equals(new DiplomaticParticipant(senderType, senderEmpireId)))));
        boolean alreadyGranted = isConstructionLicense(pactType)
                && state.diplomaticProposals().stream().anyMatch(proposal ->
                pactType.equalsIgnoreCase(proposal.proposalType())
                        && DiplomaticProposal.STATUS_ACCEPTED.equals(proposal.status())
                        && proposal.sender().equals(new DiplomaticParticipant(senderType, senderEmpireId))
                        && proposal.receiver().equals(new DiplomaticParticipant(receiverType, receiverEmpireId)));
        return senderExists && receiverExists && supportedPact && !atWar && !alreadyPending && !alreadyGranted;
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) {
            return state;
        }

        DiplomaticProposal proposal = new DiplomaticProposal(
                "prop_" + UUID.randomUUID(),
                new DiplomaticParticipant(senderType, senderEmpireId),
                new DiplomaticParticipant(receiverType, receiverEmpireId),
                pactType,
                state.turn() + DiplomaticProposal.DEFAULT_DURATION_TURNS,
                DiplomaticProposal.STATUS_PENDING
        );
        ArrayList<DiplomaticProposal> proposals = new ArrayList<>(state.diplomaticProposals());
        proposals.add(proposal);
        return state.toBuilder().diplomaticProposals(proposals).build();
    }

    private static boolean exists(GameState state, DiplomaticParticipant party) {
        return switch (party.type()) {
            case EMPIRE -> state.empires().stream().anyMatch(empire -> empire.id().equals(party.id()));
            case CORPORATION -> state.corporations().stream().anyMatch(corporation ->
                    corporation.id().equals(party.id()) && corporation.isIndependentNation());
        };
    }

    private static boolean isConstructionLicense(String pactType) {
        return DiplomaticPact.CIVILIAN_CONSTRUCTION_LICENSE.equalsIgnoreCase(pactType)
                || DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE.equalsIgnoreCase(pactType);
    }
}
