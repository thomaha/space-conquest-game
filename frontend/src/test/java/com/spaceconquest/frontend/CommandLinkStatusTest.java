package com.spaceconquest.frontend;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.*;
import com.spaceconquest.control.HumanController;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.HBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class CommandLinkStatusTest {
    @BeforeAll
    static void startFx() {
        try { Platform.startup(() -> {}); } catch (IllegalStateException ignored) { /* Already started. */ }
    }

    @Test
    void fleetStatusExplainsMissingAndAvailableLinks() {
        var fleet = autonomousFleet();
        assertTrue(CommandLinkStatus.forFleet(world(fleet), fleet).contains("No staffed, inhabited station"));
        assertTrue(CommandLinkStatus.forFleet(world(fleet), fleet).contains("current orders continue"));
        assertTrue(CommandLinkStatus.forFleet(world(fleet, station(true)), fleet).contains("new orders are available"));
    }

    @Test
    void automatedStationsReportMissingAndAvailableLinks() {
        var target = automatedStation();
        var disconnected = world(autonomousFleet(), target);
        assertTrue(CommandLinkStatus.forStation(disconnected, target)
                .contains("No staffed, inhabited station"));
        assertTrue(CommandLinkStatus.forStation(disconnected, target)
                .contains("ongoing station operations continue"));
        assertTrue(CommandLinkStatus.forStation(world(autonomousFleet(), station(true), target), target)
                .contains("new station orders are available"));
    }

    @Test
    void stationOrderControlTooltipExplainsMissingPath() throws Exception {
        var target = automatedStation();
        var disconnected = world(autonomousFleet(), target);
        fx(() -> {
            var control = new Button("Assign work");
            CommandLinkStatus.gateStation(disconnected, target, control);
            assertTrue(control.isDisabled());
            assertTrue(control.getTooltip().getText().contains("No staffed, inhabited station"));
            return null;
        });
    }

    @Test
    void fleetViewRebuildReenablesOrdersAfterLinkRecovery() throws Exception {
        var fleet = autonomousFleet();
        var disconnected = world(fleet);
        var connected = world(fleet, station(true));
        fx(() -> {
            var view = new FleetManagementView(null);
            view.setPlayerEmpireId("owner");
            view.setHumanController(new HumanController());
            view.initializeAfterConstruction();
            view.updateData(disconnected);
            view.show();
            new javafx.scene.Scene(view.getRoot());
            view.getRoot().applyCss();
            view.getRoot().layout();
            @SuppressWarnings("unchecked") var systemChoice = (javafx.scene.control.ComboBox<String>)
                    view.getRoot().lookup("#shipyard-system");
            assertEquals(List.of("sol"), systemChoice.getItems());
            assertEquals("Sol", systemChoice.getConverter().toString("sol"));
            assertTrue(button(view.getRoot(), "Set stance").isDisabled());

            view.updateData(connected);
            view.getRoot().applyCss();
            view.getRoot().layout();
            assertFalse(button(view.getRoot(), "Set stance").isDisabled());
            return null;
        });
    }

    @Test
    void stationOrderControlIsAvailableOnRefreshedLinkedSnapshot() throws Exception {
        var target = automatedStation();
        var disconnected = world(autonomousFleet(), target);
        var connected = world(autonomousFleet(), station(true), target);
        fx(() -> {
            var unavailable = new Button("Assign work");
            CommandLinkStatus.gateStation(disconnected, target, unavailable);
            assertTrue(unavailable.isDisabled());

            var refreshed = new Button("Assign work");
            CommandLinkStatus.gateStation(connected, target, refreshed);
            assertFalse(refreshed.isDisabled());
            return null;
        });
    }

    @Test
    void independentShipOrderControlsRecoverWhenRefreshedSnapshotRestoresLink() throws Exception {
        var proxy = autonomousFleet();
        var independent = new IndependentShip(proxy.ships().getFirst(), "sol", 0, 0,
                proxy.location(), "ALL");
        var disconnected = world(proxy).toBuilder().fleets(List.of())
                .independentShips(List.of(independent)).build();
        var connected = disconnected.toBuilder().orbitalStations(List.of(station(true))).build();

        fx(() -> {
            var offlineCard = IndependentShipsCard.create(disconnected, "owner", () -> disconnected,
                    null, new javafx.scene.control.Label());
            assertTrue(button(offlineCard, "Set combat priority").isDisabled());

            var refreshedCard = IndependentShipsCard.create(connected, "owner", () -> connected,
                    null, new javafx.scene.control.Label());
            assertFalse(button(refreshedCard, "Set combat priority").isDisabled());
            return null;
        });
    }

    private Button button(Parent parent, String text) {
        var matching = parent.lookupAll(".button").stream().filter(Button.class::isInstance)
                .map(Button.class::cast).filter(button -> text.equals(button.getText())).findFirst();
        if (matching.isPresent()) return matching.get();
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof Button button && text.equals(button.getText())) return button;
            if (child instanceof Parent nested) {
                try { return button(nested, text); }
                catch (IllegalArgumentException ignored) { /* Search the remaining controls. */ }
            }
        }
        throw new IllegalArgumentException("Button not found: " + text);
    }

    @Test
    void unavailableOrderControlIsDisabledAndExplainsTheMissingLink() throws Exception {
        var fleet = autonomousFleet();
        var disconnected = world(fleet);
        var connected = world(fleet, station(true));
        fx(() -> {
            var blockedButton = new Button("Move");
            var blockedPanel = new HBox(blockedButton);
            CommandLinkStatus.gateFleet(disconnected, fleet, blockedPanel);
            assertTrue(blockedButton.isDisabled());
            assertTrue(blockedButton.getTooltip().getText().contains("No command link"));

            var availableButton = new Button("Move");
            CommandLinkStatus.gateFleet(connected, fleet, new HBox(availableButton));
            assertFalse(availableButton.isDisabled());
            return null;
        });
    }

    private GameState world(Fleet fleet) {
        return world(fleet, new OrbitalStation[0]);
    }

    private GameState world(Fleet fleet, OrbitalStation... stations) {
        var earth = new Planet("earth", "Earth", "", 5.97e24, 9.81, 149_600_000,
                0, 12_742, "rock", "", false, 0, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1.989e30,
                1_392_700, "yellow", List.of(earth), List.of());
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1000, 0,
                List.of("sol"), List.of(), Map.of(), List.of(), List.of());
        return GameState.builder().solarSystems(List.of(system)).empires(List.of(owner))
                .shipDesigns(List.of(new ShipDesign("autonomous", "Autonomous probe", "owner",
                        ShipRole.EXPLORER, "steel", List.of("mod_uncrewed_control_module"), "steel", 0,
                        1000, 0, 1000, 0, 1, 0, 0, false, false)))
                .fleets(List.of(fleet)).orbitalStations(List.of(stations)).build();
    }

    private Fleet autonomousFleet() {
        var ship = new ShipInstance("probe", "autonomous", "owner", 100, 0, 100, Map.of());
        return new Fleet("probe-fleet", "Probe", "owner", "sol", "", 0, 0, 0,
                false, "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.orbit("earth", 500)));
    }

    private OrbitalStation station(boolean inhabited) {
        var control = new StationModule("command", "Command core", StationModule.TYPE_CONTROL,
                1, 100, 1, 0, Map.of(), "bureaucrat", 1, true, 1, 0);
        var radio = SensorModuleCatalog.stationModule(SensorModuleCatalog.BASIC);
        var population = inhabited ? List.of(new Population("human", Map.of(20, 10L))) : List.<Population>of();
        return new OrbitalStation("station", "Station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 12, List.of(control, radio), Map.of(),
                10, 2, 0, 0, 1000, 1000, "steel", 1, true, population);
    }

    private OrbitalStation automatedStation() {
        var control = ShipyardTechnology.stationModuleTemplate("automated_control_core").module();
        return new OrbitalStation("automated", "Automated station", "sol", "earth", "owner",
                OrbitalStation.OWNERSHIP_PUBLIC_STATE, 12, List.of(control), Map.of(),
                10, 2, 0, 0, 1000, 1000, "steel", 1, true, List.of());
    }

    private static <T> T fx(Callable<T> work) throws Exception {
        var task = new FutureTask<>(work);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }
}
