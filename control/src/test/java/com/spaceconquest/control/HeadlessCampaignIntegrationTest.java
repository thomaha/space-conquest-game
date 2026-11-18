package com.spaceconquest.control;

import com.spaceconquest.engine.GameClock;
import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.SaveGameManager;
import com.spaceconquest.engine.SpaceConquestEngine;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeadlessCampaignIntegrationTest {
    private static final String PLAYER_EMPIRE_ID = "terran_confederation";
    private static final int CAMPAIGN_DAYS = Math.max(1,
            Integer.getInteger("spaceconquest.headlessCampaign.days", 180));
    private static final int CHECKPOINT_INTERVAL_DAYS = Math.max(1,
            Integer.getInteger("spaceconquest.headlessCampaign.checkpointDays", 30));

    @Test
    @Timeout(value = 240, unit = TimeUnit.SECONDS)
    void generatedContemporaryCampaignRunsAndRoundTripsCompleteSaveWithoutJavaFx(@TempDir Path tempDirectory)
            throws IOException {
        GameStartScenario scenario = GameStartScenario.PRE_SPACE_FLIGHT;
        SpaceConquestEngine engine = new SpaceConquestEngine(scenario);
        long initialTurn = engine.getGameState().turn();
        LocalDateTime initialTime = engine.getGameClock().getGameTime();
        engine.getGameClock().setSpeed(GameClock.ClockSpeed.SPEED_1_DAY);
        String configuredSaveDirectory = System.getProperty("spaceconquest.headlessCampaign.saveDirectory");
        Path saveDirectory = configuredSaveDirectory == null || configuredSaveDirectory.isBlank()
                ? tempDirectory : Path.of(configuredSaveDirectory);
        var manager = new SaveGameManager(saveDirectory);

        for (int day = 0; day < CAMPAIGN_DAYS; day++) {
            int scheduledDays = engine.getGameClock().update(1.0);
            assertEquals(1, scheduledDays, "A one-second pulse at one day per second schedules one daily turn");
            engine.processScheduledTurn();
            if ((day + 1) % CHECKPOINT_INTERVAL_DAYS == 0) {
                var checkpoint = engine.getGameState();
                var savePath = manager.save("campaign-day-" + (day + 1), checkpoint, 1,
                        engine.getGameClock().getGameTime().toString(), initialTime.toString());
                var restored = manager.load(savePath.toFile()).toGameState(checkpoint.turn(), checkpoint.status());
                assertEquals(checkpoint, restored, "Each campaign checkpoint must preserve complete game state");
                assertSystemOwnershipReferencesValid(restored);
            }
        }

        var result = engine.getGameState();
        assertEquals(10, result.solarSystems().size());
        assertEquals(1, result.empires().size());
        assertEquals(initialTurn + CAMPAIGN_DAYS, result.turn());
        assertEquals(initialTime.plusDays(CAMPAIGN_DAYS), engine.getGameClock().getGameTime());
        assertEquals(PLAYER_EMPIRE_ID, result.empires().getFirst().id());

        var savePath = manager.save("campaign-checkpoint", result, 1,
                engine.getGameClock().getGameTime().toString(), initialTime.toString());
        var restored = manager.load(savePath.toFile()).toGameState(result.turn(), result.status());
        assertEquals(result, restored, "Saving and loading must preserve the complete simulation state");
        assertSystemOwnershipReferencesValid(restored);
    }

    private void assertSystemOwnershipReferencesValid(com.spaceconquest.engine.GameState state) {
        var systemIds = state.solarSystems().stream().map(system -> system.id()).collect(java.util.stream.Collectors.toSet());
        for (var empire : state.empires()) {
            assertTrue(systemIds.containsAll(empire.controlledSystemIds()),
                    "Empire territory must reference systems present in the saved galaxy: " + empire.id());
        }
    }
}
