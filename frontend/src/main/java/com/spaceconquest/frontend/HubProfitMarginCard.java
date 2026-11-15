package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.SetMarketHubProfitMarginCommand;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.MarketHubOwner;
import com.spaceconquest.engine.market.MarketStockpilePolicy;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.Locale;

/** Owner-controlled profit retained in a hub's working account. */
final class HubProfitMarginCard {
    private HubProfitMarginCard() {}

    static VBox create(GameState state, CommercialHub hub, String empireId,
                       HumanController controller, Label feedback) {
        VBox box = new VBox(5);
        var owner = MarketHubOwner.resolve(state, hub).orElse(null);
        if (controller == null || owner == null || !empireId.equals(owner.empireId())) return box;
        double min = MarketStockpilePolicy.minimumTransactionProfitMarginRate() * 100;
        double max = MarketStockpilePolicy.maximumTransactionProfitMarginRate() * 100;
        Slider slider = new Slider(min, max, hub.transactionProfitMarginRate() * 100);
        slider.setMaxWidth(Double.MAX_VALUE);
        slider.setId("hub-profit-margin-slider");
        slider.setMajorTickUnit(25);
        slider.setMinorTickCount(4);
        slider.setBlockIncrement(1);
        slider.setSnapToTicks(true);
        slider.setShowTickMarks(true);
        slider.setShowTickLabels(true);
        Label value = new Label();
        value.setId("hub-profit-margin-value");
        value.setText(marginText(slider.getValue()));
        slider.valueProperty().addListener((observable, previous, current) -> value.setText(marginText(current.doubleValue())));
        Button apply = new Button(LocalizationCatalog.text("ui.commercial_hubs.margin.apply"));
        apply.setId("hub-profit-margin-apply");
        apply.setOnAction(event -> {
            var command = new SetMarketHubProfitMarginCommand(empireId, hub.id(), slider.getValue() / 100);
            if (!command.validate(state)) {
                feedback.setText(LocalizationCatalog.text("ui.commercial_hubs.margin.unavailable"));
                return;
            }
            controller.stageCommand(command);
            feedback.setText(LocalizationCatalog.text("ui.commercial_hubs.margin.queued"));
        });
        Label explanation = new Label(LocalizationCatalog.text("ui.commercial_hubs.margin.help"));
        explanation.setWrapText(true);
        HBox sliderRow = new HBox(8, slider, value);
        HBox.setHgrow(slider, Priority.ALWAYS);
        box.getChildren().addAll(new Label(LocalizationCatalog.text("ui.commercial_hubs.margin.label")),
                explanation, sliderRow, apply);
        return box;
    }

    private static String marginText(double percent) {
        return String.format(Locale.getDefault(), "%+.1f%%", percent);
    }
}
