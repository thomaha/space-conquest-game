package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.SetHubStockTargetsCommand;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.logistics.HubFuelStockSuggestions;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

/** Editable cosmetic planning inputs; a reviewed mixture is queued as one atomic command. */
final class HubFuelStockSuggestionCard {
    private HubFuelStockSuggestionCard() {}

    static VBox create(GameState state, CommercialHub hub, String empireId, HumanController controller, Label feedback) {
        var box = new VBox(6);
        var fuel = new ComboBox<HubFuelStockSuggestions.Fuel>();
        fuel.setId("hub-fuel-plan-mixture");
        fuel.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(HubFuelStockSuggestions.Fuel item) {
                return item == null ? "" : fuelLabel(item);
            }
            @Override public HubFuelStockSuggestions.Fuel fromString(String value) { return null; }
        });
        var known = state.commercialHubs().stream().flatMap(item -> item.activeOrders().keySet().stream())
                .collect(java.util.stream.Collectors.toSet());
        fuel.getItems().addAll(HubFuelStockSuggestions.fuels().stream()
                .filter(item -> known.containsAll(item.fractions().keySet())).toList());
        if (fuel.getItems().isEmpty()) return box;
        fuel.getSelectionModel().selectFirst();
        TextField departure = input("hub-fuel-plan-departure", "0");
        TextField daily = input("hub-fuel-plan-daily", "0");
        TextField cycle = input("hub-fuel-plan-cycle", "0");
        TextField safety = input("hub-fuel-plan-safety", "2");
        Label details = label("ui.hub_fuel_plan.input_help");
        details.setId("hub-fuel-plan-details");
        Label result = label("ui.hub_fuel_plan.preview_help");
        result.setId("hub-fuel-plan-result");
        Button estimate = new Button(LocalizationCatalog.text("ui.hub_fuel_plan.estimate"));
        estimate.setId("hub-fuel-plan-estimate");
        Button preview = new Button(LocalizationCatalog.text("ui.hub_fuel_plan.preview"));
        preview.setId("hub-fuel-plan-preview");
        Button apply = new Button(LocalizationCatalog.text("ui.hub_fuel_plan.queue"));
        apply.setId("hub-fuel-plan-apply");
        apply.setDisable(true);
        long[] version = {0};
        SetHubStockTargetsCommand[] reviewed = {null};
        Runnable invalidate = () -> {
            version[0]++;
            reviewed[0] = null;
            apply.setDisable(true);
            result.setText(LocalizationCatalog.text("ui.hub_fuel_plan.inputs_changed_preview"));
            if (estimate.isDisabled()) details.setText(LocalizationCatalog.text("ui.hub_fuel_plan.inputs_changed_estimate"));
        };
        for (var field : new TextField[]{departure, daily, cycle, safety})
            field.textProperty().addListener((observable, oldValue, newValue) -> invalidate.run());
        fuel.setOnAction(event -> { invalidate.run(); details.setText(LocalizationCatalog.text("ui.hub_fuel_plan.fuel_changed")); });
        estimate.setOnAction(event -> {
            invalidate.run();
            long request = version[0];
            var selected = fuel.getValue();
            estimate.setDisable(true);
            details.setText(LocalizationCatalog.text("ui.hub_fuel_plan.estimating"));
            FrontendWorkPool.supplyAsync(() -> HubFuelStockSuggestions.estimate(state, hub, selected))
                    .whenComplete((seed, failure) -> Platform.runLater(() -> {
                        estimate.setDisable(false);
                        if (request != version[0]) return;
                        if (failure != null) { details.setText(LocalizationCatalog.text("ui.hub_fuel_plan.estimate_failed")); return; }
                        departure.setText(Double.toString(seed.departureKg()));
                        daily.setText(Double.toString(seed.dailyKg()));
                        cycle.setText(Double.toString(seed.cycleDays()));
                        details.setText(estimateText(seed));
                    }));
        });
        preview.setOnAction(event -> {
            invalidate.run();
            try {
                var inputs = new HubFuelStockSuggestions.Inputs(number(departure), number(daily), number(cycle), number(safety));
                var suggestion = HubFuelStockSuggestions.calculate(fuel.getValue(), inputs);
                var command = new SetHubStockTargetsCommand(empireId, hub.id(), suggestion.targets());
                result.setText(command.validate(state) ? describe(suggestion)
                        : describe(suggestion) + "\n" + LocalizationCatalog.text("ui.hub_fuel_plan.targets_unavailable"));
                if (command.validate(state)) { reviewed[0] = command; apply.setDisable(false); }
            } catch (IllegalArgumentException exception) { result.setText(LocalizationCatalog.text("ui.hub_fuel_plan.invalid_inputs")); }
        });
        apply.setOnAction(event -> {
            if (reviewed[0] == null) return;
            controller.stageCommand(reviewed[0]);
            reviewed[0] = null;
            apply.setDisable(true);
            feedback.setText(LocalizationCatalog.format("ui.hub_fuel_plan.queued_at",
                    CorporateDisplayNames.headquarters(state, hub.entityId())));
        });
        box.getChildren().addAll(label("ui.hub_fuel_plan.heading"), new HBox(6, fuel, estimate), details,
                new HBox(6, label("ui.hub_fuel_plan.departure"), departure,
                        label("ui.hub_fuel_plan.daily_demand"), daily),
                new HBox(6, label("ui.hub_fuel_plan.supplier_cycle"), cycle,
                        label("ui.hub_fuel_plan.safety_days"), safety),
                new HBox(6, preview, apply), result);
        return box;
    }

    private static String describe(HubFuelStockSuggestions.Suggestion suggestion) {
        var ingredients = suggestion.targets().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey())
                .map(item -> LocalizationCatalog.format("ui.hub_fuel_plan.ingredient_target",
                        MaterialDisplayNames.name(item.getKey()), format(item.getValue().reorderThresholdKg()),
                        format(item.getValue().targetStockKg())))
                .collect(java.util.stream.Collectors.joining("\n"));
        return LocalizationCatalog.text("ui.hub_fuel_plan.formula") + "\n" + ingredients + "\n"
                + LocalizationCatalog.text("ui.hub_fuel_plan.planning_caveat");
    }

    private static String estimateText(HubFuelStockSuggestions.Estimate estimate) {
        var text = new StringBuilder(LocalizationCatalog.format("ui.hub_fuel_plan.estimate_overview",
                format(estimate.departureKg()), format(estimate.dailyKg())));
        for (var history : estimate.ingredientHistory()) {
            String line = history.observedDays() == 0
                    ? LocalizationCatalog.format("ui.hub_fuel_plan.no_usage_history", MaterialDisplayNames.name(history.materialId()))
                    : LocalizationCatalog.format("ui.hub_fuel_plan.usage_history", MaterialDisplayNames.name(history.materialId()),
                    format(history.dailyWithdrawalKg()), format(history.dailyDeliveryKg()), history.observedDays());
            if (history.stockoutDays() > 0) line += " " + LocalizationCatalog.format(
                    "ui.hub_fuel_plan.stockout_history", history.stockoutDays());
            text.append("\n").append(line);
        }
        text.append("\n").append(LocalizationCatalog.format("ui.hub_fuel_plan.supplier_estimate",
                estimate.plannedRoutes(), estimate.examinedRoutes()));
        text.append("\n").append(LocalizationCatalog.text("ui.hub_fuel_plan.estimate_caveat"));
        text.append("\n").append(LocalizationCatalog.text(estimate.cycleDays() > 0
                ? "ui.hub_fuel_plan.review_delays" : "ui.hub_fuel_plan.no_cycle_estimate"));
        return text.toString();
    }

    private static String fuelLabel(HubFuelStockSuggestions.Fuel fuel) {
        return fuel.fractions().keySet().stream().sorted().map(MaterialDisplayNames::name)
                .collect(java.util.stream.Collectors.joining(LocalizationCatalog.text("ui.hub_fuel_plan.mixture_separator")));
    }

    private static String format(double value) { return String.format(Locale.getDefault(), "%,.3f", value); }
    private static double number(TextField field) { return Double.parseDouble(field.getText().trim()); }
    private static TextField input(String id, String value) {
        var field = new TextField(value);
        field.setId(id);
        field.setPrefColumnCount(8);
        return field;
    }
    private static Label label(String fieldId) {
        var label = new Label(LocalizationCatalog.text(fieldId));
        label.setWrapText(true);
        label.setStyle("-fx-text-fill: lightgray;");
        return label;
    }
}
