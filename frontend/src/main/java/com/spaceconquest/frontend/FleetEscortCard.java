package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;

/** Escort ships join the selected convoy; authoritative formation changes run on the tick. */
final class FleetEscortCard {
    private FleetEscortCard() {}
    private record Target(String id, String name) { @Override public String toString() { return name; } }

    static HBox create(GameState state, Fleet fleet, String owner, HumanController controller, Label feedback) {
        var targets = new ComboBox<Target>();
        if (state != null && owner.equals(fleet.ownerEntityId())) state.fleets().stream()
                .filter(target -> new EscortFleetCommand(owner, fleet.id(), target.id()).validate(state))
                .forEach(target -> targets.getItems().add(new Target(target.id(), target.name())));
        targets.setPromptText(LocalizationCatalog.text("ui.fleets.escort_target_prompt"));
        targets.getSelectionModel().selectFirst();
        var join = new Button(LocalizationCatalog.text("ui.fleets.escort_action"));
        join.setDisable(controller == null || targets.getItems().isEmpty());
        join.setTooltip(new Tooltip(LocalizationCatalog.text("ui.fleets.escort_tooltip")));
        join.setOnAction(event -> {
            var target = targets.getValue();
            if (target == null) return;
            controller.stageCommand(new EscortFleetCommand(owner, fleet.id(), target.id()));
            feedback.setText(LocalizationCatalog.text("ui.fleets.escort_queued"));
            feedback.setTextFill(Color.LIGHTGREEN);
        });
        var cancel = new Button(LocalizationCatalog.text("ui.fleets.escort_cancel_action"));
        cancel.setDisable(controller == null || !new CancelEscortFleetCommand(owner, fleet.id()).validate(state));
        cancel.setOnAction(event -> {
            controller.stageCommand(new CancelEscortFleetCommand(owner, fleet.id()));
            feedback.setText(LocalizationCatalog.text("ui.fleets.escort_cancel_queued"));
            feedback.setTextFill(Color.LIGHTGREEN);
        });
        var recovery = fleet.interceptOrder() == null ? null : fleet.interceptOrder().protection();
        var saved = recovery == null || recovery.repairIntent() == null ? null : recovery.repairIntent().escort();
        var status = new Label(fleet.escortOrder() != null ? LocalizationCatalog.format("ui.fleets.escorted_by", fleet.escortOrder().escortFleetName())
                : saved == null ? LocalizationCatalog.text("ui.fleets.escort_none")
                : LocalizationCatalog.format("ui.fleets.escort_paused", saved.escortFleetName()));
        return new HBox(8, status, targets, join, cancel);
    }
}
