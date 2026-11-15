package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.*;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

class FleetOrganizationCardTest {
    @BeforeAll static void initializeJavaFx() {
        try { Platform.startup(() -> {}); }
        catch (IllegalStateException ignored) { /* Toolkit already initialized. */ }
    }
    private GameState state() {
        return GameState.builder().fleets(List.of(
                new Fleet("source", "Mixed", "owner", "a", "", 0, 0, 0, false, "ESCORT", List.of(ship("one"), ship("two"))),
                new Fleet("target", "Escort", "owner", "a", "", 0, 0, 0, false, "PASSIVE", List.of(ship("three"))),
                new Fleet("foreign", "Foreign", "other", "a", "", 0, 0, 0, false, "PASSIVE",
                        List.of(new ShipInstance("foreignShip", "design", "other", 100, 0, 0, Map.of()))))).build();
    }
    private ShipInstance ship(String id) { return new ShipInstance(id, "design", "owner", 100, 0, 10, Map.of("steel", 5.0)); }
    private <T> T fx(Callable<T> work) throws Exception {
        var task = new FutureTask<>(work);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }

    @Test void detachingShipsStagesWithoutMutationAndReportsActualExecution() throws Exception {
        Label feedback = fx(() -> {
            var initial = state();
            var controller = new HumanController();
            var message = new Label();
            var card = FleetOrganizationCard.create(initial, "owner", controller, message);
            ComboBox<?> source = (ComboBox<?>) card.lookup("#fleet-source");
            assertEquals(2, source.getItems().size());
            ListView<?> members = (ListView<?>) card.lookup("#fleet-members");
            members.getSelectionModel().clearAndSelect(1);
            ((TextField) card.lookup("#fleet-split-name")).setText("Supply ships");
            var detach = (Button) card.lookup("#fleet-split");
            assertFalse(detach.isDisabled());
            detach.fire();
            assertEquals(1, controller.getCommandQueue().size());
            assertEquals(2, initial.fleets().getFirst().ships().size());
            assertTrue(message.getText().startsWith("Queued request"));
            var next = controller.getCommandQueue().drainAndExecute(initial);
            var added = next.fleets().getLast();
            assertEquals("Supply ships", added.name());
            assertEquals(List.of("two"), added.ships().stream().map(ShipInstance::id).toList());
            assertEquals(1, next.fleets().getFirst().ships().size());
            return message;
        });
        fx(() -> { assertTrue(feedback.getText().startsWith("Completed request")); return null; });
    }

    @Test void movingAndMergingUseCurrentSelectionsAndRemoveEmptiedFleets() throws Exception {
        fx(() -> {
            for (String action : List.of("#fleet-transfer", "#fleet-merge")) {
                var initial = state();
                var controller = new HumanController();
                var card = FleetOrganizationCard.create(initial, "owner", controller, new Label());
                Button button = (Button) card.lookup(action);
                assertFalse(button.isDisabled());
                button.fire();
                var next = controller.getCommandQueue().drainAndExecute(initial);
                assertEquals(action.equals("#fleet-transfer") ? 2 : 3, next.fleets().stream()
                        .filter(fleet -> fleet.id().equals("target")).findFirst().orElseThrow().ships().size());
                assertEquals(action.equals("#fleet-transfer") ? 3 : 2, next.fleets().size());
                assertEquals(initial.fleets().getLast(), next.fleets().stream().filter(fleet -> fleet.id().equals("foreign")).findFirst().orElseThrow());
            }
            return null;
        });
    }

    @Test void membershipChangesRequireCommandLinksForEveryAffectedFleet() throws Exception {
        fx(() -> {
            var disconnected = remoteState(false);
            var blocked = FleetOrganizationCard.create(disconnected, "owner", new HumanController(), new Label());
            for (String id : List.of("#fleet-transfer", "#fleet-merge", "#fleet-split", "#fleet-detach-independent")) {
                var button = (Button) blocked.lookup(id);
                assertTrue(button.isDisabled(), id);
                assertTrue(button.getTooltip().getText().contains("No staffed, inhabited station"), id);
            }
            assertFalse(((Button) blocked.lookup("#fleet-rename")).isDisabled(),
                    "Renaming local fleet metadata does not require a radio link");

            var connected = FleetOrganizationCard.create(remoteState(true), "owner", new HumanController(), new Label());
            for (String id : List.of("#fleet-transfer", "#fleet-merge", "#fleet-split", "#fleet-detach-independent"))
                assertFalse(((Button) connected.lookup(id)).isDisabled(), id);
            return null;
        });
    }

    @Test void staleLocationReportsRejectionAndLeavesActualStateUnchanged() throws Exception {
        Label feedback = fx(() -> {
            var initial = state();
            var controller = new HumanController();
            var message = new Label();
            var card = FleetOrganizationCard.create(initial, "owner", controller, message);
            ((Button) card.lookup("#fleet-transfer")).fire();
            var changed = initial.withFleets(initial.fleets().stream().map(fleet -> fleet.id().equals("target")
                    ? fleet.withLocation(FleetLocation.at(FleetLocation.Site.orbit("earth"))) : fleet).toList());
            assertSame(changed, controller.getCommandQueue().drainAndExecute(changed));
            return message;
        });
        fx(() -> { assertTrue(feedback.getText().contains("rejected")); return null; });
    }

    private GameState remoteState(boolean inhabitedStation) {
        var earth = new Planet("earth", "Earth", "", 5.97e24, 9.81, 149_600_000,
                0, 12_742, "rock", "", false, 0, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30,
                1_392_700, "yellow", List.of(earth), List.of());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1000, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        var design = new ShipDesign("autonomous", "Autonomous probe", "owner", ShipRole.EXPLORER,
                "steel", List.of("mod_uncrewed_control_module"), "steel", 0,
                1000, 0, 1000, 0, 1, 0, 0, false, false);
        var location = FleetLocation.at(FleetLocation.Site.orbit("earth", 500));
        var source = new Fleet("source", "Source", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(remoteShip("one"), remoteShip("two")), location);
        var target = new Fleet("target", "Target", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(remoteShip("three")), location);
        var builder = GameState.builder().solarSystems(List.of(system)).empires(List.of(owner))
                .shipDesigns(List.of(design)).fleets(List.of(source, target));
        if (inhabitedStation) builder.orbitalStations(List.of(communicationStation()));
        return builder.build();
    }

    private ShipInstance remoteShip(String id) {
        return new ShipInstance(id, "autonomous", "owner", 100, 0, 10, Map.of("steel", 5.0));
    }

    private OrbitalStation communicationStation() {
        var control = new StationModule("command", "Command core", StationModule.TYPE_CONTROL,
                1, 100, 1, 0, Map.of(), "bureaucrat", 1, true, 1, 0);
        var radio = SensorModuleCatalog.stationModule(SensorModuleCatalog.BASIC);
        return new OrbitalStation("station", "Manned station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 12, List.of(control, radio), Map.of(),
                10, 2, 0, 0, 1000, 1000, "steel", 1, true,
                List.of(new Population("human", Map.of(20, 10L))));
    }
}
