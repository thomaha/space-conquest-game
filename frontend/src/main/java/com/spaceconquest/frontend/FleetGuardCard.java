package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;

/** Snapshot-backed controls for an explicit hold order at the fleet's current site. */
final class FleetGuardCard {
    private FleetGuardCard() {}
    private record Target(FleetGuardOrder.TargetType type, String id, String label) {
        @Override public String toString() { return label; }
    }

    static HBox create(GameState state, Fleet fleet, String playerEmpireId, HumanController controller, Label feedback) {
        var targets = new ComboBox<Target>();
        if (state != null && playerEmpireId.equals(fleet.ownerEntityId())) {
            state.orbitalStations().forEach(station -> add(state, fleet, targets,
                    new Target(FleetGuardOrder.TargetType.STATION, station.id(), targetName(state, FleetGuardOrder.TargetType.STATION, station.id()))));
            state.solarSystems().stream().filter(system -> system.id().equals(fleet.currentSystemId())).forEach(system ->
                    system.planets().forEach(planet -> {
                        add(state, fleet, targets, new Target(FleetGuardOrder.TargetType.BODY, planet.id(), targetName(state, FleetGuardOrder.TargetType.BODY, planet.id())));
                        planet.moons().forEach(moon -> add(state, fleet, targets,
                                new Target(FleetGuardOrder.TargetType.BODY, moon.id(), targetName(state, FleetGuardOrder.TargetType.BODY, moon.id()))));
                    }));
            state.fleets().forEach(target -> add(state, fleet, targets,
                    new Target(FleetGuardOrder.TargetType.FLEET, target.id(), target.name())));
        }
        targets.setPromptText(LocalizationCatalog.text("ui.fleets.guard_target_prompt"));
        targets.getSelectionModel().selectFirst();
        var guard = new Button(LocalizationCatalog.text("ui.fleets.guard_action"));
        guard.setDisable(controller == null || targets.getItems().isEmpty());
        guard.setTooltip(new Tooltip(LocalizationCatalog.text("ui.fleets.guard_tooltip")));
        guard.setOnAction(event -> {
            var target = targets.getValue();
            if (target == null) return;
            controller.stageCommand(new GuardObjectCommand(playerEmpireId, fleet.id(), target.type(), target.id()));
            feedback.setText(LocalizationCatalog.format("ui.fleets.guard_queued", target.label()));
            feedback.setTextFill(Color.LIGHTGREEN);
        });
        var cancel = new Button(LocalizationCatalog.text("ui.fleets.guard_cancel_action"));
        cancel.setDisable(controller == null || !new CancelGuardObjectCommand(playerEmpireId, fleet.id()).validate(state));
        cancel.setOnAction(event -> {
            controller.stageCommand(new CancelGuardObjectCommand(playerEmpireId, fleet.id()));
            feedback.setText(LocalizationCatalog.text("ui.fleets.guard_cancel_queued"));
            feedback.setTextFill(Color.LIGHTGREEN);
        });
        var recovery = fleet.interceptOrder() == null ? null : fleet.interceptOrder().protection();
        var saved = recovery == null || recovery.repairIntent() == null ? null : recovery.repairIntent().guard();
        var status = new Label(fleet.guardOrder() != null
                ? LocalizationCatalog.format("ui.fleets.guarding", targetName(state,
                        fleet.guardOrder().targetType(), fleet.guardOrder().targetId()))
                : saved == null ? LocalizationCatalog.text("ui.fleets.holding_orders_none")
                : LocalizationCatalog.format("ui.fleets.guard_paused_for_repair",
                        targetName(state, saved.targetType(), saved.targetId())));
        return new HBox(8, status, targets, guard, cancel);
    }

    static String targetName(GameState state, FleetGuardOrder.TargetType type, String id) {
        if (state == null || type == null || id == null) return LocalizationCatalog.text("ui.fleets.unknown_guard_target");
        return switch (type) {
            case BODY, STATION -> FleetDisplayNames.body(state, id);
            case FLEET -> state.fleets().stream().filter(target -> target.id().equals(id))
                    .map(Fleet::name).findFirst().orElse(LocalizationCatalog.text("ui.fleets.unknown_guard_target"));
        };
    }

    private static void add(GameState state, Fleet fleet, ComboBox<Target> targets, Target target) {
        if (new GuardObjectCommand(fleet.ownerEntityId(), fleet.id(), target.type(), target.id()).validate(state))
            targets.getItems().add(target);
    }
}
