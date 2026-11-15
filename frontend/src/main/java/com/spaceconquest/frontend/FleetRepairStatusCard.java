package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Read-only repair explanations from an immutable snapshot, evaluated away from the FX thread. */
final class FleetRepairStatusCard {
    private FleetRepairStatusCard() {}
    static TitledPane create(GameState state, Fleet fleet, Supplier<GameState> currentSnapshot, Set<String> expandedFleets) {
        var box = new VBox(4); var pane = new TitledPane(LocalizationCatalog.text("ui.fleet_repair.title"), box);
        pane.setId("repair-status-" + fleet.id()); pane.setExpanded(false);
        pane.expandedProperty().addListener((observable, old, expanded) -> {
            if (expanded) {
                expandedFleets.add(fleet.id());
                refresh(box, state, currentSnapshot,
                        () -> FrontendWorkPool.supplyAsync(() -> FleetRepairStatus.inspect(state, fleet)));
            } else expandedFleets.remove(fleet.id());
        });
        pane.setDisable(state == null);
        if (state != null) pane.setExpanded(expandedFleets.contains(fleet.id()));
        return pane;
    }

    static void refresh(VBox box, GameState state, Supplier<GameState> currentSnapshot,
                        Supplier<CompletableFuture<FleetRepairStatus>> calculation) {
        var request = new Object(); box.setUserData(request);
        box.getChildren().setAll(line(LocalizationCatalog.text("ui.fleet_repair.loading"), "repair-loading"));
        calculation.get().whenComplete((status, failure) -> Platform.runLater(() -> {
            if (box.getUserData() != request || currentSnapshot.get() != state) return;
            if (failure != null) box.getChildren().setAll(line(LocalizationCatalog.text("ui.fleet_repair.error"), "repair-error"));
            else render(box, status, state);
        }));
    }

    static void render(VBox box, FleetRepairStatus status) {
        render(box, status, null);
    }

    private static void render(VBox box, FleetRepairStatus status, GameState state) {
        box.getChildren().clear();
        var priority = status.priority();
        String combat = priority.threat() == FleetThreatAssessment.Action.NO_CONTACT ? LocalizationCatalog.text("ui.fleet_repair.combat.quiet")
                : priority.withdrawing() || priority.threat() == FleetThreatAssessment.Action.ESCAPE
                ? LocalizationCatalog.text("ui.fleet_repair.combat.shields_first") : LocalizationCatalog.text("ui.fleet_repair.combat.weapons_first");
        box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.priority",
                LocalizationCatalog.text(priority.missingCoverage() ? "ui.fleet_repair.coverage.missing" : "ui.fleet_repair.coverage.shared"), combat), "repair-priority"));
        double ready = status.providers().stream().mapToDouble(FleetRepairStatus.Provider::availablePoints).sum();
        box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.capacity", ready, status.fundedOnboardPoints()), "repair-capacity"));
        if (status.providers().isEmpty()) box.getChildren().add(line(LocalizationCatalog.text("ui.fleet_repair.no_workshop"), "repair-no-workshop"));
        for (var provider : status.providers()) {
            String providerName = FleetDisplayNames.ship(state, provider.shipId());
            box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.provider", providerName, provider.installedPoints(), provider.availablePoints()), "repair-provider-" + provider.shipId()));
            if (!provider.blockers().isEmpty()) box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.blocked",
                    String.join(LocalizationCatalog.text("ui.fleet_repair.blocker_separator"), provider.blockers().stream().map(FleetRepairText::blocker).toList())), "repair-blocker-" + provider.shipId()));
            if (!provider.firstRecipient().isEmpty()) box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.first_priority", recipientName(state, status, provider.firstRecipient())), "repair-first-" + provider.shipId()));
            if (!provider.firstRecipeShortages().isEmpty()) box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.recipe_shortage",
                    materials(provider.firstRecipeShortages())), "repair-materials-" + provider.shipId()));
        }
        for (var ship : status.ships()) {
            String shipName = FleetDisplayNames.ship(state, ship.id());
            if (!ship.alive()) { box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.ship_destroyed", shipName), "repair-ship-" + ship.id())); continue; }
            if (!ship.knownDesign()) { box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.ship_unknown_design", shipName), "repair-ship-" + ship.id())); continue; }
            var damage = new ArrayList<String>();
            for (var mount : ship.mounts()) damage.add(LocalizationCatalog.format("ui.fleet_repair.mount_damage",
                    mountName(mount), mount.index() + 1, mount.damagePoints()));
            if (ship.hullPoints() > 0) damage.add(LocalizationCatalog.format("ui.fleet_repair.hull_damage", ship.hullPoints()));
            box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.ship_damage", shipName,
                    damage.isEmpty() ? LocalizationCatalog.text("ui.fleet_repair.no_damage")
                            : String.join(LocalizationCatalog.text("ui.fleet_repair.damage_separator"), damage)), "repair-ship-" + ship.id()));
        }
        if (status.base() != null) {
            var base = status.base();
            box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.base_capacity", base.name(), base.sharedPoints()), "repair-base"));
            if (!base.firstRecipient().isEmpty()) box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.base_quote",
                    FleetDisplayNames.ship(state, base.firstRecipient()), jobName(status, base.firstRecipient()), base.quotedPoints(), base.quotedCredits()), "repair-base-quote"));
            if (!base.blockers().isEmpty()) box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.base_limits",
                    String.join(LocalizationCatalog.text("ui.fleet_repair.blocker_separator"), base.blockers().stream().map(FleetRepairText::blocker).toList())), "repair-base-blocker"));
            if (!base.shortages().isEmpty()) box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.base_shortage", materials(base.shortages())), "repair-base-materials"));
            box.getChildren().add(line(LocalizationCatalog.text("ui.fleet_repair.base_note"), "repair-base-note"));
        } else box.getChildren().add(line(LocalizationCatalog.text("ui.fleet_repair.base_unavailable"), "repair-base"));
        String mission = FleetRepairText.mission(state, status.savedMission());
        if (!mission.isEmpty()) box.getChildren().add(line(LocalizationCatalog.format("ui.fleet_repair.saved_mission", mission), "repair-mission"));
        box.getChildren().add(line(LocalizationCatalog.text("ui.fleet_repair.note"), "repair-note"));
    }

    private static String materials(Map<String, Double> materials) {
        return MaterialDisplayNames.quantitiesKg(materials);
    }
    private static String recipientName(GameState state, FleetRepairStatus status, String recipient) {
        String[] parts = recipient.split(" / ", 2);
        String ship = FleetDisplayNames.ship(state, parts[0]);
        return parts.length == 1 ? ship : LocalizationCatalog.format("ui.fleet_repair.recipient_job", ship, jobName(status, parts[0]));
    }
    private static String jobName(FleetRepairStatus status, String shipId) {
        return status.ships().stream().filter(ship -> ship.id().equals(shipId)).findFirst()
                .flatMap(ship -> ship.mounts().stream().findFirst())
                .map(mount -> mount.moduleId().isBlank() ? mount.fallbackName() : ShipModuleDisplayNames.name(mount.moduleId()))
                .orElse(LocalizationCatalog.text("ui.fleet_repair.hull"));
    }
    private static String mountName(FleetRepairStatus.Mount mount) {
        return mount.moduleId().isBlank() ? mount.fallbackName() : ShipModuleDisplayNames.name(mount.moduleId());
    }
    private static Label line(String text, String id) {
        var label = new Label(text); label.setId(id); label.setWrapText(true); label.setTextFill(Color.LIGHTCYAN); return label;
    }
}
