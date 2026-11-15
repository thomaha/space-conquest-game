package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.GameState;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResearchInsightBankTest {
    @Test
    void appliesBankedPointsToMatchingApplicationProjectAndNeverCompletesIt() {
        var project = new ResearchProject("project", "empire", "foreign_application", true, 10, 100, 5, 1);
        var banked = new ResearchInsight("empire", "foreign_application", 50);
        GameState state = GameState.builder().researchProjects(List.of(project))
                .researchInsights(List.of(banked)).build();

        GameState result = ResearchInsightBank.applyToProject(state, "empire", "foreign_application");

        assertEquals(60, result.researchProjects().getFirst().accumulatedPoints(), 1e-9);
        assertTrue(result.researchInsights().isEmpty());
    }

    @Test
    void retainsInsightThatDoesNotFitWithoutCompletingTheResearchProject() {
        var project = new ResearchProject("project", "empire", "foreign_application", true, 10, 100, 5, 1);
        var banked = new ResearchInsight("empire", "foreign_application", 200);
        GameState state = GameState.builder().researchProjects(List.of(project))
                .researchInsights(List.of(banked)).build();

        GameState result = ResearchInsightBank.applyToProject(state, "empire", "foreign_application");

        assertEquals(100 - 1e-6, result.researchProjects().getFirst().accumulatedPoints(), 1e-9);
        assertEquals(200 - (100 - 10 - 1e-6), result.researchInsights().getFirst().progressPoints(), 1e-9);
    }
}
