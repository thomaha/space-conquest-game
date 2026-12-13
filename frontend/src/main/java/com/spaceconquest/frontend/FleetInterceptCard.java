package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;

/** Snapshot contact choices; authoritative validation and physical planning happen on the tick. */
final class FleetInterceptCard {
    private FleetInterceptCard() {}
    private record Target(String id, String name) {
        @Override public String toString() { return name; }
    }
    static HBox create(GameState state, Fleet fleet, String owner, HumanController controller, Label feedback) {
        boolean militaryDesign = state != null && !fleet.ships().isEmpty() && fleet.ships().stream().allMatch(ship ->
                state.shipDesigns().stream().anyMatch(design -> ship.designId().equals(design.id())
                        && owner.equals(design.ownerEntityId())
                        && design.designation() == com.spaceconquest.engine.ship.ShipDesignDesignation.MILITARY));
        if (!militaryDesign && fleet.interceptOrder() == null) {
            var hidden = new HBox();
            hidden.setVisible(false);
            hidden.setManaged(false);
            return hidden;
        }
        var targets = new ComboBox<Target>();
        if (state != null && owner.equals(fleet.ownerEntityId())) state.fleets().stream()
                .filter(target -> new InterceptFleetCommand(owner, fleet.id(), target.id()).validate(state))
                .forEach(target -> targets.getItems().add(new Target(target.id(), target.name())));
        targets.setPromptText(LocalizationCatalog.text("ui.fleets.intercept.target_prompt"));
        targets.getSelectionModel().selectFirst();
        var intercept = new Button(LocalizationCatalog.text("ui.fleets.intercept.action"));
        intercept.setDisable(controller == null || targets.getItems().isEmpty());
        intercept.setTooltip(new Tooltip(LocalizationCatalog.text("ui.fleets.intercept.tooltip")));
        intercept.setOnAction(event -> {
            if (targets.getValue() == null) return;
            controller.stageCommand(new InterceptFleetCommand(owner, fleet.id(), targets.getValue().id()));
            feedback.setText(LocalizationCatalog.text("ui.fleets.intercept.queued"));
            feedback.setTextFill(Color.LIGHTGREEN);
        });
        var recovery = fleet.interceptOrder() == null ? null : fleet.interceptOrder().protection();
        var repair = recovery != null && recovery.repairIntent() != null;
        var cancel = new Button(LocalizationCatalog.text("ui.fleets.intercept.cancel_action"));
        cancel.setDisable(controller == null || !new CancelInterceptFleetCommand(owner, fleet.id()).validate(state));
        cancel.setOnAction(event -> {
            controller.stageCommand(new CancelInterceptFleetCommand(owner, fleet.id()));
            feedback.setText(LocalizationCatalog.text("ui.fleets.intercept.cancel_queued"));
            feedback.setTextFill(Color.LIGHTGREEN);
        });
        String repairTarget = recovery == null || recovery.serviceTargetId().isBlank() ? ""
                : fleetTargetName(state, recovery.serviceTargetId());
        String statusText = fleet.interceptOrder() == null ? LocalizationCatalog.text("ui.fleets.intercept.none") : !repair
                ? LocalizationCatalog.text("ui.fleets.intercept.active")
                : recovery.stage() == com.spaceconquest.engine.ship.FleetProtectionAssignment.Stage.REPAIRING
                    ? recovery.serviceTargetId().isBlank() ? LocalizationCatalog.text("ui.fleets.intercept.repair_onboard")
                    : LocalizationCatalog.format("ui.fleets.intercept.repair_at", repairTarget)
                    : recovery.stage() == com.spaceconquest.engine.ship.FleetProtectionAssignment.Stage.RESUPPLYING
                        ? LocalizationCatalog.text("ui.fleets.intercept.resupplying")
                        : LocalizationCatalog.text(recovery.weaponService() ? "ui.fleets.intercept.return_weapon_service" : "ui.fleets.intercept.return_repair");
        var status = new Label(statusText);
        return new HBox(8, status, targets, intercept, cancel);
    }

    private static String fleetTargetName(GameState state, String id) {
        if (state == null || id == null) return LocalizationCatalog.text("ui.fleets.unknown_site");
        return state.fleets().stream().filter(target -> target.id().equals(id)).map(Fleet::name).findFirst()
                .orElse(FleetDisplayNames.body(state, id));
    }
}
