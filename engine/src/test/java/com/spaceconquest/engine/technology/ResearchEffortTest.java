package com.spaceconquest.engine.technology;

import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.SaveGame;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ResearchEffortTest {
    @Test void savedEffortSurvivesCurrentFormatSaveReload() throws Exception {
        var project = new ResearchProject("p", "e", "t", false, 12, 100, 0, 1).withEffort(35, 0);
        var state = GameState.builder().researchProjects(List.of(project)).build();
        var mapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        var save = SaveGame.fromGameState(state, "now", 1, "now");
        var loaded = mapper.readValue(mapper.writeValueAsString(save), SaveGame.class).toGameState(0, "RUNNING");
        var restored = loaded.researchProjects().getFirst();
        assertEquals(35, restored.effortPercent());
        assertEquals(12, restored.accumulatedPoints());
        assertEquals(35, restored.requestedScientists(100));
    }

    @Test void effortFollowsWorkforceAndSurvivesLossAndRecovery() {
        var project = new ResearchProject("p", "e", "t", false, 0, 100, 0, 1).withEffort(25, 0);
        assertFalse(project.paused());
        assertEquals(0, project.requestedScientists(0));
        assertEquals(25, project.requestedScientists(100));
        assertEquals(50, project.requestedScientists(200));
        var funding = new ResearchFunding(200, 50, 1, List.of());
        assertEquals(50, funding.scientists(project));
        var progressed = new ResearchProcessor().advanceFundedProject(project, funding.basePoints(project), List.of());
        assertEquals(50, progressed.accumulatedPoints());
        assertEquals(25, progressed.effortPercent());
        assertTrue(progressed.withEffort(0, 50).paused());
    }

    @Test void fixedAssignmentsAndEffortShareLimitedCapacity() {
        var project = new ResearchProject("p", "e", "t", false, 0, 100, 0, 1).withEffort(50, 0);
        var funding = new ResearchFunding(100, 200, 1, List.of());
        assertEquals(25, funding.scientists(project));
    }
}
