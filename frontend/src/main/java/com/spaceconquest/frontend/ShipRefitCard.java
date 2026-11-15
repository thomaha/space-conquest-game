package com.spaceconquest.frontend;

import com.spaceconquest.control.command.ShipRefitQuote;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.ShipModelComparison;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** User-requested background refit estimates with snapshot and request identity guards. */
final class ShipRefitCard {
    private ShipRefitCard() {}
    private record Choice(String id, String label) { @Override public String toString() { return label; } }
    static TitledPane create(GameState state, String owner, Supplier<GameState> current) {
        return create(state, owner, current, null);
    }
    static TitledPane create(GameState state, String owner, Supplier<GameState> current, com.spaceconquest.control.HumanController controller) {
        var box = new VBox(6); var results = new VBox(5); var ship = new ComboBox<Choice>(); var target = new ComboBox<Choice>();
        var start = new Button(LocalizationCatalog.text("ui.ship_refit.start")); start.setId("refit-start"); start.setDisable(true);
        ship.setId("refit-ship"); target.setId("refit-model");
        if (state != null) {
            state.fleets().stream().filter(fleet -> owner.equals(fleet.ownerEntityId())).forEach(fleet -> fleet.ships().stream()
                    .filter(item -> owner.equals(item.ownerEntityId()) && item.currentHullHealth() > 0).forEach(item -> ship.getItems()
                            .add(new Choice(item.id(), fleet.name() + " / " + FleetDisplayNames.ship(state, item.id())))));
            state.independentShips().stream().filter(item -> owner.equals(item.ownerEntityId())
                    && item.ship().currentHullHealth() > 0).forEach(item -> ship.getItems()
                    .add(new Choice(item.id(), LocalizationCatalog.format("ui.ship_refit.independent_ship",
                            FleetDisplayNames.ship(state, item.ship().id())))));
            state.shipDesigns().stream().filter(model -> owner.equals(model.ownerEntityId())
                            && !model.isProprietaryCorporateDesign() && !model.isRealizedEquipmentSnapshot())
                    .sorted(Comparator.comparing(model -> model.name())).forEach(model -> target.getItems().add(new Choice(model.id(), model.name())));
        }
        var preview = new Button(LocalizationCatalog.text("ui.ship_refit.preview")); preview.setDisable(ship.getItems().isEmpty() || target.getItems().isEmpty());
        if (!ship.getItems().isEmpty()) ship.getSelectionModel().selectFirst();
        if (!target.getItems().isEmpty()) target.getSelectionModel().selectFirst();
        preview.setOnAction(event -> {
            if (ship.getValue() == null || target.getValue() == null) return;
            String shipId = ship.getValue().id(), targetId = target.getValue().id();
            start.setDisable(true);
            refresh(results, state, current, () -> FrontendWorkPool.supplyAsync(() -> ShipRefitQuote.inspect(state, owner, shipId, targetId)),
                    quote -> updateStart(start, quote, state, shipId, controller));
        });
        start.setOnAction(event -> {
            if (controller == null || current.get() != state || ship.getValue() == null || target.getValue() == null
                    || !CommandLinkStatus.shipCanReceiveOrders(state, ship.getValue().id())) return;
            start.setDisable(true);
            controller.stageTrackedCommand(new com.spaceconquest.control.command.QueueShipRefitCommand(owner, ship.getValue().id(), target.getValue().id()))
                    .whenComplete((outcome, failure) -> Platform.runLater(() -> {
                        if (current.get() != state) return;
                        results.getChildren().setAll(line(LocalizationCatalog.text(failure != null ? "ui.ship_refit.submit_failed"
                                : outcome == com.spaceconquest.control.command.CommandOutcome.EXECUTED ? "ui.ship_refit.accepted"
                                : "ui.ship_refit.not_accepted"), "refit-submission"));
                    }));
            results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.queued"), "refit-submission"));
        });
        ship.valueProperty().addListener((observable, old, selected) -> { start.setDisable(true); start.setTooltip(null); });
        target.valueProperty().addListener((observable, old, selected) -> { start.setDisable(true); start.setTooltip(null); });
        ship.valueProperty().addListener((observable, old, selected) -> clear(results)); target.valueProperty().addListener((observable, old, selected) -> clear(results));
        box.getChildren().addAll(line(LocalizationCatalog.text("ui.ship_refit.description"), "refit-description"),
                new HBox(8, new Label(LocalizationCatalog.text("ui.ship_refit.ship")), ship),
                new HBox(8, new Label(LocalizationCatalog.text("ui.ship_refit.target_model")), target, new HBox(8, preview, start)), results);
        if (state != null) state.shipConstructionOrders().stream().filter(order -> owner.equals(order.ownerEntityId()) && (order.refit() != null || order.retirement() != null))
                .forEach(order -> workRow(box, state, current, controller, owner, order));
        box.getChildren().add(ShipRetirementCard.create(state, owner, current, controller));
        var pane = new TitledPane(LocalizationCatalog.text("ui.ship_refit.title"), box); pane.setExpanded(false);
        pane.expandedProperty().addListener((observable, old, expanded) -> { if (!expanded) { results.setUserData(new Object()); start.setDisable(true); } });
        return pane;
    }

    static void updateStart(Button start, ShipRefitQuote quote, GameState state, String shipId,
                            com.spaceconquest.control.HumanController controller) {
        boolean linked = CommandLinkStatus.shipCanReceiveOrders(state, shipId);
        start.setDisable(controller == null || !quote.ready() || !linked);
        String message = linked ? null : CommandLinkStatus.forShip(state, shipId);
        start.setTooltip(message == null ? null : new Tooltip(message));
    }
    private static void workRow(VBox box, GameState state, Supplier<GameState> current, com.spaceconquest.control.HumanController controller,
                                String owner, com.spaceconquest.engine.ship.ShipConstructionOrder order) {
        boolean refit = order.refit() != null; var cancel = new Button(LocalizationCatalog.text("ui.ship_refit.cancel_work")); cancel.setId("yard-work-cancel"); cancel.setDisable(controller == null);
        var status = line(LocalizationCatalog.format("ui.ship_refit.progress",
                FleetDisplayNames.ship(state, refit ? order.refit().shipId() : order.retirement().shipId()),
                LocalizationCatalog.text("ui.ship_refit.work_type." + (refit ? "refit" : "retirement")),
                Math.min(100, order.accumulatedWorkHours() * 100 / Math.max(1, order.requiredWorkHours()))), refit ? "refit-progress" : "retirement-progress");
        var details = line(LocalizationCatalog.format("ui.ship_refit.work_spent", MaterialDisplayNames.quantitiesKg(order.consumedMaterialsKg()),
                order.yardContract() == null ? 0 : order.yardContract().paidFeesCredits()), "yard-work-spent");
        cancel.setOnAction(event -> {
            if (controller == null || current.get() != state) return; cancel.setDisable(true);
            controller.stageTrackedCommand(new com.spaceconquest.control.command.CancelShipYardWorkCommand(owner, order.id()))
                    .whenComplete((outcome, failure) -> Platform.runLater(() -> { if (current.get() == state) status.setText(failure == null
                            && outcome == com.spaceconquest.control.command.CommandOutcome.EXECUTED ? LocalizationCatalog.text("ui.ship_refit.cancelled") : LocalizationCatalog.text("ui.ship_refit.cancel_failed")); }));
        });
        box.getChildren().addAll(new HBox(8, status, cancel), details);
    }
    private static void clear(VBox box) { box.setUserData(new Object()); box.getChildren().clear(); }
    static void refresh(VBox box, GameState state, Supplier<GameState> current, Supplier<CompletableFuture<ShipRefitQuote>> calculation) {
        refresh(box, state, current, calculation, quote -> {});
    }
    private static void refresh(VBox box, GameState state, Supplier<GameState> current, Supplier<CompletableFuture<ShipRefitQuote>> calculation,
                                java.util.function.Consumer<ShipRefitQuote> rendered) {
        var request = new Object(); box.setUserData(request); box.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.loading"), "refit-loading"));
        calculation.get().whenComplete((quote, failure) -> Platform.runLater(() -> {
            if (box.getUserData() != request || current.get() != state) return;
            if (failure != null) box.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_refit.error"), "refit-error"));
            else { render(box, quote); rendered.accept(quote); }
        }));
    }
    static void render(VBox box, ShipRefitQuote quote) {
        String status = quote.comparison() != null && quote.comparison().noChange() ? LocalizationCatalog.text("ui.ship_refit.status.no_change")
                : quote.ready() ? LocalizationCatalog.text("ui.ship_refit.status.feasible") : LocalizationCatalog.text("ui.ship_refit.status.preparation");
        box.getChildren().setAll(line(status, "refit-status"));
        if (quote.comparison() != null) {
            var changes = quote.comparison(); var counts = new EnumMap<ShipModelComparison.Kind, Long>(ShipModelComparison.Kind.class);
            changes.components().forEach(change -> counts.merge(change.kind(), 1L, Long::sum));
            box.getChildren().add(line(LocalizationCatalog.format("ui.ship_refit.components", counts.getOrDefault(ShipModelComparison.Kind.RETAINED, 0L), counts.getOrDefault(ShipModelComparison.Kind.REPLACED, 0L),
                    counts.getOrDefault(ShipModelComparison.Kind.ADDED, 0L), counts.getOrDefault(ShipModelComparison.Kind.REMOVED, 0L)), "refit-components"));
            box.getChildren().add(line(LocalizationCatalog.format("ui.ship_refit.work_hours",
                    changes.equipment().workHours(), changes.installation().workHours(), changes.structure().workHours(),
                    changes.armor().workHours(), changes.returnProtection().workHours()), "refit-work"));
            box.getChildren().add(line(LocalizationCatalog.format("ui.ship_refit.materials", MaterialDisplayNames.quantitiesKg(changes.total().materialsKg())), "refit-materials"));
            for (var change : changes.components()) {
                var item = change.target() == null ? change.source() : change.target();
                String hardwareName = item.applicationId().isBlank() ? ShipModuleDisplayNames.name(item.hardware())
                        : TechnologyDisplayNames.application(item.applicationId());
                box.getChildren().add(line(LocalizationCatalog.format("ui.ship_refit.change",
                        LocalizationCatalog.text("ui.ship_refit.change_kind." + change.kind().name().toLowerCase(Locale.ROOT)), hardwareName), "refit-change"));
            }
        }
        box.getChildren().add(line(quote.estimatedCostCredits() == null ? LocalizationCatalog.text("ui.ship_refit.cost_unfunded")
                : LocalizationCatalog.format("ui.ship_refit.cost", quote.materialCostCredits(), quote.serviceFeeCredits(), quote.estimatedYardOperatingCredits(), quote.estimatedCostCredits()), "refit-cost"));
        if (Double.isFinite(quote.workDays())) box.getChildren().add(line(LocalizationCatalog.format("ui.ship_refit.duration", quote.workDays(), quote.queuedDays()), "refit-duration"));
        quote.blockers().forEach(reason -> box.getChildren().add(line(ShipYardBlockerDisplay.display(reason), "refit-blocker")));
        box.getChildren().add(line(LocalizationCatalog.text("ui.ship_refit.retention"), "refit-retention"));
    }
    private static Label line(String text, String id) { var label = new Label(text); label.setId(id); label.setWrapText(true); return label; }
}
