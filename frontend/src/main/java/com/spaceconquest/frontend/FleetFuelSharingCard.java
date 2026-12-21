package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.ShareFleetFuelCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetFuelSharing;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipSupplyTransfer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.util.StringConverter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/** Calculates distribution off the FX thread and stages the reviewed immutable allocation. */
final class FleetFuelSharingCard {
    private final GameState state;
    private final String owner;
    private final HumanController controller;
    private final Label feedback;
    private final ComboBox<Fleet> fleet = new ComboBox<>();
    private final ListView<ShipInstance> donors = ships("fuel-suppliers");
    private final ListView<ShipInstance> receivers = ships("fuel-receivers");
    private final ComboBox<ShipSupplyTransferCard.Supply> supply = new ComboBox<>();
    private final ComboBox<ShipSupplyTransfer.Source> source = new ComboBox<>();
    private final Spinner<Integer> target = new Spinner<>(1, 100, 100, 5);
    private final Spinner<Integer> reserve = new Spinner<>(0, 100, 25, 5);
    private final Label preview = label("");
    private final Button share = new Button(LocalizationCatalog.text("ui.fuel_sharing.share"));
    private long generation;
    private ShareFleetFuelCommand reviewed;

    private FleetFuelSharingCard(GameState state, String owner, HumanController controller, Label feedback) {
        this.state = state;
        this.owner = owner;
        this.controller = controller;
        this.feedback = feedback;
        donors.setCellFactory(view -> shipCell(state));
        receivers.setCellFactory(view -> shipCell(state));
    }
    static VBox create(GameState state, String owner, HumanController controller, Label feedback) {
        return new FleetFuelSharingCard(state, owner, controller, feedback).build();
    }
    private VBox build() {
        VBox box = new VBox(7);
        box.setPadding(new Insets(12));
        box.setStyle("-fx-background-color: rgba(25, 45, 75, 0.75); -fx-background-radius: 8;");
        box.getChildren().add(label(LocalizationCatalog.text("ui.fuel_sharing.title")));
        if (state == null) return box;
        fleet.setId("fuel-receiver-fleet");
        fleet.setConverter(new StringConverter<>() {
            @Override public String toString(Fleet item) { return item == null ? "" : item.name(); }
            @Override public Fleet fromString(String text) { return null; }
        });
        fleet.getItems().addAll(state.fleets().stream().filter(item -> Objects.equals(owner, item.ownerEntityId()) && !item.ships().isEmpty()).toList());
        if (fleet.getItems().isEmpty()) {
            box.getChildren().add(label(LocalizationCatalog.text("ui.fuel_sharing.no_fleets")));
            return box;
        }
        source.setId("fuel-share-source");
        source.setConverter(new StringConverter<>() {
            @Override public String toString(ShipSupplyTransfer.Source value) {
                return value == null ? "" : LocalizationCatalog.text("ui.ship_supply.source."
                        + value.name().toLowerCase(java.util.Locale.ROOT));
            }
            @Override public ShipSupplyTransfer.Source fromString(String text) { return null; }
        });
        source.getItems().addAll(ShipSupplyTransfer.Source.values());
        source.setValue(ShipSupplyTransfer.Source.CARGO);
        supply.setId("fuel-share-supply");
        target.setId("fuel-target-percent");
        reserve.setId("fuel-reserve-percent");
        share.setId("fleet-share-fuel");
        share.setDisable(true);
        preview.setId("fuel-share-preview");
        fleet.valueProperty().addListener((observable, old, selected) -> populate());
        donors.getSelectionModel().getSelectedItems().addListener((javafx.collections.ListChangeListener<ShipInstance>) change -> refresh());
        receivers.getSelectionModel().getSelectedItems().addListener((javafx.collections.ListChangeListener<ShipInstance>) change -> refresh());
        supply.valueProperty().addListener((observable, old, selected) -> refresh());
        source.valueProperty().addListener((observable, old, selected) -> refresh());
        target.valueProperty().addListener((observable, old, selected) -> refresh());
        reserve.valueProperty().addListener((observable, old, selected) -> refresh());
        share.setOnAction(event -> stage(box));
        box.getChildren().addAll(new HBox(7, label(LocalizationCatalog.text("ui.fuel_sharing.receiving_fleet")), fleet),
                label(LocalizationCatalog.text("ui.fuel_sharing.selection_help")),
                new HBox(7, new VBox(4, label(LocalizationCatalog.text("ui.fuel_sharing.suppliers")), donors),
                        new VBox(4, label(LocalizationCatalog.text("ui.fuel_sharing.receivers")), receivers)),
                new HBox(7, source, supply), new HBox(7, label(LocalizationCatalog.text("ui.fuel_sharing.receiver_fill")), target,
                        label(LocalizationCatalog.text("ui.fuel_sharing.supplier_reserve")), reserve),
                label(LocalizationCatalog.text("ui.fuel_sharing.reserve_policy")),
                preview, share);
        fleet.setValue(fleet.getItems().getFirst());
        return box;
    }
    private void populate() {
        Fleet selected = fleet.getValue();
        if (selected == null) return;
        donors.getItems().setAll(state.fleets().stream().filter(item -> ShipSupplyTransfer.coLocated(item, selected))
                .flatMap(item -> item.ships().stream()).filter(ship -> Objects.equals(owner, ship.ownerEntityId())).toList());
        receivers.getItems().setAll(selected.ships());
        supply.getItems().setAll(selected.ships().stream().map(ship -> state.shipDesigns().stream()
                        .filter(design -> design.id().equals(ship.designId())).findFirst().orElse(null))
                .filter(Objects::nonNull).flatMap(design -> ShipSupplyTransferCard.supplies(design).stream()).distinct().toList());
        supply.setValue(supply.getItems().isEmpty() ? null : supply.getItems().getFirst());
        donors.getSelectionModel().selectFirst();
        receivers.getSelectionModel().selectAll();
        if (!donors.getSelectionModel().isEmpty()) {
            String donorId = donors.getSelectionModel().getSelectedItem().id();
            for (int index = 0; index < receivers.getItems().size(); index++)
                if (receivers.getItems().get(index).id().equals(donorId)) receivers.getSelectionModel().clearSelection(index);
        }
        refresh();
    }
    private void refresh() {
        long version = ++generation;
        reviewed = null;
        share.setDisable(true);
        share.setTooltip(null);
        var selected = supply.getValue();
        if (selected == null || fleet.getValue() == null) {
            preview.setText(LocalizationCatalog.text("ui.fuel_sharing.select_compatible"));
            return;
        }
        var request = new FleetFuelSharing.Request(owner, fleet.getValue().id(), ids(donors), ids(receivers), source.getValue(),
                selected.destination(), selected.id(), target.getValue() / 100.0, reserve.getValue() / 100.0);
        preview.setText(LocalizationCatalog.text("ui.fuel_sharing.calculating"));
        FrontendWorkPool.supplyAsync(() -> FleetFuelSharing.preview(state, request)).whenComplete((plan, failure) -> Platform.runLater(() -> {
            if (version != generation) return;
            if (failure != null) {
                preview.setText(LocalizationCatalog.text("ui.fuel_sharing.preview_failed"));
                return;
            }
            String linkFailure = commandLinkFailure();
            preview.setText(describe(plan, state) + (linkFailure == null ? "" : "\n" + linkFailure));
            reviewed = new ShareFleetFuelCommand(request, plan.transfers());
            share.setDisable(controller == null || !plan.available() || linkFailure != null);
            if (linkFailure != null) share.setTooltip(new javafx.scene.control.Tooltip(linkFailure));
        }));
    }

    private String commandLinkFailure() {
        var participatingShips = new java.util.HashSet<String>();
        participatingShips.addAll(ids(donors));
        participatingShips.addAll(ids(receivers));
        return state.fleets().stream().filter(candidate -> candidate.ships().stream()
                        .anyMatch(ship -> participatingShips.contains(ship.id())))
                .filter(candidate -> !CommandLinkCoverage.canReceiveOrders(state, candidate))
                .map(candidate -> CommandLinkStatus.forFleet(state, candidate))
                .filter(Objects::nonNull).findFirst().orElse(null);
    }
    private void stage(VBox box) {
        if (reviewed == null || controller == null || share.isDisabled()) return;
        ++generation;
        box.setDisable(true);
        feedback.setText(LocalizationCatalog.text("ui.fuel_sharing.queued"));
        controller.stageTrackedCommand(reviewed).whenComplete((outcome, failure) -> Platform.runLater(() -> feedback.setText(
                failure != null ? LocalizationCatalog.text("ui.fuel_sharing.failed") : switch (outcome) {
                    case EXECUTED -> LocalizationCatalog.text("ui.fuel_sharing.completed");
                    case REJECTED -> LocalizationCatalog.text("ui.fuel_sharing.rejected");
                    case CANCELLED -> LocalizationCatalog.text("ui.fuel_sharing.cancelled");
                })));
    }
    private static String describe(FleetFuelSharing.Plan plan, GameState state) {
        StringBuilder text = new StringBuilder(LocalizationCatalog.format("ui.fuel_sharing.total",
                String.format(Locale.getDefault(), "%.2f", plan.totalKg())));
        for (var transfer : plan.transfers()) text.append("\n").append(LocalizationCatalog.format("ui.fuel_sharing.transfer",
                FleetDisplayNames.ship(state, transfer.donorShipId()), FleetDisplayNames.ship(state, transfer.receiverShipId()),
                String.format(Locale.getDefault(), "%.2f", transfer.quantityKg())));
        for (var balance : plan.balances()) {
            String shortfall = balance.shortfallKg() > 1e-8 ? LocalizationCatalog.format("ui.fuel_sharing.shortfall",
                    String.format(Locale.getDefault(), "%.2f", balance.shortfallKg())) : "";
            text.append("\n").append(LocalizationCatalog.format("ui.fuel_sharing.balance",
                    LocalizationCatalog.text(balance.supplier() ? "ui.fuel_sharing.supplier" : "ui.fuel_sharing.receiver"),
                    FleetDisplayNames.ship(state, balance.shipId()), String.format(Locale.getDefault(), "%.2f", balance.propellantKg()),
                    String.format(Locale.getDefault(), "%.2f", balance.electricalFuelKg()), String.format(Locale.getDefault(), "%.2f", balance.supplyFuelKg()),
                    String.format(Locale.getDefault(), "%.2f", balance.cargoKg()), shortfall));
        }
        for (String explanation : plan.explanations()) text.append("\n").append(FleetFuelSharingExplanationDisplay.text(state, explanation));
        return text.toString();
    }
    private static List<String> ids(ListView<ShipInstance> list) {
        return list.getSelectionModel().getSelectedItems().stream().map(ShipInstance::id).toList();
    }
    private static ListView<ShipInstance> ships(String id) {
        ListView<ShipInstance> list = new ListView<>();
        list.setId(id);
        list.setPrefSize(330, 125);
        list.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        return list;
    }
    private static ListCell<ShipInstance> shipCell(GameState state) {
        return new ListCell<>() {
            @Override protected void updateItem(ShipInstance ship, boolean empty) {
                super.updateItem(ship, empty);
                setText(empty || ship == null ? null : LocalizationCatalog.format("ui.fuel_sharing.ship_fuel",
                        FleetDisplayNames.ship(state, ship.id()), String.format(Locale.getDefault(), "%.1f", ship.currentFuelKg())));
            }
        };
    }
    private static Label label(String text) {
        Label label = new Label(text);
        label.setTextFill(Color.LIGHTCYAN);
        label.setWrapText(true);
        return label;
    }
}
