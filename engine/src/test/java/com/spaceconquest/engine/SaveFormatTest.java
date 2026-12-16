package com.spaceconquest.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class SaveFormatTest {
    @TempDir Path directory;

    @Test void generatedSystemAgeSurvivesSaveAndLoad() throws Exception {
        var system = new SolarSystem("aged-system", "Aged system", "", 0, 0, 0,
                1.989e30, 1_392_700, "yellow", java.util.List.of(), java.util.List.of(), 7.25);
        var state = GameState.builder().solarSystems(java.util.List.of(system)).build();
        var manager = new SaveGameManager(directory);

        var save = manager.load(manager.save("system-age", state, 1,
                GameClock.START_TIME.toString()).toFile());

        assertEquals(7.25, save.toGameState(state.turn(), state.status())
                .solarSystems().getFirst().ageBillionsOfYears(), 1e-9);
    }

    @Test void activeVolcanismAndGeothermalPotentialSurviveSaveAndLoad() throws Exception {
        var moon = new Moon("moon", "Moon", "", 7.3e22, 1.62, 384_400, 3_474,
                "none", false, 0, java.util.List.of(), java.util.List.of(), 0.8, true);
        var planet = new Planet("planet", "Planet", "", 5.972e24, 9.81, 1, 0, 12_742,
                "terrestrial", "breathable", true, 1, java.util.List.of(), java.util.List.of(moon),
                java.util.List.of(), 1.2, false);
        var system = new SolarSystem("system", "System", "", 0, 0, 0,
                1.989e30, 1_392_700, "yellow", java.util.List.of(planet), java.util.List.of(), 4.5);
        var state = GameState.builder().solarSystems(java.util.List.of(system)).build();
        var manager = new SaveGameManager(directory);

        var restored = manager.load(manager.save("geology", state, 1,
                GameClock.START_TIME.toString()).toFile()).toGameState(state.turn(), state.status());
        var restoredPlanet = restored.solarSystems().getFirst().planets().getFirst();

        assertFalse(restoredPlanet.activeVolcanism());
        assertEquals(1.2, restoredPlanet.geothermalPotentialIndex(), 1e-9);
        assertTrue(restoredPlanet.moons().getFirst().activeVolcanism());
        assertEquals(0.8, restoredPlanet.moons().getFirst().geothermalPotentialIndex(), 1e-9);
    }

    @Test void freshFormatStartsAtOneAndCurrentStateRoundTripsWithoutVersionMigrations() throws Exception {
        var manager = new SaveGameManager(directory);
        var industry = com.spaceconquest.engine.industry.IndustryAccount.empty("capture-facility")
                .withCapturedKg(java.util.Map.of("carbon_dioxide_gas", 12.5))
                .withMaintenanceCoverage(0.42)
                .withInputRestock(java.util.Map.of("discarded_consumer_goods", 250.0), 0,
                        new com.spaceconquest.engine.industry.OreInventory(java.util.List.of(
                                new com.spaceconquest.engine.industry.OreLot("discarded_consumer_goods",
                                        "assayed-goods", 250,
                                        new com.spaceconquest.engine.industry.OreAssay(java.util.Map.of("C", 100.0))))));
        var policy = new com.spaceconquest.engine.governance.EmpirePolicySetting(
                "terran_confederation", "state_industry_operation", "profitability_first");
        var empire = new Empire("terran_confederation", "Terran Confederation", "human", "Individualist",
                100, 0, java.util.List.of(), java.util.List.of(), java.util.Map.of(), java.util.List.of(), java.util.List.of());
        var state = GameState.builder().empires(java.util.List.of(empire)).industryAccounts(java.util.List.of(industry))
                .empirePolicySettings(java.util.List.of(policy)).build();
        var file = manager.save("current", state, 2, GameClock.START_TIME.toString());
        assertEquals(SaveGame.CURRENT_VERSION, new ObjectMapper().readTree(file.toFile()).get("version").intValue());
        var save = manager.load(file.toFile()); assertEquals(SaveGame.CURRENT_VERSION, save.version());
        assertEquals(state, save.toGameState(state.turn(), state.status()));
        assertEquals(13.0, save.toGameState(state.turn(), state.status()).industryAccounts()
                .getFirst().capturedKg().get("carbon_dioxide_gas"), 1e-9);
        assertEquals(0.42, save.toGameState(state.turn(), state.status()).industryAccounts()
                .getFirst().maintenanceCoverageFraction(), 1e-9);
        assertEquals(100.0, save.toGameState(state.turn(), state.status()).industryAccounts()
                .getFirst().inputOreInventory().assay("discarded_consumer_goods", 250).massPercent().get("C"), 1e-9);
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

    @Test void serviceProviderCashAndSettlementSurviveSaveAndLoad() throws Exception {
        var service = com.spaceconquest.engine.economy.ServiceSectorAccount.empty("earth")
                .settleAgainstRequirement(100, 20, 5, 2, 90, 4, 10, 8, 7, 1)
                .beginReceiptTurn(2)
                .receivePayments(100, 20, 5, java.util.Map.of(
                        "basic", new com.spaceconquest.engine.economy.ServiceCategoryReceipt(80, 15, 4),
                        "skilled", new com.spaceconquest.engine.economy.ServiceCategoryReceipt(0, 0, 0),
                        "professional", new com.spaceconquest.engine.economy.ServiceCategoryReceipt(20, 5, 1)), 2);
        var ledger = com.spaceconquest.engine.economy.BusinessLedger.empty()
                .withServiceSectorAccount("earth", service);
        var state = GameState.builder().businessLedger(ledger).build();
        var manager = new SaveGameManager(directory);

        var save = manager.load(manager.save("service-provider-account", state, 1,
                GameClock.START_TIME.toString()).toFile());
        var restored = save.toGameState(state.turn(), state.status());

        assertEquals(service, restored.businessLedger().serviceSectorAccount("earth"));
        assertEquals(state, restored);
    }

    @Test void artisanFarmlandAndHouseholdStocksSurviveSaveAndLoad() throws Exception {
        var household = new com.spaceconquest.engine.economy.HouseholdAccount(
                "earth", "sol", "owner", "human", "farmer", 100, 50,
                0, 0, 0, 0, java.util.Map.of(), 1, 1, 0, 0,
                com.spaceconquest.engine.economy.HouseholdWellbeing.healthy(),
                com.spaceconquest.engine.economy.HouseholdEmployment.none())
                .withArtisanInventory(new com.spaceconquest.engine.economy.HouseholdArtisanInventory(
                        java.util.Map.of("harvested_crops", 125.0), 2.5));
        var state = GameState.builder().householdAccounts(java.util.List.of(household)).build();
        var manager = new SaveGameManager(directory);

        var restored = manager.load(manager.save("artisan-farmland", state, 1,
                GameClock.START_TIME.toString()).toFile()).toGameState(state.turn(), state.status());

        assertEquals(2.5, restored.householdAccounts().getFirst()
                .artisanInventory().farmlandHectares(), 1e-9);
        assertEquals(125, restored.householdAccounts().getFirst()
                .artisanInventory().stockKg().get("harvested_crops"), 1e-9);
    }

    @Test void seasonalWildFishAvailabilitySurvivesSaveAndLoad() throws Exception {
        var stock = new com.spaceconquest.engine.ecology.WildResourceStock("wild:coast:fish", "coast",
                "wild_fish_biomass", 100, 200, 0.01, 0.02, 2, 4, 300, 90);
        var state = GameState.builder().wildResourceStocks(java.util.List.of(stock)).build();
        var manager = new SaveGameManager(directory);

        var restored = manager.load(manager.save("seasonal-fishing", state, 1,
                GameClock.START_TIME.toString()).toFile()).toGameState(state.turn(), state.status());

        assertEquals(stock, restored.wildResourceStocks().getFirst());
    }

    @Test void stationCombatPowerDispatchMarkerSurvivesSaveAndLoad() throws Exception {
        var station = new com.spaceconquest.engine.macrostructure.OrbitalStation("station", "Station",
                "sol", "earth", "owner", com.spaceconquest.engine.macrostructure.OrbitalStation.OWNERSHIP_PUBLIC_STATE,
                4, java.util.List.of(), java.util.Map.of(), 0, 0, 0, 0, 100, 100, "steel", 0, true);
        var grid = new com.spaceconquest.engine.industry.PowerGridState("station", 10, 10, 0,
                100, 60, false, 2.5, false, true, 0.375);
        var state = GameState.builder().orbitalStations(java.util.List.of(station))
                .powerGrids(java.util.List.of(grid)).build();
        var manager = new SaveGameManager(directory);

        var save = manager.load(manager.save("station-combat-power", state, 1,
                GameClock.START_TIME.toString()).toFile());

        var restoredGrid = save.toGameState(state.turn(), state.status()).powerGrids().getFirst();
        assertTrue(restoredGrid.combatPowerDispatchActive());
        assertEquals(0.375, restoredGrid.electricityTariffCreditsPerKwh(), 1e-9);
    }
    @Test void onlyAnExplicitIntegralCurrentVersionIsAcceptedBeforePayloadDeserialization() throws Exception {
        var manager = new SaveGameManager(directory); var file = directory.resolve("unsupported.scsave");
        for (String version : new String[]{"-1", "0", "1", "3", "9", "22", "64", "71", "2147483648", "1.5", "1.0", "\"1\"", "null"}) {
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
