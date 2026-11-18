package com.spaceconquest.control;

import com.spaceconquest.engine.GameStartScenario;
import com.spaceconquest.engine.GalaxyGenerator;
import com.spaceconquest.engine.SaveGameManager;
import com.spaceconquest.engine.SpaceConquestEngine;
import com.spaceconquest.engine.technology.ResearchProject;
import com.spaceconquest.engine.technology.ResearchWorkforce;
import com.spaceconquest.control.command.StartResearchCommand;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Opt-in, no-UI player campaign for long-range research and economy checks. */
@EnabledIfSystemProperty(named = "spaceconquest.asteroidPlaythrough.enabled", matches = "true")
class HeadlessAsteroidMiningPlaythroughTest {
    private static final String PLAYER_ID = "terran_confederation";
    @Test
    @Timeout(value = 1800, unit = TimeUnit.SECONDS)
    void playerResearchCampaignRunsWithMonthlySaveCheckpoints() throws IOException {
        int systems = Integer.getInteger("spaceconquest.asteroidPlaythrough.systems", 50);
        int days = Integer.getInteger("spaceconquest.asteroidPlaythrough.days", 365);
        int scientists = Integer.getInteger("spaceconquest.asteroidPlaythrough.scientists", 5);
        int checkpointDays = Math.max(1, Integer.getInteger(
                "spaceconquest.asteroidPlaythrough.checkpointDays", 30));
        String target = System.getProperty("spaceconquest.asteroidPlaythrough.target", "space_mining");
        boolean application = Boolean.getBoolean("spaceconquest.asteroidPlaythrough.application");
        int researchLevel = Math.max(1, Integer.getInteger("spaceconquest.asteroidPlaythrough.researchLevel", 1));
        var saveManager = new SaveGameManager(Path.of(System.getProperty(
                "spaceconquest.asteroidPlaythrough.saveDirectory", "saves/asteroid_exploitation_playthrough_20261115")));
        String loadFile = System.getProperty("spaceconquest.asteroidPlaythrough.loadFile", "");
        SpaceConquestEngine engine = loadFile.isBlank()
                ? freshEngine(systems)
                : new SpaceConquestEngine(saveManager.load(Path.of(loadFile).toFile()));
        int campaignSystems = engine.getGameState().solarSystems().size();
        var startTime = engine.getGameClock().getCampaignStartTime();
        int staffingWaitDays = startResearch(engine, scientists, target, application, researchLevel);
        saveCheckpoint(saveManager, engine, "checkpoint_day_%05d".formatted(engine.getGameState().turn()), startTime);

        for (int day = 1; day <= days; day++) {
            engine.stepTurn();
            if (day % checkpointDays == 0 || day == days)
                saveCheckpoint(saveManager, engine, "checkpoint_day_%05d".formatted(engine.getGameState().turn()), startTime);
        }

        var state = engine.getGameState();
        assertEquals(campaignSystems, state.solarSystems().size());
        assertTrue(state.empires().stream().anyMatch(empire -> empire.id().equals(PLAYER_ID)));
        assertTrue(population(state.solarSystems()) > 0);
        ResearchProject project = state.researchProjects().stream()
                .filter(item -> item.empireId().equals(PLAYER_ID) && item.targetTechOrAppId().equals(target)
                        && item.isApplication() == application)
                .findFirst().orElse(null);
        assertNotNull(project, "selected research remains in the player campaign state");
        System.out.printf("Asteroid playthrough: day=%d staffingWaitDays=%d scientists=%d population=%d research=%.2f%% checkpoints=%s%n",
                state.turn(), staffingWaitDays, project.assignedScientists(), population(state.solarSystems()),
                project.getProgressPercentage(), saveManager.getSaveDirectory().toAbsolutePath());
    }

    private SpaceConquestEngine freshEngine(int systems) throws IOException {
        GameStartScenario scenario = GameStartScenario.PRE_SPACE_FLIGHT;
        SpaceConquestEngine engine = new SpaceConquestEngine(scenario);
        engine.applyGameState(new GalaxyGenerator().generateGameState(systems, 0, scenario));
        return engine;
    }

    private int startResearch(SpaceConquestEngine engine, int requestedScientists,
                              String target, boolean application, int researchLevel) {
        var empire = engine.getGameState().empires().stream().filter(item -> item.id().equals(PLAYER_ID)).findFirst().orElseThrow();
        int waitedDays = 0;
        long capacity = ResearchWorkforce.capacity(engine.getGameState(), empire);
        while (capacity == 0 && waitedDays < 30) {
            engine.stepTurn();
            waitedDays++;
            capacity = ResearchWorkforce.capacity(engine.getGameState(), empire);
        }
        assertTrue(capacity > 0, "The opening economy should fund scientists within 30 daily updates");
        int assigned = Math.toIntExact(Math.min(requestedScientists, capacity));
        var generation = application
                ? new com.spaceconquest.engine.technology.ResearchGeneration(researchLevel, false) : null;
        var command = new StartResearchCommand(PLAYER_ID, target, application, assigned, null, generation);
        var state = engine.getGameState();
        assertTrue(command.validate(state), "The selected research should accept only available paid scientists");
        engine.applyGameState(command.apply(state));
        assertTrue(engine.getGameState().researchProjects().stream().anyMatch(project ->
                project.empireId().equals(PLAYER_ID) && project.targetTechOrAppId().equals(target)
                        && project.isApplication() == application
                        && project.assignedScientists() == assigned));
        return waitedDays;
    }

    private void saveCheckpoint(SaveGameManager saves, SpaceConquestEngine engine,
                                String name, java.time.LocalDateTime campaignStart) throws IOException {
        var state = engine.getGameState();
        var path = saves.save(name, state, 1, engine.getGameClock().getGameTime().toString(), campaignStart.toString());
        var restored = saves.load(path.toFile()).toGameState(state.turn(), state.status());
        assertEquals(state, restored, "monthly checkpoint must preserve the full game state");
        for (Path older : saves.listSaves()) {
            String filename = older.getFileName().toString();
            if (filename.startsWith("checkpoint_day_") && !older.equals(path))
                java.nio.file.Files.deleteIfExists(older);
        }
    }

    private long population(List<com.spaceconquest.engine.SolarSystem> systems) {
        return systems.stream().flatMap(system -> system.planets().stream())
                .flatMap(planet -> planet.populations().stream()).mapToLong(group -> group.totalCount()).sum()
                + systems.stream().flatMap(system -> system.planets().stream())
                .flatMap(planet -> planet.moons().stream()).flatMap(moon -> moon.populations().stream())
                .mapToLong(group -> group.totalCount()).sum();
    }
}
