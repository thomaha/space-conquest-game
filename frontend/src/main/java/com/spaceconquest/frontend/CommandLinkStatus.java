package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.IndependentShip;
import javafx.scene.control.Label;
import javafx.scene.control.Control;
import javafx.scene.control.Tooltip;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.paint.Color;

/** Snapshot-derived explanation of whether an automated platform can receive new orders. */
final class CommandLinkStatus {
    private CommandLinkStatus() {}

    static String forFleet(GameState snapshot, Fleet fleet) {
        if (!CommandLinkCoverage.requiresRemoteCommandLink(snapshot, fleet)) return null;
        return CommandLinkCoverage.canReceiveOrders(snapshot, fleet)
                ? LocalizationCatalog.text("ui.command_link.active")
                : LocalizationCatalog.format("ui.command_link.current_orders_continue", failureExplanation(snapshot, fleet));
    }

    static String forIndependentShip(GameState snapshot, IndependentShip ship) {
        if (snapshot == null || ship == null) return LocalizationCatalog.text("ui.command_link.status_unavailable");
        var proxy = ship.asFleetProxy();
        if (!CommandLinkCoverage.requiresRemoteCommandLink(snapshot, proxy)) return null;
        return CommandLinkCoverage.shipCanReceiveOrders(snapshot, ship.id())
                ? LocalizationCatalog.text("ui.command_link.active")
                : LocalizationCatalog.format("ui.command_link.current_orders_continue", failureExplanation(snapshot, proxy));
    }

    static String forShip(GameState snapshot, String shipId) {
        if (snapshot == null || shipId == null) return LocalizationCatalog.text("ui.command_link.status_unavailable");
        var fleet = snapshot.fleets().stream().filter(item -> item.ships().stream()
                .anyMatch(ship -> shipId.equals(ship.id()))).findFirst().orElse(null);
        if (fleet != null) return forFleet(snapshot, fleet);
        var independent = snapshot.independentShips().stream().filter(ship -> shipId.equals(ship.id()))
                .findFirst().orElse(null);
        return independent == null ? null : forIndependentShip(snapshot, independent);
    }

    static boolean shipCanReceiveOrders(GameState snapshot, String shipId) {
        return CommandLinkCoverage.shipCanReceiveOrders(snapshot, shipId);
    }

    static String forStation(GameState snapshot, OrbitalStation station) {
        if (snapshot == null || station == null) return LocalizationCatalog.text("ui.command_link.station_status_unavailable");
        boolean hasControl = station.modules().stream().anyMatch(module ->
                StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type()));
        if (!hasControl) return null;
        boolean staffedOnline = station.residentCount() > 0 && station.modules().stream().anyMatch(module ->
                module.isOnline() && StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type())
                        && module.requiredWorkers() > 0);
        if (staffedOnline) return LocalizationCatalog.text("ui.command_link.staffed_online");
        boolean automatedInstalled = station.modules().stream().anyMatch(module ->
                StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type()) && module.requiredWorkers() == 0);
        if (!automatedInstalled) return LocalizationCatalog.text("ui.command_link.no_control_module");
        boolean automatedOnline = station.modules().stream().anyMatch(module -> module.isOnline()
                && StationModule.TYPE_CONTROL.equalsIgnoreCase(module.type()) && module.requiredWorkers() == 0);
        if (!automatedOnline) return LocalizationCatalog.text("ui.command_link.automated_offline");
        return CommandLinkCoverage.canReceiveStationOrders(snapshot, station)
                ? LocalizationCatalog.text("ui.command_link.station_active")
                : LocalizationCatalog.format("ui.command_link.station_orders_continue", failureExplanation(snapshot, station));
    }

    static Label label(String text) {
        if (text == null) return null;
        Label label = new Label(text);
        label.setTextFill(Color.LIGHTCYAN);
        label.setWrapText(true);
        return label;
    }

    static void gateFleet(GameState snapshot, Fleet fleet, Node orderControls) {
        if (orderControls != null) gateFleet(snapshot, fleet, java.util.List.of(orderControls));
    }

    static void gateFleet(GameState snapshot, Fleet fleet, java.util.List<? extends Node> orderControls) {
        if (snapshot == null || fleet == null || orderControls == null
                || CommandLinkCoverage.canReceiveOrders(snapshot, fleet)) return;
        orderControls.stream().filter(java.util.Objects::nonNull)
                .forEach(node -> gate(node, fleetUnavailable(snapshot, fleet)));
    }

    static void gateIndependentShip(GameState snapshot, IndependentShip ship, Node orderControls) {
        if (orderControls != null) gateIndependentShip(snapshot, ship, java.util.List.of(orderControls));
    }

    static void gateIndependentShip(GameState snapshot, IndependentShip ship,
                                    java.util.List<? extends Node> orderControls) {
        if (snapshot == null || ship == null || orderControls == null
                || CommandLinkCoverage.shipCanReceiveOrders(snapshot, ship.id())) return;
        orderControls.stream().filter(java.util.Objects::nonNull)
                .forEach(node -> gate(node, fleetUnavailable(snapshot, ship.asFleetProxy())));
    }

    static <T extends Node> T gateStation(GameState snapshot, OrbitalStation station, T orderControls) {
        if (orderControls == null || snapshot == null || station == null
                || CommandLinkCoverage.canReceiveStationOrders(snapshot, station)) return orderControls;
        gate(orderControls, forStation(snapshot, station));
        return orderControls;
    }

    private static String fleetUnavailable(GameState snapshot, Fleet fleet) {
        return LocalizationCatalog.format("ui.command_link.no_link_orders_continue", failureExplanation(snapshot, fleet));
    }

    private static String failureExplanation(GameState snapshot, Fleet fleet) {
        return failureExplanation(snapshot, CommandLinkCoverage.diagnoseFailure(snapshot, fleet));
    }

    private static String failureExplanation(GameState snapshot, OrbitalStation station) {
        return failureExplanation(snapshot, CommandLinkCoverage.diagnoseFailure(snapshot, station));
    }

    private static String failureExplanation(GameState snapshot, CommandLinkCoverage.FailureDiagnostic diagnostic) {
        if (diagnostic == null) return LocalizationCatalog.text("ui.command_link.no_link_available");
        String explanation = switch (diagnostic.reason()) {
            case NO_RADIO -> LocalizationCatalog.text("ui.command_link.failure.no_radio");
            case RADIO_DAMAGED -> LocalizationCatalog.text("ui.command_link.failure.radio_damaged");
            case RADIO_UNPOWERED -> LocalizationCatalog.text("ui.command_link.failure.radio_unpowered");
            case DAMAGED_RELAY -> LocalizationCatalog.text("ui.command_link.failure.damaged_relay");
            case UNPOWERED_RELAY -> LocalizationCatalog.text("ui.command_link.failure.unpowered_relay");
            case STATION_RELAY_OFFLINE -> LocalizationCatalog.text("ui.command_link.failure.station_relay_offline");
            case MULTIPLE_RELAYS_OFFLINE -> LocalizationCatalog.text("ui.command_link.failure.multiple_relays_offline");
            case STATION_RADIO_UNAVAILABLE -> LocalizationCatalog.text("ui.command_link.failure.station_radio_unavailable");
            case STATION_RADIO_OFFLINE -> LocalizationCatalog.text("ui.command_link.failure.station_radio_offline");
            case STATION_CONTROL_OFFLINE -> LocalizationCatalog.text("ui.command_link.failure.station_control_offline");
            case NO_INHABITED_COMMAND_ORIGIN -> LocalizationCatalog.text("ui.command_link.failure.no_command_origin");
            case NO_PATH -> LocalizationCatalog.text("ui.command_link.failure.no_path");
        };
        if (!diagnostic.relays().isEmpty()) explanation += " " + LocalizationCatalog.format("ui.command_link.implicated_relays",
                diagnostic.relays().stream().map(id -> FleetDisplayNames.ship(snapshot, id)).toList());
        return explanation;
    }

    private static void gate(Node node, String explanation) {
        Tooltip tooltip = new Tooltip(explanation);
        if (!node.disableProperty().isBound()) node.setDisable(true);
        if (node instanceof Control control) {
            control.setTooltip(tooltip);
        } else Tooltip.install(node, tooltip);
        if (node instanceof Parent parent)
            parent.getChildrenUnmodifiable().forEach(child -> gate(child, explanation));
    }
}
