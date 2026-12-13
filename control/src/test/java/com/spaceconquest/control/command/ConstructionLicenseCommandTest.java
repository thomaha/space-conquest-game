package com.spaceconquest.control.command;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.governance.*;
import com.spaceconquest.engine.macrostructure.ConstructionAccessPolicy;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ConstructionLicenseCommandTest {
    @Test void independentCorporationCanRequestAndRevokeAConstructionLicense() {
        var builder = new Corporation("builder", "Builder", null, "unclaimed", "INDUSTRY", 1e6,
                List.of(), List.of(), List.of());
        var grantor = new Empire("grantor", "Grantor", "human", "Individualist", 1e6, 0,
                List.of("foreign"), List.of(), Map.of(), List.of(), List.of());
        var state = GameState.builder().solarSystems(List.of(system("foreign")))
                .empires(List.of(grantor)).corporations(List.of(builder)).build();
        assertFalse(ConstructionAccessPolicy.canConstruct(state, builder.id(), "foreign"));
        var builderParty = DiplomaticParticipant.corporation(builder.id());
        var grantorParty = DiplomaticParticipant.empire(grantor.id());
        var request = ProposeDiplomaticPactCommand.forParties(builderParty, grantorParty,
                DiplomaticPact.CONSTRUCTION_LICENSE);
        assertTrue(request.validate(state));
        state = request.apply(state);
        var proposal = state.diplomaticProposals().getFirst();
        assertTrue(new ResolveDiplomaticProposalCommand(proposal.id(), grantor.id(), true).validate(state));
        state = new ResolveDiplomaticProposalCommand(proposal.id(), grantor.id(), true).apply(state);
        assertTrue(ConstructionAccessPolicy.canConstruct(state, builder.id(), "foreign"));
        assertTrue(ConstructionAccessPolicy.canConstruct(state, builder.id(), "foreign",
                ConstructionAccessPolicy.ConstructionType.CIVILIAN));
        assertFalse(ConstructionAccessPolicy.canConstruct(state, builder.id(), "foreign",
                ConstructionAccessPolicy.ConstructionType.MILITARY),
                "A civilian permit must not allow military construction.");
        assertTrue(state.diplomaticRelations().isEmpty(), "A construction license must not alter diplomatic posture.");
        var atWar = SetDiplomaticTierCommand.forParticipants(builderParty, grantorParty,
                DiplomacyProcessor.TOTAL_WAR).apply(state);
        assertTrue(ConstructionAccessPolicy.canConstruct(atWar, builder.id(), "foreign"));
        var peace = EndWarCommand.forParticipants(builderParty, grantorParty).apply(atWar);
        assertTrue(ConstructionAccessPolicy.canConstruct(peace, builder.id(), "foreign"),
                "A valid construction license remains in force after war ends.");
        var revoke = new RevokeConstructionLicenseCommand(proposal.id(), builderParty);
        assertTrue(revoke.validate(peace));
        assertFalse(ConstructionAccessPolicy.canConstruct(revoke.apply(peace), builder.id(), "foreign"));
    }

    @Test void militaryLicenseRequiresCommercialAllianceAndWorksBetweenEmpires() {
        var builder = new Empire("builder", "Builder", "human", "Individualist", 1e6, 0,
                List.of("home"), List.of(), Map.of(), List.of(), List.of());
        var sovereign = new Empire("sovereign", "Sovereign", "human", "Individualist", 1e6, 0,
                List.of("foreign"), List.of(), Map.of(), List.of(), List.of());
        var builderParty = DiplomaticParticipant.empire(builder.id());
        var sovereignParty = DiplomaticParticipant.empire(sovereign.id());
        var state = GameState.builder().solarSystems(List.of(system("home"), system("foreign")))
                .empires(List.of(builder, sovereign)).build();
        var proposalCommand = ProposeDiplomaticPactCommand.forParties(builderParty, sovereignParty,
                DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE);
        assertTrue(proposalCommand.validate(state));
        state = proposalCommand.apply(state);
        var proposal = state.diplomaticProposals().getFirst();
        var accept = ResolveDiplomaticProposalCommand.forReceiver(proposal.id(), sovereignParty, true);
        assertFalse(accept.validate(state), "Neutral parties cannot accept military construction licenses.");

        state = SetDiplomaticTierCommand.forParticipants(builderParty, sovereignParty,
                DiplomacyProcessor.COMMERCIAL_ALLIANCE).apply(state);
        assertTrue(accept.validate(state));
        state = accept.apply(state);
        assertTrue(ConstructionAccessPolicy.canConstruct(state, builder.id(), "foreign",
                ConstructionAccessPolicy.ConstructionType.CIVILIAN));
        assertTrue(ConstructionAccessPolicy.canConstruct(state, builder.id(), "foreign",
                ConstructionAccessPolicy.ConstructionType.MILITARY));
    }

    @Test void aParentEmpireCanRequestTerritorialConstructionForApprovedAffiliatedCorporations() {
        var parent = new Empire("parent", "Parent", "human", "Individualist", 1e6, 0,
                List.of("home"), List.of(), Map.of(), List.of(), List.of());
        var grantor = new Empire("grantor", "Grantor", "human", "Individualist", 1e6, 0,
                List.of("foreign"), List.of(), Map.of(), List.of(), List.of());
        var subsidiary = new Corporation("subsidiary", "Subsidiary", parent.id(), "home", "INDUSTRY", 1e6,
                List.of(), List.of(), List.of());
        var state = GameState.builder().solarSystems(List.of(system("home"), system("foreign")))
                .empires(List.of(parent, grantor)).corporations(List.of(subsidiary)).build();
        var request = new ProposeDiplomaticPactCommand(parent.id(), grantor.id(), DiplomaticPact.CONSTRUCTION_LICENSE);
        state = request.apply(state);
        var proposal = state.diplomaticProposals().getFirst();
        state = new ResolveDiplomaticProposalCommand(proposal.id(), grantor.id(), true).apply(state);
        assertTrue(ConstructionAccessPolicy.canConstruct(state, subsidiary.id(), "foreign"));
        var hiveParent = new Empire("parent", "Parent", "human", "Hive Mind", 1e6, 0,
                List.of("home"), List.of(), Map.of(), List.of(), List.of());
        var restricted = state.toBuilder().empires(List.of(hiveParent, grantor)).build();
        assertFalse(ConstructionAccessPolicy.canConstruct(restricted, subsidiary.id(), "foreign"));
    }

    @Test void parentEmpireCanGrantAndRevokeItsSubsidiaryMilitaryShipbuildingLicense() {
        var parent = new Empire("parent", "Parent", "human", "Individualist", 1e6, 0,
                List.of("home"), List.of(), Map.of(), List.of(), List.of());
        var subsidiary = new Corporation("subsidiary", "Subsidiary", parent.id(), "home", "INDUSTRY", 1e6,
                List.of(), List.of(), List.of());
        var state = GameState.builder().solarSystems(List.of(system("home")))
                .empires(List.of(parent)).corporations(List.of(subsidiary)).build();
        var grant = new SetCorporateMilitaryShipbuildingLicenseCommand(parent.id(), subsidiary.id(), true);
        assertTrue(grant.validate(state));
        assertFalse(new SetCorporateMilitaryShipbuildingLicenseCommand("foreign", subsidiary.id(), true)
                .validate(state), "Only the corporation's recorded parent can grant its license.");
        state = grant.apply(state);
        assertEquals(parent.id(), state.corporateMilitaryShipbuildingLicenses().get(subsidiary.id()));

        var revoke = new SetCorporateMilitaryShipbuildingLicenseCommand(parent.id(), subsidiary.id(), false);
        assertTrue(revoke.validate(state));
        state = revoke.apply(state);
        assertFalse(state.corporateMilitaryShipbuildingLicenses().containsKey(subsidiary.id()));

        assertFalse(ProposeDiplomaticPactCommand.forParties(DiplomaticParticipant.corporation(subsidiary.id()),
                DiplomaticParticipant.empire(parent.id()), DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE)
                .validate(state), "Subsidiaries are not separate diplomatic actors.");
    }

    private static SolarSystem system(String id) {
        return new SolarSystem(id, id, "", 0, 0, 0, 1.989e30, 1_392_700, "yellow", List.of(), List.of());
    }
}
