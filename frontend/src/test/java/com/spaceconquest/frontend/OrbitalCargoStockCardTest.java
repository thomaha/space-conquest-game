package com.spaceconquest.frontend;

import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import javafx.application.Platform;
import javafx.scene.control.Label;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrbitalCargoStockCardTest {
    @BeforeAll
    static void initializeJavaFx() {
        try { Platform.startup(() -> {}); }
        catch (IllegalStateException ignored) { /* Toolkit already initialized. */ }
    }

    @Test
    void displaysOnlyStoredInventoryAndActualRemainingStationCapacity() throws Exception {
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "", 0, true, 0, 0, 2_000, 0, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Research orbital", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(storage),
                Map.of("food_matrix", 300.0, "water", 200.0), 0, 0, 0, 0, 100, 100,
                "steel", 0, true);

        fx(() -> {
            var card = OrbitalCargoStockCard.create(station);
            assertNotNull(card);
            String text = card.getChildren().stream().filter(Label.class::isInstance)
                    .map(Label.class::cast).map(Label::getText).reduce("", (a, b) -> a + "\n" + b);
            assertTrue(text.contains("500.0 kg stored / 2,000.0 kg total; 1,500.0 kg available"));
            assertTrue(text.contains(MaterialDisplayNames.name("food_matrix") + ": 300.0 kg"));
            assertTrue(text.contains(MaterialDisplayNames.name("water") + ": 200.0 kg"));
            assertFalse(text.contains("food_matrix"));
            return null;
        });
    }

    private <T> T fx(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }
}
