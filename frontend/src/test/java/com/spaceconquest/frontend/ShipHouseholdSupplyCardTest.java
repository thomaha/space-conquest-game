package com.spaceconquest.frontend;

import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipDesign;
import javafx.application.Platform;
import javafx.scene.control.Label;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ShipHouseholdSupplyCardTest {
    @BeforeAll
    static void initializeJavaFx() {
        try { Platform.startup(() -> {}); }
        catch (IllegalStateException ignored) { /* Toolkit already initialized. */ }
    }

    @Test
    void reportsConsciousPassengerHouseholdSuppliesFromShipCargo() throws Exception {
        var ship = new ShipInstance("ship", "design", "owner", 100, 0, 0,
                Map.of("food_matrix", 2.0, "purified_water", 1.6), 4, "human",
                ShipInstance.MODE_CONSCIOUS);
        var design = new ShipDesign("design", "Life support test", "owner", "CARGO_TRANSPORT", "steel",
                java.util.List.of("mod_ship_life_support_oxygen"), "steel", 0, 1000, 100, 0, 0, 1,
                0, 0, false, false);

        fx(() -> {
            String text = ShipHouseholdSupplyCard.create(ship, design).getChildren().stream()
                    .filter(Label.class::isInstance).map(Label.class::cast).map(Label::getText)
                    .reduce("", (a, b) -> a + "\n" + b);
            assertTrue(text.contains(MaterialDisplayNames.name("food_matrix")));
            assertTrue(text.contains("0.4 kg/day"));
            assertTrue(text.contains("5.0 days"));
            assertTrue(text.contains(MaterialDisplayNames.name("purified_water")));
            assertTrue(text.contains("below the 10.4 kg daily ration"));
            assertTrue(text.contains("configured recovery 98.0%"));
            return null;
        });
    }

    private <T> T fx(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }
}
