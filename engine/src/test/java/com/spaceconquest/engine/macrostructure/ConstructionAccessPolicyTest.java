package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.governance.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ConstructionAccessPolicyTest {
    @TempDir Path directory;

    @Test void subsidiariesNeedParentApprovalAndRemainWithinParentTerritoryWithoutLicense() {
        var empire = empire("parent", "Individualist", List.of("home"));
        var corporation = corporation("subsidiary", "parent");
        var state = GameState.builder().solarSystems(systems("home", "unclaimed"))
                .empires(List.of(empire)).corporations(List.of(corporation)).build();
        assertTrue(ConstructionAccessPolicy.canConstruct(state, corporation.id(), "home"));
        assertTrue(ConstructionAccessPolicy.canConstruct(state, corporation.id(), "unclaimed"));
        assertEquals(ConstructionAccessPolicy.TerritoryStatus.UNCLAIMED,
                ConstructionAccessPolicy.territory(state, "unclaimed").status());
        var hive = empire("parent", "Hive Mind", List.of("home"));
        assertFalse(ConstructionAccessPolicy.canConstruct(
                GameState.builder().solarSystems(systems("home", "unclaimed"))
                        .empires(List.of(hive)).corporations(List.of(corporation)).build(),
                corporation.id(), "home"));
    }

    @Test void independentCorporationCanBuildInUnclaimedSpaceAndLicensedForeignTerritory() {
        var corporation = corporation("independent", null);
        var other = empire("other", "Individualist", List.of("foreign"));
        var unlicensed = GameState.builder().solarSystems(systems("foreign", "unclaimed"))
                .empires(List.of(other)).corporations(List.of(corporation)).build();
        assertTrue(ConstructionAccessPolicy.canConstruct(unlicensed, corporation.id(), "unclaimed"));
        assertFalse(ConstructionAccessPolicy.canConstruct(unlicensed, corporation.id(), "not-in-galaxy"));
        assertEquals(ConstructionAccessPolicy.TerritoryStatus.UNKNOWN_SYSTEM,
                ConstructionAccessPolicy.territory(unlicensed, "not-in-galaxy").status());
        assertFalse(ConstructionAccessPolicy.canConstruct(unlicensed, corporation.id(), "foreign"));
        var atWar = unlicensed.toBuilder().diplomaticRelations(List.of(new DiplomaticRelation(corporation.id(),
                other.id(), DiplomacyProcessor.TOTAL_WAR, 0, DiplomaticParticipant.Type.CORPORATION,
                DiplomaticParticipant.Type.EMPIRE))).build();
        assertTrue(ConstructionAccessPolicy.canConstruct(atWar, corporation.id(), "foreign"));
        var coldWar = unlicensed.toBuilder().diplomaticRelations(List.of(new DiplomaticRelation(corporation.id(),
                other.id(), DiplomacyProcessor.COLD_WAR, 0, DiplomaticParticipant.Type.CORPORATION,
                DiplomaticParticipant.Type.EMPIRE))).build();
        assertFalse(ConstructionAccessPolicy.canConstruct(coldWar, corporation.id(), "foreign"),
                "A cold-war posture is not a declared war that grants construction access.");
        var license = license(DiplomaticParticipant.corporation(corporation.id()),
                DiplomaticParticipant.empire(other.id()));
        var licensed = unlicensed.toBuilder().diplomaticProposals(List.of(license)).build();
        assertTrue(ConstructionAccessPolicy.canConstruct(licensed, corporation.id(), "foreign"));
        assertFalse(ConstructionAccessPolicy.canConstruct(unlicensed.toBuilder()
                .diplomaticProposals(List.of(license.withStatus(DiplomaticProposal.STATUS_REVOKED))).build(),
                corporation.id(), "foreign"));
    }

    @Test void independentCorporateTerritoryIsOwnedAndSurvivesAccountUpdates() {
        var builder = corporation("builder", null, List.of("own-system"));
        var other = corporation("other", null, List.of("other-system"));
        var state = GameState.builder().solarSystems(systems("own-system", "other-system"))
                .corporations(List.of(builder, other)).build();
        assertEquals(DiplomaticParticipant.corporation(builder.id()),
                ConstructionAccessPolicy.sovereignForSystem(state, "own-system"));
        assertNull(ConstructionAccessPolicy.sovereignForSystem(state, "unknown-system"));
        assertEquals(ConstructionAccessPolicy.TerritoryStatus.SOVEREIGN,
                ConstructionAccessPolicy.territory(state, "own-system").status());
        assertTrue(ConstructionAccessPolicy.canConstruct(state, builder.id(), "own-system"));
        assertFalse(ConstructionAccessPolicy.canConstruct(state, builder.id(), "other-system"));
        var license = license(DiplomaticParticipant.corporation(builder.id()),
                DiplomaticParticipant.corporation(other.id()));
        state = state.toBuilder().diplomaticProposals(List.of(license)).build();
        assertTrue(ConstructionAccessPolicy.canConstruct(state, builder.id(), "other-system"));

        var paid = com.spaceconquest.engine.economy.BusinessCash.change(state, builder.id(), -100);
        var reloaded = new com.fasterxml.jackson.databind.ObjectMapper().convertValue(paid.corporations().getFirst(),
                Corporation.class);
        assertEquals(List.of("own-system"), reloaded.controlledSystemIds());
        assertTrue(ConstructionAccessPolicy.canConstruct(paid, builder.id(), "own-system"));
    }

    @Test void corporationWithMissingParentCannotActAsAnIndependentSovereign() {
        var orphan = corporation("orphan", "missing-parent", List.of("claimed-system"));
        var state = GameState.builder().solarSystems(systems("claimed-system", "unclaimed"))
                .corporations(List.of(orphan)).build();

        assertNull(ConstructionAccessPolicy.sovereignForSystem(state, "claimed-system"));
        assertFalse(ConstructionAccessPolicy.canConstruct(state, orphan.id(), "claimed-system"));
        assertFalse(ConstructionAccessPolicy.canConstruct(state, orphan.id(), "unclaimed"));
    }

    @Test void empireTerritoryTakesPrecedenceOverConflictingCorporateHoldingData() {
        var empire = empire("empire", "Individualist", List.of("shared-system"));
        var corporation = corporation("corporation", null, List.of("shared-system"));
        var builder = corporation("builder", null);
        var state = GameState.builder().solarSystems(systems("shared-system"))
                .empires(List.of(empire)).corporations(List.of(corporation, builder)).build();

        assertEquals(DiplomaticParticipant.empire(empire.id()),
                ConstructionAccessPolicy.sovereignForSystem(state, "shared-system"));
        assertFalse(ConstructionAccessPolicy.canConstruct(state, builder.id(), "shared-system"));
        var license = license(DiplomaticParticipant.corporation(builder.id()),
                DiplomaticParticipant.empire(empire.id()));
        assertTrue(ConstructionAccessPolicy.canConstruct(state.toBuilder()
                .diplomaticProposals(List.of(license)).build(), builder.id(), "shared-system"));
    }

    @Test void overlappingEmpireClaimsBlockConstructionUntilSovereigntyIsResolved() {
        var first = empire("first", "Individualist", List.of("shared-system"));
        var second = empire("second", "Individualist", List.of("shared-system"));
        var independent = corporation("independent", null);
        var state = GameState.builder().solarSystems(systems("shared-system"))
                .empires(List.of(first, second)).corporations(List.of(independent)).build();

        assertNull(ConstructionAccessPolicy.sovereignForSystem(state, "shared-system"));
        assertEquals(ConstructionAccessPolicy.TerritoryStatus.DISPUTED,
                ConstructionAccessPolicy.territory(state, "shared-system").status());
        assertFalse(ConstructionAccessPolicy.canConstruct(state, first.id(), "shared-system"));
        assertFalse(ConstructionAccessPolicy.canConstruct(state, independent.id(), "shared-system"));
        var reversed = state.toBuilder().empires(List.of(second, first)).build();
        assertNull(ConstructionAccessPolicy.sovereignForSystem(reversed, "shared-system"));
    }

    @Test void independentCorporateTerritorySurvivesCurrentFormatSaveAndLoad() throws Exception {
        var corporation = corporation("independent", null, List.of("system-a", "system-b"));
        var systems = List.of(system("system-a"), system("system-b"));
        var state = GameState.builder().solarSystems(systems).corporations(List.of(corporation)).build();
        var saves = new SaveGameManager(directory);
        var path = saves.save("corporate-territory", state, 1, GameClock.START_TIME.toString());

        var loaded = saves.load(path.toFile()).toGameState(state.turn(), state.status());

        assertEquals(List.of("system-a", "system-b"), loaded.corporations().getFirst().controlledSystemIds());
    }

    @Test void acceptedConstructionLicenseSurvivesCurrentFormatSaveAndLoad() throws Exception {
        var corporation = corporation("independent", null);
        var owner = empire("owner", "Individualist", List.of("foreign-system"));
        var license = license(DiplomaticParticipant.corporation(corporation.id()),
                DiplomaticParticipant.empire(owner.id()));
        var state = GameState.builder().solarSystems(systems("foreign-system"))
                .empires(List.of(owner)).corporations(List.of(corporation))
                .diplomaticProposals(List.of(license)).build();
        var saves = new SaveGameManager(directory);
        var path = saves.save("corporate-construction-license", state, 1, GameClock.START_TIME.toString());

        var loaded = saves.load(path.toFile()).toGameState(state.turn(), state.status());

        assertTrue(ConstructionAccessPolicy.canConstruct(loaded, corporation.id(), "foreign-system"));
    }

    @Test void subsidiaryUsesParentLicenseAndWarAlsoGrantsAccessToForeignTerritory() {
        var parent = empire("parent", "Individualist", List.of("home"));
        var other = empire("other", "Individualist", List.of("foreign"));
        var corporation = corporation("subsidiary", parent.id());
        var proposal = license(DiplomaticParticipant.empire(parent.id()), DiplomaticParticipant.empire(other.id()));
        var state = GameState.builder().solarSystems(systems("home", "foreign"))
                .empires(List.of(parent, other)).corporations(List.of(corporation))
                .diplomaticProposals(List.of(proposal)).build();
        assertTrue(ConstructionAccessPolicy.canConstruct(state, corporation.id(), "foreign"));
        var atWar = state.toBuilder().diplomaticRelations(List.of(new DiplomaticRelation(parent.id(), other.id(),
                DiplomacyProcessor.TOTAL_WAR, 0))).diplomaticProposals(List.of()).build();
        assertTrue(ConstructionAccessPolicy.canConstruct(atWar, corporation.id(), "foreign"));
    }

    @Test void empireAtWarWithIndependentCorporateSovereignCanConstructInItsTerritory() {
        var empire = empire("empire", "Individualist", List.of("home"));
        var corporation = corporation("sovereign-corporation", null, List.of("corporate-system"));
        var state = GameState.builder().solarSystems(systems("home", "corporate-system"))
                .empires(List.of(empire)).corporations(List.of(corporation)).build();

        assertFalse(ConstructionAccessPolicy.canConstruct(state, empire.id(), "corporate-system"));
        var coldWar = state.toBuilder().diplomaticRelations(List.of(new DiplomaticRelation(empire.id(),
                corporation.id(), DiplomacyProcessor.COLD_WAR, 0, DiplomaticParticipant.Type.EMPIRE,
                DiplomaticParticipant.Type.CORPORATION))).build();
        assertFalse(ConstructionAccessPolicy.canConstruct(coldWar, empire.id(), "corporate-system"));
        var totalWar = state.toBuilder().diplomaticRelations(List.of(new DiplomaticRelation(empire.id(),
                corporation.id(), DiplomacyProcessor.TOTAL_WAR, 0, DiplomaticParticipant.Type.EMPIRE,
                DiplomaticParticipant.Type.CORPORATION))).build();

        assertTrue(ConstructionAccessPolicy.canConstruct(totalWar, empire.id(), "corporate-system"));
    }

    private static Empire empire(String id, String society, List<String> territory) {
        return new Empire(id, id, "human", society, 1_000_000, 0, territory,
                List.of(), Map.of(), List.of(), List.of());
    }

    private static Corporation corporation(String id, String parentId) {
        return new Corporation(id, id, parentId, "home", "INDUSTRY", 1_000_000,
                List.of(), List.of(), List.of());
    }

    private static Corporation corporation(String id, String parentId, List<String> territory) {
        return new Corporation(id, id, parentId, "home", "INDUSTRY", 1_000_000,
                List.of(), List.of(), List.of(), territory);
    }

    private static DiplomaticProposal license(DiplomaticParticipant builder, DiplomaticParticipant territoryOwner) {
        return new DiplomaticProposal("license", builder, territoryOwner, DiplomaticPact.CONSTRUCTION_LICENSE,
                Long.MAX_VALUE, DiplomaticProposal.STATUS_ACCEPTED);
    }

    private static SolarSystem system(String id) {
        return new SolarSystem(id, id, "", 0, 0, 0, 1.989e30, 1_392_700, "yellow", List.of(), List.of());
    }

    private static List<SolarSystem> systems(String... ids) {
        return java.util.Arrays.stream(ids).map(ConstructionAccessPolicyTest::system).toList();
    }
}
