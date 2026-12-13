package com.spaceconquest.control;

import com.spaceconquest.control.ai.IndependentCorporationResearchPlanner;
import com.spaceconquest.control.command.CommandQueue;
import com.spaceconquest.control.command.ResolveCorporateApplicationResearchCommand;
import com.spaceconquest.control.command.StartCorporateResearchCommand;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import com.spaceconquest.engine.technology.ApplicationOptimization;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import com.spaceconquest.engine.technology.ResearchOwnerType;
import com.spaceconquest.engine.technology.ResearchVarianceResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IndependentCorporationResearchPlannerTest {
    @Test
    void plannerStartsResearchFromResidentCapacityAndCorporateFunds() {
        var state = world(true, 1000);
        var corporation = state.corporations().getFirst();

        var commands = IndependentCorporationResearchPlanner.plan(state, corporation);
        var start = commands.stream().filter(StartCorporateResearchCommand.class::isInstance)
                .map(StartCorporateResearchCommand.class::cast).findFirst().orElse(null);

        assertNotNull(start);
        assertTrue(start.assignedScientists() > 0);
        assertTrue(start.assignedScientists() <= 5);
        assertTrue(start.validate(state));
        var queue = new CommandQueue();
        queue.submit(start);
        var updated = queue.drainAndExecute(state);
        assertEquals(ResearchOwnerType.CORPORATION, updated.researchProjects().getFirst().ownerType());
    }

    @Test
    void plannerResolvesOnlyItsOwnPendingApplicationOutcomeWhenIdsOverlap() {
        var state = world(false, 0);
        var empire = new Empire("same-id", "Empire", "human", "Individualist", 1_000_000,
                0, List.of(), List.of(), Map.of(), List.of("direct_air_capture"), List.of());
        var corporation = state.corporations().getFirst();
        var pending = new ApplicationOptimization(corporation.id(), "direct_air_capture", "NONE",
                new ResearchVarianceResult("BASELINE", 1, 1, 0),
                new ResearchVarianceResult(ResearchVarianceResult.OPTIMIZED_SUCCESS, 1, 1, 0), 0, 1,
                ResearchOwnerType.CORPORATION);
        var empirePending = new ApplicationOptimization(empire.id(), "direct_air_capture", "NONE",
                new ResearchVarianceResult("BASELINE", 1, 1, 0),
                new ResearchVarianceResult(ResearchVarianceResult.OPTIMIZED_SUCCESS, 1, 1, 0), 0, 1,
                ResearchOwnerType.EMPIRE);
        var knowledge = state.developmentKnowledge().learn(corporation.id(), "direct_air_capture", 1);
        state = state.toBuilder().empires(List.of(empire)).developmentKnowledge(knowledge)
                .applicationOptimizations(List.of(pending, empirePending)).build();

        var commands = IndependentCorporationResearchPlanner.plan(state, corporation);
        var resolve = commands.stream().filter(ResolveCorporateApplicationResearchCommand.class::isInstance)
                .map(ResolveCorporateApplicationResearchCommand.class::cast).findFirst().orElse(null);

        assertNotNull(resolve);
        assertTrue(resolve.validate(state));
        var updated = resolve.apply(state);
        assertFalse(updated.applicationOptimizations().stream().filter(value -> value.ownerType() == ResearchOwnerType.CORPORATION)
                .findFirst().orElseThrow().canChoosePath());
        assertTrue(updated.applicationOptimizations().stream().filter(value -> value.ownerType() == ResearchOwnerType.EMPIRE)
                .findFirst().orElseThrow().pendingOutcome() != null);
    }

    @Test
    void plannerDoesNotCreateResearchForSubsidiaries() {
        var state = world(true, 1000);
        var subsidiary = new Corporation("subsidiary", "Subsidiary", "parent", "home", "METALLURGY",
                1_000, List.of(), List.of(), List.of(), List.of("home-system"));

        assertTrue(IndependentCorporationResearchPlanner.plan(state, subsidiary).isEmpty());
    }

    private static GameState world(boolean residents, double reserves) {
        var corporation = new Corporation("same-id", "Independent", null, "home", "METALLURGY",
                reserves, List.of(), List.of(), List.of(), List.of("home-system"));
        var populations = residents ? List.of(new Population("human", Map.of(30, 100_000L))) : List.<Population>of();
        var planet = new Planet("home", "Home", "", 5.9e24, 1, 0, 0, 12_700,
                "terrestrial", "nitrogen_oxygen", true, 1, List.of(), List.of(), populations);
        var system = new SolarSystem("home-system", "Home system", "", 0, 0, 0, 1.989e30,
                1_392_700, "yellow", List.of(planet), List.of());
        var knowledge = DevelopmentKnowledge.empty().learn(corporation.id(), "electricity", 1)
                .learn(corporation.id(), "industrial_production", 1);
        return GameState.builder().corporations(List.of(corporation)).solarSystems(List.of(system))
                .developmentKnowledge(knowledge).build();
    }
}
