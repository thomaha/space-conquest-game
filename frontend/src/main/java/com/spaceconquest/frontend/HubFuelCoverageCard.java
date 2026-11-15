package com.spaceconquest.frontend;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.logistics.HubFuelCoverage;
import com.spaceconquest.engine.logistics.HubFuelStockSuggestions;
import javafx.application.Platform;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** Read-only coverage from the injected snapshot; background responses are tied to the selected fuel. */
final class HubFuelCoverageCard {
    private HubFuelCoverageCard() {}

    static VBox create(GameState state, CommercialHub hub, String selectedId, Consumer<String> selected) {
        return create(state, hub, selectedId, selected, FrontendWorkPool.executor());
    }

    static VBox create(GameState state, CommercialHub hub, String selectedId, Consumer<String> selected, Executor executor) {
        var box = new VBox(6);
        box.setId("hub-fuel-coverage");
        if (state == null) return box;
        var fuel = new ComboBox<HubFuelStockSuggestions.Fuel>();
        fuel.setId("hub-fuel-coverage-mixture");
        fuel.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(HubFuelStockSuggestions.Fuel value) { return value == null ? "" : fuelLabel(value); }
            @Override public HubFuelStockSuggestions.Fuel fromString(String value) { return null; }
        });
        fuel.getItems().addAll(HubFuelStockSuggestions.fuels().stream().filter(item -> item.fractions().keySet().stream()
                .anyMatch(id -> hub.activeOrders().containsKey(id) || hub.stockTargets().containsKey(id))).toList());
        if (fuel.getItems().isEmpty()) return box;
        var details = label("ui.hub_fuel_coverage.checking");
        details.setId("hub-fuel-coverage-details");
        var warnings = label("");
        warnings.setId("hub-fuel-coverage-warnings");
        warnings.setStyle("-fx-text-fill: salmon;");
        long[] version = {0};
        Runnable refresh = () -> {
            long request = ++version[0];
            var chosen = fuel.getValue();
            selected.accept(chosen.id());
            details.setText(LocalizationCatalog.text("ui.hub_fuel_coverage.checking"));
            warnings.setText("");
            FrontendWorkPool.supplyAsync(() -> HubFuelCoverage.inspect(state, hub, chosen), executor).whenComplete((coverage, failure) ->
                    Platform.runLater(() -> {
                        if (request != version[0]) return;
                        details.setText(failure == null ? describe(coverage)
                                : LocalizationCatalog.text("ui.hub_fuel_coverage.unavailable"));
                        warnings.setText(failure == null ? warningText(coverage) : "");
                    }));
        };
        fuel.setValue(fuel.getItems().stream().filter(item -> item.id().equals(selectedId)).findFirst()
                .orElseGet(() -> fuel.getItems().stream().max(java.util.Comparator.comparingLong(item ->
                        item.fractions().keySet().stream().filter(hub.stockTargets()::containsKey).count())).orElseThrow()));
        fuel.valueProperty().addListener((observable, oldValue, newValue) -> refresh.run());
        box.getChildren().addAll(label("ui.hub_fuel_coverage.heading"), fuel, details, warnings,
                label("ui.hub_fuel_coverage.note"));
        refresh.run();
        return box;
    }

    static String describe(HubFuelCoverage.Coverage coverage) {
        var text = new StringBuilder(LocalizationCatalog.format("ui.hub_fuel_coverage.usable",
                format(coverage.usableKg()), format(coverage.positionUsableKg()),
                materialNames(coverage.limitingIngredients())));
        for (var item : coverage.ingredients()) {
            String material = MaterialDisplayNames.name(item.materialId());
            text.append("\n").append(LocalizationCatalog.format("ui.hub_fuel_coverage.ingredient_stock", material,
                    format(item.onHandKg()), format(item.inboundKg())));
            text.append("\n").append(item.configured()
                    ? LocalizationCatalog.format("ui.hub_fuel_coverage.configured_target", format(item.reorderKg()),
                    format(item.targetKg()), requestStatus(item))
                    : LocalizationCatalog.format("ui.hub_fuel_coverage.automatic_target", format(item.targetKg())));
            text.append("\n").append(LocalizationCatalog.format("ui.hub_fuel_coverage.request_and_source",
                    format(item.requestedKg()), format(item.sourceStockKg())));
            var history = item.history();
            text.append("\n").append(history.observedDays() == 0
                    ? LocalizationCatalog.text("ui.hub_fuel_coverage.no_history")
                    : LocalizationCatalog.format("ui.hub_fuel_coverage.history", format(history.dailyWithdrawalKg()),
                    format(history.dailyDeliveryKg()), history.observedDays(), history.stockoutDays()));
        }
        var routes = coverage.suppliers();
        text.append("\n").append(LocalizationCatalog.text("ui.hub_fuel_coverage.history_period"));
        text.append("\n").append(LocalizationCatalog.format("ui.hub_fuel_coverage.routes", routes.directedRoutes(),
                routes.roamingRoutes(), routes.unavailableRoutes()));
        return text.toString();
    }

    private static String warningText(HubFuelCoverage.Coverage coverage) {
        return coverage.warningDetails().stream().map(warning -> switch (warning.code()) {
            case NO_USABLE_FUEL -> LocalizationCatalog.format("ui.hub_fuel_coverage.warning.no_fuel",
                    materialNames(warning.materialIds()));
            case OBSERVED_STOCKOUT -> LocalizationCatalog.format("ui.hub_fuel_coverage.warning.stockout",
                    MaterialDisplayNames.name(warning.materialIds().getFirst()), warning.stockoutDays());
            case BELOW_REORDER_THRESHOLD -> LocalizationCatalog.format("ui.hub_fuel_coverage.warning.below_reorder",
                    MaterialDisplayNames.name(warning.materialIds().getFirst()));
            case NO_ACCESSIBLE_SOURCE_STOCK -> LocalizationCatalog.format("ui.hub_fuel_coverage.warning.no_source_stock",
                    MaterialDisplayNames.name(warning.materialIds().getFirst()));
            case NO_DIRECTED_ROUTE -> LocalizationCatalog.text("ui.hub_fuel_coverage.warning.no_route");
            case ROAMING_ONLY -> LocalizationCatalog.text("ui.hub_fuel_coverage.warning.roaming_only");
            case UNAVAILABLE_ROUTES -> LocalizationCatalog.text("ui.hub_fuel_coverage.warning.unavailable_routes");
        }).collect(java.util.stream.Collectors.joining("\n"));
    }

    private static String requestStatus(HubFuelCoverage.Ingredient item) {
        if (item.requestedKg() > 1e-6) return LocalizationCatalog.text("ui.hub_fuel_coverage.replenishment_needed");
        if (item.refillRequested() && item.onHandKg() < item.targetKg())
            return LocalizationCatalog.text("ui.hub_fuel_coverage.awaiting_inbound");
        return LocalizationCatalog.text("ui.hub_fuel_coverage.no_request");
    }

    private static String fuelLabel(HubFuelStockSuggestions.Fuel fuel) {
        return materialNames(fuel.fractions().keySet().stream().sorted().toList());
    }

    private static String materialNames(java.util.List<String> ids) {
        return ids.stream().map(MaterialDisplayNames::name)
                .collect(java.util.stream.Collectors.joining(LocalizationCatalog.text("ui.hub_fuel_coverage.list_separator")));
    }

    private static String format(double value) { return String.format(Locale.getDefault(), "%,.3f", value); }

    private static Label label(String text) {
        var label = new Label(text);
        label.setWrapText(true);
        label.setStyle("-fx-text-fill: lightcyan;");
        return label;
    }
}
