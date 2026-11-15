package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.GameState;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Snapshot-only selectors and guarded background recovery quotes; actions use tracked tick commands. */
final class ShipRetirementCard {
    private record Choice(String id, String label) { @Override public String toString() { return label; } }
    private ShipRetirementCard() {}
    static TitledPane create(GameState state, String owner, Supplier<GameState> current, HumanController controller) {
        var box = new VBox(6); var results = new VBox(5); var ships = new ComboBox<Choice>(); ships.setId("retirement-ship");
        var preview = new Button(LocalizationCatalog.text("ui.ship_retirement.preview")); var start = new Button(LocalizationCatalog.text("ui.ship_retirement.start")); start.setId("retirement-start"); start.setDisable(true);
        if (state != null) state.fleets().stream().filter(fleet -> owner.equals(fleet.ownerEntityId())).forEach(fleet -> fleet.ships().stream()
                .filter(ship -> owner.equals(ship.ownerEntityId()) && ship.currentHullHealth() > 0).forEach(ship -> ships.getItems()
                        .add(new Choice(ship.id(), fleet.name() + " / " + FleetDisplayNames.ship(state, ship.id())))));
        if (state != null) state.independentShips().stream().filter(ship -> owner.equals(ship.ownerEntityId()))
                .filter(ship -> ship.ship().currentHullHealth() > 0)
                .forEach(ship -> ships.getItems().add(new Choice(ship.ship().id(),
                        LocalizationCatalog.format("ui.ship_retirement.independent_ship", FleetDisplayNames.ship(state, ship.ship().id())))));
        if (!ships.getItems().isEmpty()) ships.getSelectionModel().selectFirst(); preview.setDisable(ships.getItems().isEmpty());
        ships.valueProperty().addListener((observable, old, value) -> {
            start.setDisable(true); start.setTooltip(null); results.setUserData(new Object()); results.getChildren().clear();
        });
        preview.setOnAction(event -> {
            if (ships.getValue() == null) return; String id = ships.getValue().id(); start.setDisable(true);
            refresh(results, state, current, () -> FrontendWorkPool.supplyAsync(() -> ShipRetirementQuote.inspect(state, owner, id)),
                    quote -> updateStart(start, quote, state, id, controller));
        });
        start.setOnAction(event -> {
            if (controller == null || current.get() != state || ships.getValue() == null
                    || !CommandLinkStatus.shipCanReceiveOrders(state, ships.getValue().id())) return;
            start.setDisable(true);
            controller.stageTrackedCommand(new QueueShipRetirementCommand(owner, ships.getValue().id())).whenComplete((outcome, failure) -> Platform.runLater(() -> {
                if (current.get() == state) results.getChildren().setAll(line(failure == null && outcome == CommandOutcome.EXECUTED
                        ? LocalizationCatalog.text("ui.ship_retirement.accepted") : LocalizationCatalog.text("ui.ship_retirement.not_accepted"), "retirement-submission"));
            }));
            results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_retirement.queued"), "retirement-submission"));
        });
        box.getChildren().addAll(line(LocalizationCatalog.text("ui.ship_retirement.description"), "retirement-description"),
                new HBox(8, ships, preview, start), results);
        var pane = new TitledPane(LocalizationCatalog.text("ui.ship_retirement.title"), box); pane.setExpanded(false);
        pane.expandedProperty().addListener((observable, old, expanded) -> { if (!expanded) { results.setUserData(new Object()); start.setDisable(true); } }); return pane;
    }

    static void updateStart(Button start, ShipRetirementQuote quote, GameState state, String shipId,
                            HumanController controller) {
        boolean linked = CommandLinkStatus.shipCanReceiveOrders(state, shipId);
        start.setDisable(controller == null || !quote.ready() || !linked);
        String message = linked ? null : CommandLinkStatus.forShip(state, shipId);
        start.setTooltip(message == null ? null : new Tooltip(message));
    }
    static void refresh(VBox results, GameState state, Supplier<GameState> current, Supplier<CompletableFuture<ShipRetirementQuote>> calculation,
                        java.util.function.Consumer<ShipRetirementQuote> rendered) {
        var request = new Object(); results.setUserData(request); results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_retirement.loading"), "retirement-loading"));
        calculation.get().whenComplete((quote, failure) -> Platform.runLater(() -> {
            if (results.getUserData() != request || current.get() != state) return;
            if (failure != null) results.getChildren().setAll(line(LocalizationCatalog.text("ui.ship_retirement.error"), "retirement-error"));
            else { render(results, quote); rendered.accept(quote); }
        }));
    }
    static void render(VBox results, ShipRetirementQuote quote) {
        results.getChildren().setAll(line(LocalizationCatalog.text(quote.ready() ? "ui.ship_retirement.status.feasible" : "ui.ship_retirement.status.preparation"), "retirement-status"));
        if (quote.sale() != null) results.getChildren().addAll(line(LocalizationCatalog.format("ui.ship_retirement.materials", MaterialDisplayNames.quantitiesKg(quote.sale().materialsKg())), "retirement-materials"),
                line(LocalizationCatalog.format("ui.ship_retirement.cost", quote.sale().credits(), quote.sale().tariffCredits(), quote.serviceFeeCredits(), quote.workHours(), quote.estimatedDays()), "retirement-cost"));
        quote.blockers().forEach(reason -> results.getChildren().add(line(ShipYardBlockerDisplay.display(reason), "retirement-blocker")));
        results.getChildren().add(line(LocalizationCatalog.text("ui.ship_retirement.terms"), "retirement-terms"));
    }
    private static Label line(String text, String id) { var value = new Label(text); value.setId(id); value.setWrapText(true); return value; }
}
