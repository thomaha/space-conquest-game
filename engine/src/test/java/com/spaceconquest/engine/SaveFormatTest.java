package com.spaceconquest.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SaveFormatTest {
    @TempDir Path directory;
    @Test void freshFormatStartsAtOneAndCurrentStateRoundTripsWithoutVersionMigrations() throws Exception {
        var manager = new SaveGameManager(directory);
        var industry = com.spaceconquest.engine.industry.IndustryAccount.empty("capture-facility")
                .withCapturedKg(java.util.Map.of("carbon_dioxide_gas", 12.5));
        var policy = new com.spaceconquest.engine.governance.EmpirePolicySetting(
                "terran_confederation", "state_industry_operation", "profitability_first");
        var empire = new Empire("terran_confederation", "Terran Confederation", "human", "Individualist",
                100, 0, java.util.List.of(), java.util.List.of(), java.util.Map.of(), java.util.List.of(), java.util.List.of());
        var state = GameState.builder().empires(java.util.List.of(empire)).industryAccounts(java.util.List.of(industry))
                .empirePolicySettings(java.util.List.of(policy)).build();
        var file = manager.save("current", state, 2, GameClock.START_TIME.toString());
        assertEquals(1, new ObjectMapper().readTree(file.toFile()).get("version").intValue());
        var save = manager.load(file.toFile()); assertEquals(1, save.version());
        assertEquals(state, save.toGameState(state.turn(), state.status()));
        assertEquals(12.5, save.toGameState(state.turn(), state.status()).industryAccounts()
                .getFirst().capturedKg().get("carbon_dioxide_gas"), 1e-9);
        assertEquals(java.util.List.of(policy), save.toGameState(state.turn(), state.status()).empirePolicySettings());
        assertEquals(GameClock.START_TIME, save.resolvedCampaignStartTime());
    }

    @Test void shipCabinAtmosphereSurvivesSaveAndLoad() throws Exception {
        var cabin = new com.spaceconquest.engine.ship.CabinAtmosphereState(
                java.util.Map.of("nitrogen_gas", 120.0, "oxygen_gas", 30.0));
        var ship = new com.spaceconquest.engine.ship.ShipInstance("ship", "design", "owner",
                100, 0, 0, java.util.Map.of()).withSupplyState(
                com.spaceconquest.engine.ship.ShipSupplyState.empty().withCabinAtmosphere(cabin));
        var fleet = new com.spaceconquest.engine.ship.Fleet("fleet", "Fleet", "owner", "sol", "",
                0, 0, 0, false, "PASSIVE", java.util.List.of(ship));
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Station",
                "sol", "earth", "owner", com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                4, java.util.List.of(), java.util.Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true,
                java.util.List.of()).withCabinAtmosphereByProfile(java.util.Map.of("oxygen", cabin));
        var state = GameState.builder().fleets(java.util.List.of(fleet)).orbitalStations(java.util.List.of(station)).build();
        var manager = new SaveGameManager(directory);

        var save = manager.load(manager.save("cabin-atmosphere", state, 1, GameClock.START_TIME.toString()).toFile());

        assertEquals(cabin, save.toGameState(state.turn(), state.status()).fleets()
                .getFirst().ships().getFirst().supplyState().cabinAtmosphere());
        assertEquals(cabin, save.toGameState(state.turn(), state.status()).orbitalStations()
                .getFirst().cabinAtmosphereByProfile().get("oxygen"));
    }
    @Test void onlyAnExplicitIntegralCurrentVersionIsAcceptedBeforePayloadDeserialization() throws Exception {
        var manager = new SaveGameManager(directory); var file = directory.resolve("unsupported.scsave");
        for (String version : new String[]{"-1", "0", "2", "9", "22", "64", "71", "2147483648", "1.5", "1.0", "\"1\"", "null"}) {
            Files.writeString(file, "{\"version\":" + version + ",\"solarSystems\":\"invalid payload\"}");
            var error = assertThrows(IOException.class, () -> manager.load(file.toFile()), version);
            assertTrue(error.getMessage().contains("Unsupported save format version"), version);
        }
        Files.writeString(file, "{\"solarSystems\":[]}");
        assertTrue(assertThrows(IOException.class, () -> manager.load(file.toFile())).getMessage().contains("(missing)"));
        var mapper = new ObjectMapper(); var json = mapper.valueToTree(SaveGame.fromGameState(GameState.builder().build(), "now", 1, "now"));
        ((com.fasterxml.jackson.databind.node.ObjectNode) json).put("version", 71);
        assertThrows(IOException.class, () -> mapper.treeToValue(json, SaveGame.class));
    }

    @Test void currentSaveRejectsUnknownOrDuplicateEmpirePolicySettings() throws Exception {
        var mapper = new ObjectMapper();
        var policy = new com.spaceconquest.engine.governance.EmpirePolicySetting(
                "owner", "state_industry_operation", "follow_orders");
        var empire = new Empire("owner", "Owner", "human", "Individualist", 100, 0,
                java.util.List.of(), java.util.List.of(), java.util.Map.of(), java.util.List.of(), java.util.List.of());
        var save = SaveGame.fromGameState(GameState.builder().empires(java.util.List.of(empire))
                        .empirePolicySettings(java.util.List.of(policy)).build(),
                "now", 1, "now");
        var unknown = mapper.valueToTree(save);
        ((com.fasterxml.jackson.databind.node.ObjectNode) unknown.path("empirePolicySettings").get(0))
                .put("optionId", "unknown_option");
        assertThrows(IOException.class, () -> mapper.treeToValue(unknown, SaveGame.class));

        var duplicate = mapper.valueToTree(save);
        var settings = (com.fasterxml.jackson.databind.node.ArrayNode) duplicate.path("empirePolicySettings");
        settings.add(settings.get(0).deepCopy());
        assertThrows(IOException.class, () -> mapper.treeToValue(duplicate, SaveGame.class));

        var invalidStateSettings = java.util.List.of(
                new com.spaceconquest.engine.governance.EmpirePolicySetting(
                        "owner", "state_industry_operation", "unknown_option"));
        assertThrows(IllegalArgumentException.class,
                () -> GameState.builder().empires(java.util.List.of(empire))
                        .empirePolicySettings(invalidStateSettings).build());
        assertThrows(IllegalArgumentException.class,
                () -> GameState.builder().empirePolicySettings(java.util.List.of(policy)).build());
    }
}
