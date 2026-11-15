package com.spaceconquest.control.ai;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.technology.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResearchRequirementPlanningTest {
    @Test void catalogOrderDoesNotChangeResearchPriorityOrGoal() throws Exception {
        var catalog = DataModelLoader.loadTechnologies();
        var reversed = new ArrayList<Technology>();
        for (var technology : catalog.reversed()) reversed.add(new Technology(technology.id(), technology.name(),
                technology.description(), technology.complexity(), technology.requiredTechnologies(),
                technology.applications().reversed(), technology.researchPoints(), technology.development()));
        for (var applications : List.of(List.<String>of(), List.of("orbital_station_assembly"))) {
            var known = new ArrayList<>(catalog.stream().map(Technology::id).toList());
            known.addAll(applications);
            var empire = new Empire("research", "Research", "human", "Individualist", 100_000, 0,
                    List.of(), List.of(), Map.of(), known, List.of());
            var state = GameState.builder().empires(List.of(empire)).build();
            var needs = new EmpireResearchNeeds(state, empire);
            var expected = ResearchOpportunities.choose(state, empire, catalog, Set.of(), needs);
            assertTrue(expected.isPresent());
            assertEquals(expected, ResearchOpportunities.choose(state, empire, reversed, Set.of(), needs));
        }
    }

    @Test void plannerAdvancesStationAssemblyAfterLearningAQualifyingMaterialRoute() throws Exception {
        var catalog = DataModelLoader.loadTechnologies();
        var known = new ArrayList<String>();
        for (var technology : catalog) {
            known.add(technology.id());
            technology.applications().stream().map(TechnicalApplication::id).forEach(known::add);
        }
        var empire = new Empire("research", "Research", "human", "Individualist", 100_000, 0,
                List.of(), List.of(), Map.of(), known, List.of());
        var state = GameState.builder().empires(List.of(empire)).developmentKnowledge(DevelopmentKnowledge.empty()
                .learn(empire.id(), "orbital_station_assembly", 1)
                .learn(empire.id(), "ship_structure_forming", 1)).build();
        var active = catalog.stream().flatMap(technology -> technology.applications().stream())
                .map(TechnicalApplication::id).filter(id -> !id.equals("orbital_station_assembly"))
                .collect(java.util.stream.Collectors.toSet());

        var candidate = ResearchOpportunities.choose(state, empire, catalog, active,
                new EmpireResearchNeeds(state, empire)).orElseThrow();

        assertEquals("orbital_station_assembly", candidate.target());
        assertTrue(candidate.application());
        assertEquals(new ResearchGeneration(2, false), candidate.generation());
    }

    @Test void higherLevelDependenciesArePreservedForResearchPlanning() {
        var generation = DevelopmentKnowledge.definition("fission_reactors").generation(1);

        assertTrue(generation.researchRequirements().get("electronics") > generation.level());
        assertTrue(generation.researchRequirements().get("electronic_computers") > generation.level());

        var options = DevelopmentResearch.missingResearchRequirementOptions(
                GameState.builder().developmentKnowledge(DevelopmentKnowledge.empty()).build(), "research", generation);

        assertTrue(options.stream().anyMatch(option -> option.getOrDefault("electronics", 0)
                == generation.researchRequirements().get("electronics")));
        assertTrue(options.stream().anyMatch(option -> option.getOrDefault("electronic_computers", 0)
                == generation.researchRequirements().get("electronic_computers")));
    }

    @Test void propulsionElectronicsRequirementsAdvanceGraduallyAndRemainBelowEngineGenerationAtTheTop() {
        var propulsionApplications = List.of("rocket_engines", "methalox_rocket_engines", "hydrolox_rocket_engines",
                "fission_engines", "fusion_engines", "mpd_ion_drives", "antimatter_engines");
        for (String application : propulsionApplications) {
            var definition = DevelopmentKnowledge.definition(application);
            assertNotNull(definition, application);
            int previous = 0;
            for (var generation : definition.generations()) {
                int required = generation.researchRequirements().get("electronics");
                assertTrue(required >= previous, application + " must not lower its electronics requirement");
                if (previous > 0) assertTrue(required - previous <= 1,
                        application + " must advance electronics one level at a time");
                assertEquals(required, generation.constructionRequirements().get("electronics"), application);
                assertEquals(required, generation.productRequirements().get("electronics"), application);
                previous = required;
            }
            assertEquals(9, definition.generation(10).researchRequirements().get("electronics"), application);
        }
    }

    @Test void laserApplicationsRequireMatchingElectronicsAtEveryGeneration() {
        for (String application : List.of("laser_weapons", "pd_lasers")) {
            var definition = DevelopmentKnowledge.definition(application);
            assertNotNull(definition, application);
            for (var generation : definition.generations()) {
                assertEquals(generation.level(), generation.researchRequirements().get("electronics"), application);
                assertEquals(generation.level(), generation.constructionRequirements().get("electronics"), application);
                assertEquals(generation.level(), generation.productRequirements().get("electronics"), application);
            }
        }
    }

    @Test void aiResearchesSupportingGenerationBeyondTheGoalApplicationLevel() throws Exception {
        var catalog = DataModelLoader.loadTechnologies();
        var known = new ArrayList<>(catalog.stream().map(Technology::id).toList());
        catalog.stream().flatMap(technology -> technology.applications().stream())
                .map(TechnicalApplication::id).filter(id -> !id.equals("fission_reactors")).forEach(known::add);
        var empire = new Empire("research", "Research", "human", "Individualist", 100_000, 0,
                List.of(), List.of(), Map.of(), known, List.of());
        var state = GameState.builder().empires(List.of(empire)).developmentKnowledge(DevelopmentKnowledge.empty()).build();
        var active = catalog.stream().flatMap(technology -> technology.applications().stream())
                .map(TechnicalApplication::id)
                .filter(id -> !id.equals("fission_reactors") && !id.equals("electronics")
                        && !id.equals("electronic_computers"))
                .collect(java.util.stream.Collectors.toSet());
        var firstGeneration = new ResearchProject("fission-preview", empire.id(), "fission_reactors", true,
                0, 1, 1, 1, null, new ResearchGeneration(1, false));
        assertFalse(DevelopmentResearch.eligible(state, empire, firstGeneration, catalog));

        var candidate = ResearchOpportunities.choose(state, empire, catalog, active,
                new EmpireResearchNeeds(state, empire)).orElseThrow();

        assertEquals("electronics", candidate.target());
        assertEquals(2, candidate.generation().level());

        var progressed = state.toBuilder().developmentKnowledge(
                DevelopmentKnowledge.empty().learn(empire.id(), "electronics", 2)).build();
        var nextCandidate = ResearchOpportunities.choose(progressed, empire, catalog, active,
                new EmpireResearchNeeds(progressed, empire)).orElseThrow();
        assertEquals("electronic_computers", nextCandidate.target());
        assertEquals(2, nextCandidate.generation().level());

        var satisfied = progressed.toBuilder().developmentKnowledge(DevelopmentKnowledge.empty()
                .learn(empire.id(), "electronics", 3).learn(empire.id(), "electronic_computers", 2)).build();
        assertTrue(DevelopmentResearch.eligible(satisfied, empire, firstGeneration, catalog));
    }

    @Test void researchFeedbackShowsPrerequisiteLevelsAboveTheApplicationGeneration() throws Exception {
        var catalog = DataModelLoader.loadTechnologies();
        var known = new ArrayList<>(catalog.stream().map(Technology::id).toList());
        catalog.stream().flatMap(technology -> technology.applications().stream())
                .map(TechnicalApplication::id).filter(id -> !id.equals("fusion_reactors")).forEach(known::add);
        var empire = new Empire("research", "Research", "human", "Individualist", 100_000, 0,
                List.of(), List.of(), Map.of(), known, List.of());
        var state = GameState.builder().empires(List.of(empire)).developmentKnowledge(DevelopmentKnowledge.empty()).build();

        var feedback = ResearchFeedback.availability(state, empire, "fusion_reactors", true, catalog);

        assertTrue(feedback.contains("Electronics level 5"), feedback);
        assertTrue(feedback.contains("Electronic computers level 4"), feedback);
    }

}
