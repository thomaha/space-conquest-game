package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.FleetEngagementRecord;
import com.spaceconquest.engine.combat.SpaceDebrisField;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.ShipyardTechnology;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StationDebrisSalvageCardTest {
    @BeforeAll
    static void initializeJavaFx() {
        try { Platform.startup(() -> {}); }
        catch (IllegalStateException ignored) { /* Toolkit already initialized. */ }
    }

    @Test
    void displaysAutomaticYardCapacityStaffingAndCargoBottleneck() throws Exception {
        var yard = ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY)
                .module(StationModule.TYPE_COMPONENT_ASSEMBLY).withPayroll(25, 25);
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true,
                0, 0, 2_000, 0, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(yard, storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var wreck = new SpaceDebrisField("wreck", "foreign", "design", "sol", "ORBIT", "earth",
                1_000, Map.of("steel", 1_000.0), List.of(), 0, 1_000);
        var battle = new FleetEngagementRecord(1, "sol", "ORBIT", "earth", "a", "owner",
                "b", "foreign", "owner", List.of(), 0, null, List.of(), List.of(), List.of(), List.of(),
                List.of(wreck));
        GameState snapshot = GameState.builder().orbitalStations(List.of(station))
                .fleetEngagements(List.of(battle)).build();

        fx(() -> {
            var card = StationDebrisSalvageCard.create(snapshot, station);
            assertNotNull(card);
            String text = card.getChildren().stream().filter(Label.class::isInstance)
                    .map(Label.class::cast).map(Label::getText).reduce("", (a, b) -> a + "\n" + b);
            assertTrue(text.contains("Automatic station debris recovery"));
            assertTrue(text.contains("5,000 kg/day at current staffing"));
            assertTrue(text.contains("Cargo space: 2,000 kg free of 2,000 kg"));
            assertTrue(text.contains("up to 12.5 points per application; banked until matching research starts"));
            assertTrue(text.contains("Nearby wreckage: 1 field(s), 1,000 kg"));
            assertTrue(text.contains("Recovery runs automatically"));
            return null;
        });
    }

    @Test
    void hidesDiagnosticsWhenNoSalvageYardIsInstalled() throws Exception {
        var station = new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 1, List.of(), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        fx(() -> {
            assertNull(StationDebrisSalvageCard.create(GameState.builder().build(), station));
            return null;
        });
    }

    @Test
    void reportsDeepSpaceWreckageForAStationWithoutPlanetaryOrbit() throws Exception {
        var yard = ShipyardTechnology.yard(StationModule.TYPE_COMPONENT_ASSEMBLY)
                .module(StationModule.TYPE_COMPONENT_ASSEMBLY).withPayroll(50, 50);
        var storage = new StationModule("storage", "Storage", StationModule.TYPE_STORAGE,
                1, 100, 0, 0, Map.of(), "technician", 0, true,
                0, 0, 2_000, 0, 0, 0, 0, null);
        var station = new OrbitalStation("station", "Station", "sol", null, "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 2, List.of(yard, storage), Map.of(),
                0, 0, 0, 0, 100, 100, "steel", 0, true);
        var wreck = new SpaceDebrisField("wreck", "foreign", "design", "sol", "DEEP_SPACE", "system_space",
                1_000, Map.of("steel", 1_000.0), List.of(), 0, 1_000);
        var battle = new FleetEngagementRecord(1, "sol", "DEEP_SPACE", "system_space", "a", "owner",
                "b", "foreign", "owner", List.of(), 0, null, List.of(), List.of(), List.of(), List.of(),
                List.of(wreck));
        GameState snapshot = GameState.builder().orbitalStations(List.of(station))
                .fleetEngagements(List.of(battle)).build();
        fx(() -> {
            var card = StationDebrisSalvageCard.create(snapshot, station);
            String text = card.getChildren().stream().filter(Label.class::isInstance)
                    .map(Label.class::cast).map(Label::getText).reduce("", (a, b) -> a + "\n" + b);
            assertTrue(text.contains("Nearby wreckage: 1 field(s), 1,000 kg"));
            return null;
        });
    }

    private <T> T fx(Callable<T> work) throws Exception {
        var task = new FutureTask<>(work);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }
}
