package com.spaceconquest.frontend;

import com.spaceconquest.control.ai.SupplyInvestmentStatus;
import com.spaceconquest.engine.GameState;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Lazy read-only investment inspection; expensive forecasts never run on the JavaFX thread. */
final class SupplyInvestmentStatusCard {
    private SupplyInvestmentStatusCard() {}
    static TitledPane create(GameState state, String owner, Supplier<GameState> current, Set<String> expanded) {
        String key = "supply-investment"; var box = new VBox(6);
        var pane = new TitledPane(LocalizationCatalog.text("ui.supply_investment.title"), box); pane.setId(key); pane.setExpanded(false);
        pane.expandedProperty().addListener((observable, old, open) -> {
            if (!open) { expanded.remove(key); box.setUserData(new Object()); return; }
            expanded.add(key);
            refresh(box, state, current, () -> FrontendWorkPool.supplyAsync(() -> SupplyInvestmentStatus.inspect(state, owner)));
        });
        pane.setExpanded(expanded.contains(key)); return pane;
    }
    static void refresh(VBox box, GameState state, Supplier<GameState> current, Supplier<CompletableFuture<SupplyInvestmentStatus>> calculation) {
        var request = new Object(); box.setUserData(request);
        box.getChildren().setAll(line(LocalizationCatalog.text("ui.supply_investment.checking"), "investment-loading"));
        calculation.get().whenComplete((status, failure) -> Platform.runLater(() -> {
            if (current.get() != state || box.getUserData() != request) return;
            if (failure != null) box.getChildren().setAll(line(LocalizationCatalog.text("ui.supply_investment.unavailable"), "investment-error"));
            else render(box, state, status);
        }));
    }
    static void render(VBox box, SupplyInvestmentStatus status) { render(box, null, status); }
    private static void render(VBox box, GameState state, SupplyInvestmentStatus status) {
        box.getChildren().setAll(line(LocalizationCatalog.text("ui.supply_investment.caption"), "investment-caption"));
        if (status.rows().isEmpty()) box.getChildren().add(line(LocalizationCatalog.text("ui.supply_investment.empty"), "investment-empty"));
        for (var row : status.rows()) box.getChildren().add(line(SupplyInvestmentDisplayText.row(state, row), "investment-row"));
    }
    private static Label line(String text, String id) {
        var label = new Label(text); label.setId(id); label.setWrapText(true); label.setTextFill(javafx.scene.paint.Color.LIGHTCYAN); return label;
    }
}
