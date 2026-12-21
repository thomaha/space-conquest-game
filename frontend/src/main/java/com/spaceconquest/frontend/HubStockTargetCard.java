package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.SetHubStockTargetCommand;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetPositioning;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Snapshot-backed inventory settings; edits are queued for the next simulation tick. */
final class HubStockTargetCard {
    private HubStockTargetCard() {}

    static VBox create(GameState state, CommercialHub hub, String empireId,
                       HumanController controller, Label feedback) {
        VBox box = new VBox(6);
        if (state == null || controller == null) return box;
        String system = FleetPositioning.systemForHub(state, hub);
        if (system == null) return box;
        if (state.empires().stream().noneMatch(empire -> empire.id().equals(empireId)
                && empire.controlledSystemIds().contains(system))) return box;
        ComboBox<String> material = new ComboBox<>();
        material.setId("hub-stock-material");
        material.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return MaterialDisplayNames.name(id); }
            @Override public String fromString(String name) { return material.getItems().stream()
                    .filter(id -> MaterialDisplayNames.name(id).equals(name)).findFirst().orElse(null); }
        });
        material.getItems().addAll(state.commercialHubs().stream().flatMap(item -> item.activeOrders().keySet().stream())
                .distinct().filter(id -> !"purified_water".equals(id)
                        || !com.spaceconquest.engine.market.MarketStoragePolicy.surfaceWaterOnDemand(
                        state, hub.entityId())).sorted().toList());
        if (material.getItems().isEmpty()) return box;
        TextField threshold = new TextField();
        TextField target = new TextField();
        threshold.setId("hub-stock-threshold");
        target.setId("hub-stock-target");
        threshold.setPrefColumnCount(10);
        target.setPrefColumnCount(10);
        Label status = new Label();
        status.setId("hub-stock-status");
        status.setStyle("-fx-text-fill: lightcyan;");
        Runnable selectMaterial = () -> {
            var setting = hub.stockTargets().get(material.getValue());
            threshold.setText(setting == null ? "0" : format(setting.reorderThresholdKg()));
            target.setText(setting == null ? "0" : format(setting.targetStockKg()));
            status.setText(LocalizationCatalog.text(setting == null ? "ui.hub_stock.automatic_policy"
                    : setting.refillRequested() ? "ui.hub_stock.refill_requested" : "ui.hub_stock.waiting_threshold"));
        };
        material.setOnAction(event -> selectMaterial.run());
        material.getSelectionModel().selectFirst();
        selectMaterial.run();
        Button save = new Button(LocalizationCatalog.text("ui.hub_stock.save"));
        save.setId("hub-stock-save");
        save.setOnAction(event -> {
            try {
                var command = new SetHubStockTargetCommand(empireId, hub.id(), material.getValue(),
                        Double.parseDouble(threshold.getText().trim()), Double.parseDouble(target.getText().trim()));
                if (!command.validate(state)) {
                    feedback.setText(LocalizationCatalog.text("ui.hub_stock.invalid_target"));
                    return;
                }
                controller.stageCommand(command);
                save.setDisable(true);
                feedback.setText(LocalizationCatalog.format("ui.hub_stock.queued_at",
                        CorporateDisplayNames.headquarters(state, hub.entityId())));
            } catch (NumberFormatException exception) {
                feedback.setText(LocalizationCatalog.text("ui.hub_stock.number_required"));
            }
        });
        Label help = new Label(LocalizationCatalog.text("ui.hub_stock.help"));
        help.setWrapText(true);
        help.setStyle("-fx-text-fill: lightgray;");
        Label reorderLabel = new Label(LocalizationCatalog.text("ui.hub_stock.reorder_label"));
        Label targetLabel = new Label(LocalizationCatalog.text("ui.hub_stock.target_label"));
        reorderLabel.setStyle("-fx-text-fill: lightgray;");
        targetLabel.setStyle("-fx-text-fill: lightgray;");
        box.getChildren().addAll(help, new HBox(6, material, status),
                new HBox(6, reorderLabel, threshold, targetLabel, target, save));
        box.getChildren().add(HubFuelStockSuggestionCard.create(state, hub, empireId, controller, feedback));
        return box;
    }

    private static String format(double value) {
        return String.format(java.util.Locale.getDefault(), "%.2f", value);
    }
}
