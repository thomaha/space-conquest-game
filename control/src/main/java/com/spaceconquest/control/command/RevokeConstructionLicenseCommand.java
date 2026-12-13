package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.*;

/** Either signatory can revoke an accepted territorial construction license. */
public record RevokeConstructionLicenseCommand(String licenseId, DiplomaticParticipant party) implements GameCommand {
    @Override public boolean validate(GameState state) {
        return state != null && licenseId != null && party != null
                && state.diplomaticProposals().stream().anyMatch(proposal -> licenseId.equals(proposal.id())
                && isConstructionLicense(proposal.proposalType())
                && DiplomaticProposal.STATUS_ACCEPTED.equals(proposal.status())
                && (party.equals(proposal.sender()) || party.equals(proposal.receiver())));
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        return state.toBuilder().diplomaticProposals(state.diplomaticProposals().stream()
                .map(proposal -> licenseId.equals(proposal.id())
                        ? proposal.withStatus(DiplomaticProposal.STATUS_REVOKED) : proposal).toList()).build();
    }

    private static boolean isConstructionLicense(String type) {
        return DiplomaticPact.CIVILIAN_CONSTRUCTION_LICENSE.equalsIgnoreCase(type)
                || DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE.equalsIgnoreCase(type);
    }
}
