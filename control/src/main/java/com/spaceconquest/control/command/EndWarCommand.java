package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.DiplomacyProcessor;
import com.spaceconquest.engine.governance.DiplomaticParticipant;

/** Ends an active bilateral war and returns the relation to neutrality. */
public record EndWarCommand(String empireAId, String empireBId,
                             DiplomaticParticipant.Type partyAType,
                             DiplomaticParticipant.Type partyBType) implements GameCommand {
    public EndWarCommand(String empireAId, String empireBId) {
        this(empireAId, empireBId, DiplomaticParticipant.Type.EMPIRE, DiplomaticParticipant.Type.EMPIRE);
    }

    public static EndWarCommand forParticipants(DiplomaticParticipant partyA, DiplomaticParticipant partyB) {
        return new EndWarCommand(partyA == null ? null : partyA.id(), partyB == null ? null : partyB.id(),
                partyA == null ? null : partyA.type(), partyB == null ? null : partyB.type());
    }

    @Override
    public boolean validate(GameState state) {
        if (state == null || empireAId == null || empireBId == null || empireAId.isBlank() || empireBId.isBlank()
                || partyAType == null || partyBType == null) {
            return false;
        }
        DiplomaticParticipant partyA = new DiplomaticParticipant(partyAType, empireAId);
        DiplomaticParticipant partyB = new DiplomaticParticipant(partyBType, empireBId);
        return !partyA.equals(partyB) && exists(state, partyA) && exists(state, partyB)
                && DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(
                new DiplomacyProcessor().getDiplomaticTier(partyA, partyB, state.diplomaticRelations()));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        return SetDiplomaticTierCommand.forParticipants(new DiplomaticParticipant(partyAType, empireAId),
                new DiplomaticParticipant(partyBType, empireBId), DiplomacyProcessor.NEUTRAL).apply(state);
    }

    private static boolean exists(GameState state, DiplomaticParticipant party) {
        return switch (party.type()) {
            case EMPIRE -> state.empires().stream().anyMatch(empire -> empire.id().equals(party.id()));
            case CORPORATION -> state.corporations().stream().anyMatch(corporation ->
                    corporation.id().equals(party.id()) && corporation.isIndependentNation());
        };
    }
}
