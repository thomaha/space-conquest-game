package com.spaceconquest.control;

import com.spaceconquest.control.ai.IndependentCorporationDiplomacyController;
import com.spaceconquest.control.command.CommandQueue;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.DiplomaticRelation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.governance.DiplomaticParticipant;
import com.spaceconquest.engine.governance.DiplomaticPact;
import com.spaceconquest.engine.governance.DiplomaticProposal;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IndependentCorporationDiplomacyControllerTest {
    @Test
    void acceptsLicenseInNeutralRelationsAndRejectsItDuringWar() {
        var corporation = new Corporation("free_co", "Free Company", null, "station", "INDUSTRY", 1_000,
                List.of(), List.of(), List.of(), List.of("system-a"));
        var empire = new Empire("empire", "Empire", "human", "Individualist", 1_000, 0,
                List.of("system-b"), List.of(), Map.of(), List.of(), List.of());
        var requestToCorporation = proposal(DiplomaticParticipant.empire(empire.id()),
                DiplomaticParticipant.corporation(corporation.id()));
        var state = GameState.builder().empires(List.of(empire)).corporations(List.of(corporation))
                .diplomaticProposals(List.of(requestToCorporation)).build();
        var queue = new CommandQueue();
        new IndependentCorporationDiplomacyController(queue).onGameStateUpdate(state);
        var resolved = queue.drainAndExecute(state);
        assertEquals(DiplomaticProposal.STATUS_ACCEPTED, resolved.diplomaticProposals().getFirst().status());

        var coldWar = new DiplomaticRelation(empire.id(), corporation.id(),
                com.spaceconquest.engine.governance.DiplomacyProcessor.COLD_WAR, 0,
                DiplomaticParticipant.Type.EMPIRE, DiplomaticParticipant.Type.CORPORATION);
        state = state.toBuilder().diplomaticRelations(List.of(coldWar)).build();
        queue = new CommandQueue();
        new IndependentCorporationDiplomacyController(queue).onGameStateUpdate(state);
        resolved = queue.drainAndExecute(state);
        assertEquals(DiplomaticProposal.STATUS_REJECTED, resolved.diplomaticProposals().getFirst().status());

        var totalWar = new DiplomaticRelation(empire.id(), corporation.id(),
                com.spaceconquest.engine.governance.DiplomacyProcessor.TOTAL_WAR, 0,
                DiplomaticParticipant.Type.EMPIRE, DiplomaticParticipant.Type.CORPORATION);
        state = state.toBuilder().diplomaticRelations(List.of(totalWar)).build();
        queue = new CommandQueue();
        new IndependentCorporationDiplomacyController(queue).onGameStateUpdate(state);
        resolved = queue.drainAndExecute(state);
        assertEquals(DiplomaticProposal.STATUS_REJECTED, resolved.diplomaticProposals().getFirst().status());
    }

    private static DiplomaticProposal proposal(DiplomaticParticipant sender, DiplomaticParticipant receiver) {
        return new DiplomaticProposal("license", sender, receiver, DiplomaticPact.CONSTRUCTION_LICENSE,
                100, DiplomaticProposal.STATUS_PENDING);
    }
}
