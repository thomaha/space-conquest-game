package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.TechnicalApplication;
import com.spaceconquest.engine.Technology;
import com.spaceconquest.engine.Race;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResearchOwnerTypeTest {
    @Test
    void projectProgressRetainsCorporationOwnerTypeWhenIdsMayOverlap() {
        var project = new ResearchProject("project", "shared-id", "application", true,
                0, 100, 5, 1, null, null, null, ResearchOwnerType.CORPORATION);

        var progressed = new ResearchProcessor().advanceFundedProject(project, 10, List.of());

        assertEquals(ResearchOwnerType.CORPORATION, progressed.ownerType());
        assertEquals("shared-id", progressed.empireId());
        assertEquals(10, progressed.accumulatedPoints());
    }

    @Test
    void missingProjectOwnerTypeDefaultsToEmpireForOlderSnapshots() {
        var project = new ResearchProject("project", "owner", "application", true,
                0, 100, 5, 1, null, null, null, null);

        assertEquals(ResearchOwnerType.EMPIRE, project.ownerType());
    }

    @Test
    void dailyEmpireResearchPassDoesNotAdvanceOrDiscardCorporationProject() {
        var empire = new Empire("shared-id", "Empire", "human", "Individualist", 1_000_000,
                0, List.of("home"), List.of(), Map.of(), List.of(), List.of());
        var corporation = new Corporation("shared-id", "Independent", null, "home", "INDUSTRY",
                1_000_000, List.of(), List.of(), List.of(), List.of());
        var project = new ResearchProject("private-project", "shared-id", "technology", false,
                3, 100, 4, 1, null, null, null, ResearchOwnerType.CORPORATION);
        var state = GameState.builder().empires(List.of(empire)).corporations(List.of(corporation))
                .researchProjects(List.of(project)).build();

        var result = new ResearchTickProcessor().process(state, List.<Race>of(), new ResearchProcessor());

        assertEquals(List.of(project), result.projects());
        assertTrue(result.history().isEmpty());
    }

    @Test
    void corporationResearchUsesResidentScientistsAndItsOwnReserveAndKnowledge() {
        var empire = new Empire("shared-id", "Empire", "human", "Individualist", 1_000_000,
                0, List.of(), List.of(), Map.of(), List.of(), List.of());
        var corporation = new Corporation("shared-id", "Independent", null, "home", "INDUSTRY",
                1_000, List.of(), List.of(), List.of(), List.of("home-system"));
        var planet = new Planet("home", "Home", "", 5.9e24, 1, 0, 0, 12_700,
                "terrestrial", "nitrogen_oxygen", true, 1, List.of(), List.of(),
                List.of(new Population("human", Map.of(30, 100_000L))));
        var system = new SolarSystem("home-system", "Home system", "", 0, 0, 0, 1.989e30,
                1_392_700, "yellow", List.of(planet), List.of());
        var project = new ResearchProject("corporate-project", "shared-id", "atmospheric_gas_capture", false,
                999, 1_000, 20, 1, null, null, null, ResearchOwnerType.CORPORATION);
        var knowledge = DevelopmentKnowledge.empty().learn("shared-id", "electricity", 1)
                .learn("shared-id", "industrial_production", 1);
        var state = GameState.builder().empires(List.of(empire)).corporations(List.of(corporation))
                .solarSystems(List.of(system)).developmentKnowledge(knowledge).researchProjects(List.of(project)).build();

        var result = new ResearchTickProcessor().process(state, List.of(), new ResearchProcessor());

        assertTrue(result.projects().isEmpty());
        assertEquals(0, result.corporations().getFirst().liquidCapitalReserves());
        assertEquals(1, result.knowledge().level(state, "shared-id", "atmospheric_gas_capture"));
        assertEquals(1, result.knowledge().level(state, "shared-id", "direct_air_capture"));
        assertTrue(result.history().stream().anyMatch(event -> event.ownerType() == ResearchOwnerType.CORPORATION));
    }

    @Test
    void researchHistoryLimitsEmpireAndCorporationEntriesSeparatelyForSameId() {
        var eventForEmpire = event(ResearchOwnerType.EMPIRE);
        var eventForCorporation = event(ResearchOwnerType.CORPORATION);
        var history = List.of(eventForEmpire);

        var updated = ResearchHistory.append(history, eventForCorporation);

        assertEquals(2, updated.size());
        assertEquals(ResearchOwnerType.EMPIRE, updated.getFirst().ownerType());
        assertEquals(ResearchOwnerType.CORPORATION, updated.getLast().ownerType());
    }

    @Test
    void corporationApplicationEligibilityUsesItsOwnTechnologyDespiteAnEmpireIdCollision() {
        var empire = new Empire("shared-id", "Empire", "human", "Individualist", 1_000_000,
                0, List.of("home"), List.of(), Map.of(), List.of("foundation"), List.of());
        var corporation = new Corporation("shared-id", "Independent", null, "home", "INDUSTRY",
                1_000_000, List.of(), List.of(), List.of(), List.of());
        var application = new TechnicalApplication("private_application", "Private application", "test",
                List.of(), List.of(), 1, List.of(), 1);
        var foundation = new Technology("foundation", "Foundation", "test", 1, List.of(), List.of(application));
        var state = GameState.builder().empires(List.of(empire)).corporations(List.of(corporation)).build();
        var catalog = List.of(foundation);

        assertFalse(ApplicationProduction.canResearch(state, corporation.id(), ResearchOwnerType.CORPORATION,
                application.id(), true, catalog));
        var privateKnowledge = state.developmentKnowledge().learn(corporation.id(), foundation.id(), 1);
        var knowledgeable = state.toBuilder().developmentKnowledge(privateKnowledge).build();
        var project = new ResearchProject("project", corporation.id(), application.id(), true,
                0, 100, 1, 1, null, null, null, ResearchOwnerType.CORPORATION);

        assertTrue(ApplicationProduction.canResearch(knowledgeable, corporation.id(), ResearchOwnerType.CORPORATION,
                application.id(), true, catalog));
        assertTrue(DevelopmentResearch.eligible(knowledgeable, corporation.id(), ResearchOwnerType.CORPORATION,
                project, catalog));
    }

    @Test
    void independentCorporationUsesItsOwnApplicationImprovementWhenIdsOverlap() {
        var empire = new Empire("shared-id", "Empire", "human", "Individualist", 1_000_000,
                0, List.of("home"), List.of(), Map.of(), List.of("private_application"), List.of());
        var corporation = new Corporation("shared-id", "Independent", null, "home", "INDUSTRY",
                1_000_000, List.of(), List.of(), List.of(), List.of());
        var app = new TechnicalApplication("private_application", "Private application", "test", List.of(), List.of(), 1, List.of(), 1);
        var empireResult = new ResearchVarianceResult("EMPIRE", 1.1, 0.9, 0);
        var corporateResult = new ResearchVarianceResult("CORPORATION", 1.2, 0.8, 0);
        var empireOptimization = new ApplicationOptimization("shared-id", app.id(), "PATH_A", empireResult,
                null, 1, 1, ResearchOwnerType.EMPIRE);
        var corporateOptimization = new ApplicationOptimization("shared-id", app.id(), "PATH_B", corporateResult,
                null, 1, 1, ResearchOwnerType.CORPORATION);
        var knowledge = DevelopmentKnowledge.empty().learn("shared-id", app.id(), 1);
        var state = GameState.builder().empires(List.of(empire)).corporations(List.of(corporation))
                .developmentKnowledge(knowledge).applicationOptimizations(List.of(empireOptimization, corporateOptimization)).build();

        assertEquals(empireResult, ApplicationProduction.modifiers(state, "shared-id", app.id()));
        assertEquals(corporateResult, ApplicationProduction.modifiers(state, "shared-id", app.id(), ResearchOwnerType.CORPORATION));
    }

    private static ResearchEvent event(ResearchOwnerType type) {
        return new ResearchEvent(1, "shared-id", "project", "application", ResearchEvent.Kind.STARTED,
                new ResearchDecision(ResearchDecision.Actor.PLAYER, "test", null), null, type);
    }
}
