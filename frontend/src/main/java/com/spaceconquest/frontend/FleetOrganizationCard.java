package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.GameCommand;
import com.spaceconquest.control.command.MergeFleetsCommand;
import com.spaceconquest.control.command.RenameFleetCommand;
import com.spaceconquest.control.command.SplitFleetCommand;
import com.spaceconquest.control.command.DetachIndependentShipsCommand;
import com.spaceconquest.control.command.TransferFleetShipsCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipInstance;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.util.StringConverter;
import java.util.List;
import java.util.UUID;

/** Membership workbench using snapshot previews and tracked tick commands. */
final class FleetOrganizationCard {
    private FleetOrganizationCard() {}

    static VBox create(GameState state, String owner, HumanController controller, Label feedback) {
        VBox box = new VBox(7);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(25, 45, 75, 0.75); -fx-background-radius: 8;");
        Label title = label(LocalizationCatalog.text("ui.fleet_organization.title"));
        box.getChildren().addAll(title, label(LocalizationCatalog.text("ui.fleet_organization.description")));
        if (state == null) return box;
        ComboBox<Fleet> source = fleets();
        source.setId("fleet-source");
        source.getItems().addAll(state.fleets().stream().filter(fleet -> owner.equals(fleet.ownerEntityId()) && !fleet.ships().isEmpty()).toList());
        if (source.getItems().isEmpty()) {
            box.getChildren().add(label(LocalizationCatalog.text("ui.fleet_organization.empty")));
            return box;
        }
        ComboBox<Fleet> destination = fleets();
        destination.setId("fleet-destination");
        ListView<ShipInstance> ships = new ListView<>();
        ships.setId("fleet-members");
        ships.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        ships.setPrefHeight(135);
        ships.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(ShipInstance ship, boolean empty) {
                super.updateItem(ship, empty);
                setText(empty || ship == null ? null : state.shipDesigns().stream()
                        .filter(design -> design.id().equals(ship.designId())).findFirst()
                        .map(design -> design.name() + " | " + ShipCapabilityDisplayNames.summary(design))
                        .orElse(FleetDisplayNames.ship(state, ship.id())));
            }
        });
        TextField name = new TextField();
        name.setId("fleet-split-name");
        name.setPromptText(LocalizationCatalog.text("ui.fleet_organization.new_name"));
        TextField renamed = new TextField();
        renamed.setId("fleet-rename-name");
        String newId = "fleet_" + UUID.randomUUID();
        Button transfer = new Button(LocalizationCatalog.text("ui.fleet_organization.move"));
        transfer.setId("fleet-transfer");
        Button merge = new Button(LocalizationCatalog.text("ui.fleet_organization.merge"));
        merge.setId("fleet-merge");
        Button split = new Button(LocalizationCatalog.text("ui.fleet_organization.split"));
        split.setId("fleet-split");
        Button detach = new Button(LocalizationCatalog.text("ui.fleet_organization.detach_independent"));
        detach.setId("fleet-detach-independent");
        Button rename = new Button(LocalizationCatalog.text("ui.fleet_organization.rename"));
        rename.setId("fleet-rename");
        Label availability = label("");
        Runnable refresh = () -> {
            Fleet selected = source.getValue(), target = destination.getValue();
            if (selected == null) return;
            List<String> ids = selected(ships);
            String targetId = target == null ? null : target.id();
            String splitProblem = new SplitFleetCommand(owner, selected.id(), ids, newId, name.getText()).problem(state);
            String detachProblem = new DetachIndependentShipsCommand(owner, selected.id(), ids).problem(state);
            String moveProblem = new TransferFleetShipsCommand(owner, selected.id(), targetId, ids).problem(state);
            String mergeProblem = new MergeFleetsCommand(owner, selected.id(), targetId).problem(state);
            boolean sourceLinked = CommandLinkCoverage.canReceiveOrders(state, selected);
            boolean destinationLinked = target == null || CommandLinkCoverage.canReceiveOrders(state, target);
            String sourceLinkMessage = sourceLinked ? null : CommandLinkStatus.forFleet(state, selected);
            String destinationLinkMessage = destinationLinked || target == null
                    ? null : CommandLinkStatus.forFleet(state, target);
            transfer.setDisable(controller == null || moveProblem != null || !sourceLinked || !destinationLinked);
            split.setDisable(controller == null || splitProblem != null || !sourceLinked);
            detach.setDisable(controller == null || detachProblem != null || !sourceLinked);
            merge.setDisable(controller == null || mergeProblem != null || !sourceLinked || !destinationLinked);
            linkTooltip(transfer, sourceLinkMessage != null ? sourceLinkMessage : destinationLinkMessage);
            linkTooltip(split, sourceLinkMessage);
            linkTooltip(detach, sourceLinkMessage);
            linkTooltip(merge, sourceLinkMessage != null ? sourceLinkMessage : destinationLinkMessage);
            rename.setDisable(controller == null || !new RenameFleetCommand(owner, selected.id(), renamed.getText()).validate(state));
            availability.setText(LocalizationCatalog.format("ui.fleet_organization.availability", ids.size(), selected.ships().size(),
                    LocalizationCatalog.text(splitProblem == null ? "ui.fleet_organization.available" : "ui.fleet_organization.unavailable"),
                    LocalizationCatalog.text(moveProblem == null ? "ui.fleet_organization.available" : "ui.fleet_organization.unavailable")));
        };
        Runnable populate = () -> {
            Fleet selected = source.getValue();
            if (selected == null) return;
            ships.getItems().setAll(selected.ships());
            ships.getSelectionModel().selectFirst();
            destination.getItems().setAll(source.getItems().stream().filter(fleet -> !fleet.id().equals(selected.id())).toList());
            destination.setValue(destination.getItems().isEmpty() ? null : destination.getItems().getFirst());
            name.setText(LocalizationCatalog.format("ui.fleet_organization.detachment_name", selected.name()));
            renamed.setText(selected.name());
            refresh.run();
        };
        source.valueProperty().addListener((observable, old, selected) -> populate.run());
        destination.valueProperty().addListener((observable, old, selected) -> refresh.run());
        ships.getSelectionModel().getSelectedItems().addListener((javafx.collections.ListChangeListener<ShipInstance>) change -> refresh.run());
        name.textProperty().addListener((observable, old, value) -> refresh.run());
        renamed.textProperty().addListener((observable, old, value) -> refresh.run());
        List<Button> actions = List.of(transfer, merge, split, detach, rename);
        transfer.setOnAction(event -> stage(new TransferFleetShipsCommand(owner, source.getValue().id(), destination.getValue().id(),
                selected(ships)), "move", state, controller, feedback, actions));
        merge.setOnAction(event -> stage(new MergeFleetsCommand(owner, source.getValue().id(), destination.getValue().id()),
                "merge", state, controller, feedback, actions));
        split.setOnAction(event -> stage(new SplitFleetCommand(owner, source.getValue().id(), selected(ships), newId, name.getText()),
                "split", state, controller, feedback, actions));
        detach.setOnAction(event -> stage(new DetachIndependentShipsCommand(owner, source.getValue().id(), selected(ships)),
                "detach_independent", state, controller, feedback, actions));
        rename.setOnAction(event -> stage(new RenameFleetCommand(owner, source.getValue().id(), renamed.getText()),
                "rename", state, controller, feedback, actions));
        Button selectAll = new Button(LocalizationCatalog.text("ui.fleet_organization.select_all"));
        selectAll.setOnAction(event -> ships.getSelectionModel().selectAll());
        box.getChildren().addAll(new HBox(7, label(LocalizationCatalog.text("ui.fleet_organization.source")), source, renamed, rename),
                label(LocalizationCatalog.text("ui.fleet_organization.selection_help")), ships, selectAll,
                new HBox(7, label(LocalizationCatalog.text("ui.fleet_organization.destination")), destination, transfer, merge), new HBox(7, name, split, detach), availability);
        source.setValue(source.getItems().getFirst());
        return box;
    }

    private static List<String> selected(ListView<ShipInstance> ships) {
        return ships.getSelectionModel().getSelectedItems().stream().map(ShipInstance::id).toList();
    }

    private static void linkTooltip(Button button, String message) {
        button.setTooltip(message == null ? null : new javafx.scene.control.Tooltip(message));
    }

    private static void stage(GameCommand command, String action, GameState state, HumanController controller,
                              Label feedback, List<Button> buttons) {
        if (controller == null || !command.validate(state)) {
            feedback.setText(LocalizationCatalog.text("ui.fleet_organization.unavailable_feedback"));
            return;
        }
        buttons.forEach(button -> button.setDisable(true));
        String actionName = LocalizationCatalog.text("ui.fleet_organization.action." + action);
        feedback.setText(LocalizationCatalog.format("ui.fleet_organization.queued", actionName));
        controller.stageTrackedCommand(command).whenComplete((outcome, failure) -> Platform.runLater(() -> {
            feedback.setText(failure != null ? LocalizationCatalog.text("ui.fleet_organization.failed")
                    : switch (outcome) {
                        case EXECUTED -> LocalizationCatalog.format("ui.fleet_organization.completed", actionName);
                        case REJECTED -> LocalizationCatalog.text("ui.fleet_organization.rejected");
                        case CANCELLED -> LocalizationCatalog.text("ui.fleet_organization.cancelled");
                    });
        }));
    }
    private static ComboBox<Fleet> fleets() {
        ComboBox<Fleet> combo = new ComboBox<>();
        combo.setConverter(new StringConverter<>() {
            @Override public String toString(Fleet fleet) { return fleet == null ? "" : LocalizationCatalog.format("ui.fleet_organization.fleet_choice", fleet.name(), fleet.ships().size()); }
            @Override public Fleet fromString(String text) { return null; }
        });
        return combo;
    }
    private static Label label(String text) {
        Label label = new Label(text);
        label.setTextFill(Color.LIGHTCYAN);
        label.setWrapText(true);
        return label;
    }
}
