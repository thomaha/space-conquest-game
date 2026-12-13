package com.spaceconquest.control.ai;

import com.spaceconquest.control.Controller;
import com.spaceconquest.control.command.CommandQueue;
import com.spaceconquest.control.command.ResolveDiplomaticProposalCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.DiplomaticParticipant;
import com.spaceconquest.engine.governance.DiplomaticPact;
import com.spaceconquest.engine.governance.DiplomacyProcessor;

/** Resolves construction-license proposals addressed to independent corporations. */
public final class IndependentCorporationDiplomacyController implements Controller {
    private final CommandQueue commandQueue;
    private final DiplomacyProcessor diplomacy = new DiplomacyProcessor();

    public IndependentCorporationDiplomacyController(CommandQueue commandQueue) {
        this.commandQueue = commandQueue;
    }

    @Override
    public void onGameStateUpdate(GameState state) {
        if (state == null || commandQueue == null) return;
        state.diplomaticProposals().stream()
                .filter(proposal -> proposal.receiverType() == DiplomaticParticipant.Type.CORPORATION)
                .filter(proposal -> isConstructionLicense(proposal.proposalType()))
                .filter(proposal -> proposal.isPendingAtTurn(state.turn()))
                .filter(proposal -> state.corporations().stream().anyMatch(corporation ->
                        corporation.id().equals(proposal.receiverEmpireId())
                                && corporation.isIndependentNation()))
                .forEach(proposal -> commandQueue.submit(resolve(state, proposal)));
    }

    private ResolveDiplomaticProposalCommand resolve(GameState state,
                                                       com.spaceconquest.engine.governance.DiplomaticProposal proposal) {
        String tier = diplomacy.getDiplomaticTier(proposal.sender(), proposal.receiver(),
                state.diplomaticRelations());
        boolean militaryLicense = DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE
                .equalsIgnoreCase(proposal.proposalType());
        boolean accepted = !DiplomacyProcessor.COLD_WAR.equalsIgnoreCase(tier)
                && !DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(tier)
                && (!militaryLicense || com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy
                .militaryLicenseTrustSatisfied(state, proposal.sender(), proposal.receiver()));
        return ResolveDiplomaticProposalCommand.forReceiver(proposal.id(), proposal.receiver(), accepted);
    }

    private static boolean isConstructionLicense(String type) {
        return DiplomaticPact.CIVILIAN_CONSTRUCTION_LICENSE.equalsIgnoreCase(type)
                || DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE.equalsIgnoreCase(type);
    }
}
