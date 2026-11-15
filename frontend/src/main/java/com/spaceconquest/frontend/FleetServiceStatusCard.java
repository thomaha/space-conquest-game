package com.spaceconquest.frontend;

import com.spaceconquest.control.command.FleetServiceStatus;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Lazy background service diagnostics and committed history, guarded by snapshot identity. */
final class FleetServiceStatusCard {
    private FleetServiceStatusCard() {}
    static TitledPane create(GameState state, Fleet fleet, String owner, Supplier<GameState> current, Set<String> expanded) {
        String key = "service-" + fleet.id();
        var box = new VBox(5); var pane = new TitledPane(LocalizationCatalog.text("ui.fleets.service.title"), box);
        pane.setId(key); pane.setExpanded(false);
        pane.expandedProperty().addListener((observable, old, open) -> {
            if (!open) { expanded.remove(key); box.setUserData(new Object()); return; }
            expanded.add(key);
            refresh(box, state, current, () -> FrontendWorkPool.supplyAsync(() -> FleetServiceStatus.inspect(state, fleet, owner)));
        });
        pane.setExpanded(expanded.contains(key));
        return pane;
    }
    static void refresh(VBox box, GameState state, Supplier<GameState> current, Supplier<CompletableFuture<FleetServiceStatus>> calculation) {
        var request = new Object(); box.setUserData(request); box.getChildren().setAll(line(
                LocalizationCatalog.text("ui.fleets.service.loading"), "service-loading"));
        calculation.get().whenComplete((status, failure) -> Platform.runLater(() -> {
            if (current.get() != state || box.getUserData() != request) return;
            if (failure != null) box.getChildren().setAll(line(LocalizationCatalog.text("ui.fleets.service.error"), "service-error"));
            else render(box, status, state);
        }));
    }
    static void render(VBox box, FleetServiceStatus status) {
        render(box, status, null);
    }
    private static void render(VBox box, FleetServiceStatus status, GameState state) {
        box.getChildren().setAll(line(FleetServiceText.phase(status.phase()), "service-phase"),
                line(LocalizationCatalog.format("ui.fleets.service.mission_label", FleetServiceText.mission(state, status.mission())), "service-mission"),
                line(LocalizationCatalog.format("ui.fleets.service.destination_label", FleetServiceText.destination(state, status.destination())), "service-destination"));
        box.getChildren().add(line(LocalizationCatalog.text("ui.fleets.service.requirements"), "service-requirements"));
        status.blockers().forEach(reason -> box.getChildren().add(line(FleetServiceText.blocker(state, reason), "service-blocker")));
        if (status.blockers().isEmpty()) box.getChildren().add(line(LocalizationCatalog.text("ui.fleets.service.ready"), "service-ready"));
        box.getChildren().add(line(LocalizationCatalog.text("ui.fleets.service.history"), "service-history"));
        if (status.history().isEmpty()) box.getChildren().add(line(LocalizationCatalog.text("ui.fleets.service.history_empty"), "service-history-empty"));
        for (int index = status.history().size() - 1; index >= 0; index--) {
            var event = status.history().get(index);
            String kind = LocalizationCatalog.textOr("ui.fleets.service.event_kind."
                    + event.kind().name().toLowerCase(Locale.ROOT), LocalizationCatalog.text("ui.fleets.service.unknown_event"));
            String resources = event.resourcesKg().isEmpty() ? "" : LocalizationCatalog.format("ui.fleets.service.event_resources", MaterialDisplayNames.quantitiesKg(event.resourcesKg()));
            String grid = event.gridInputKwh() <= 0 ? "" : LocalizationCatalog.format("ui.fleets.service.event_grid", event.gridInputKwh());
            String credits = event.netCreditsSpent() <= 0 ? "" : LocalizationCatalog.format("ui.fleets.service.event_credits", event.netCreditsSpent());
            box.getChildren().add(line(LocalizationCatalog.format("ui.fleets.service.event", event.turn(), kind,
                    FleetServiceText.detail(state, event.detail()), resources, grid, credits), "service-event"));
        }
    }
    private static Label line(String text, String id) { var label = new Label(text); label.setId(id); label.setWrapText(true); return label; }
}
