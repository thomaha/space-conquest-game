package com.spaceconquest.frontend;

import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.economy.HouseholdAccount;
import com.spaceconquest.engine.economy.HouseholdWater;
import com.spaceconquest.engine.industry.OreAssay;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import javafx.application.Platform;
import javafx.scene.control.Label;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalHouseholdSupplyCardTest {
    @BeforeAll
    static void initializeJavaFx() {
        try { Platform.startup(() -> {}); }
        catch (IllegalStateException ignored) { /* Toolkit already initialized. */ }
    }

    @Test
    void reportsHouseholdUseFromResidentCountAndPhysicalCargo() throws Exception {
        var station = new OrbitalStation("station", "Research orbital", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, java.util.List.of(),
                Map.of("food_matrix", 2_000.0, "purified_water", 1_000.0), 0, 0, 0, 0,
                100, 100, "steel", 0, true)
                .withPopulations(java.util.List.of(new Population("human", Map.of(20, 1_000L))));

        fx(() -> {
            var card = OrbitalHouseholdSupplyCard.create(station);
            assertNotNull(card);
            String text = card.getChildren().stream().filter(Label.class::isInstance)
                    .map(Label.class::cast).map(Label::getText).reduce("", (a, b) -> a + "\n" + b);
            assertTrue(text.contains(MaterialDisplayNames.name("food_matrix")));
            assertTrue(text.contains("100.0 kg/day"));
            assertTrue(text.contains("20.0 days"));
            assertTrue(text.contains(MaterialDisplayNames.name("purified_water")));
            assertTrue(text.contains("2,600.0 kg/day"));
            assertTrue(text.contains("0.4 days"));
            return null;
        });
    }

    @Test
    void displaysWastewaterHeldByStationResidents() throws Exception {
        var station = new OrbitalStation("station", "Research orbital", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, java.util.List.of(),
                Map.of("purified_water", 1_000.0), 0, 0, 0, 0,
                100, 100, "steel", 0, true)
                .withPopulations(java.util.List.of(new Population("human", Map.of(20, 600L))));
        var wastewater = new OreInventory(java.util.List.of(new OreLot("household_wastewater", "test:crew",
                10, OreAssay.standard("household_wastewater"))));
        var account = new HouseholdAccount("station", "sol", "owner", "human", "laborer", 600,
                0, 0, 0, 0, 0, Map.of(), 1, 1, 0, 0, null, null)
                .withWater(new HouseholdWater(-1, wastewater, Map.of(), 0, 0, 0, 1));

        fx(() -> {
            var card = OrbitalHouseholdSupplyCard.create(station, java.util.List.of(account));
            String text = card.getChildren().stream().filter(Label.class::isInstance)
                    .map(Label.class::cast).map(Label::getText).reduce("", (a, b) -> a + "\n" + b);
            assertTrue(text.contains("Wastewater awaiting reclamation"));
            assertTrue(text.contains("10.0 kg"));
            return null;
        });
    }

    private <T> T fx(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }
}
