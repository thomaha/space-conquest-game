package com.spaceconquest.engine.technology;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.GameClock;
import com.spaceconquest.engine.SaveGameManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DevelopmentKnowledgeOwnerTest {
    @TempDir Path directory;

    @Test
    void independentCorporationLookupIsSafeAndUsesOnlyItsOwnStoredLevels() {
        var corporation = new Corporation("independent", "Independent", null, "system", "INDUSTRY",
                1_000_000, List.of(), List.of(), List.of());
        var state = GameState.builder().corporations(List.of(corporation)).build();

        assertEquals(0, state.developmentKnowledge().level(state, corporation.id(), "station_structure"));

        var knowledge = new DevelopmentKnowledge(Map.of(corporation.id(), Map.of("station_structure", 3)));
        assertEquals(3, knowledge.level(state, corporation.id(), "station_structure"));
        assertEquals(0, knowledge.level(state, corporation.id(), "unknown_application"));
    }

    @Test
    void affiliatedCorporationContinuesToUseItsParentEmpireKnowledge() {
        var corporation = new Corporation("subsidiary", "Subsidiary", "empire", "system", "INDUSTRY",
                1_000_000, List.of(), List.of(), List.of());
        var state = GameState.builder().corporations(List.of(corporation)).build();
        var knowledge = new DevelopmentKnowledge(Map.of("empire", Map.of("station_structure", 2)));

        assertEquals(2, knowledge.level(state, corporation.id(), "station_structure"));
    }

    @Test
    void independentCorporationKnowledgeSurvivesSaveAndLoad() throws Exception {
        var corporation = new Corporation("independent", "Independent", null, "system", "INDUSTRY",
                1_000_000, List.of(), List.of(), List.of());
        var knowledge = DevelopmentKnowledge.empty().learn(corporation.id(), "station_structure", 3);
        var state = GameState.builder().corporations(List.of(corporation)).developmentKnowledge(knowledge).build();
        var saves = new SaveGameManager(directory);
        var path = saves.save("independent-research-knowledge", state, 1, GameClock.START_TIME.toString());

        var loaded = saves.load(path.toFile()).toGameState(state.turn(), state.status());

        assertEquals(3, loaded.developmentKnowledge().level(loaded, corporation.id(), "station_structure"));
    }
}
