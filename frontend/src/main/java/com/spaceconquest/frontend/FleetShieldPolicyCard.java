package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.SetFleetShieldPolicyCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.util.StringConverter;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Queued recharge intent with snapshot-backed eligibility, never direct electrical allocation. */
final class FleetShieldPolicyCard {
    private FleetShieldPolicyCard() {}
    static VBox create(GameState state, Fleet fleet, String owner, HumanController controller,
                       Label feedback, Supplier<GameState> currentSnapshot) {
        var modes = new ComboBox<FleetShieldPolicy.Mode>(); modes.getItems().setAll(FleetShieldPolicy.Mode.values());
        modes.setConverter(new StringConverter<>() {
            @Override public String toString(FleetShieldPolicy.Mode mode) {
                return mode == null ? "" : LocalizationCatalog.text("ui.fleet.shield.mode." + mode.name().toLowerCase(java.util.Locale.ROOT));
            }
            @Override public FleetShieldPolicy.Mode fromString(String value) { return null; }
        });
        modes.setId("shield-policy-mode"); modes.setValue(fleet.shieldPolicy());
        var apply = new Button(LocalizationCatalog.text("ui.fleet.shield.apply")); apply.setId("shield-policy-apply");
        apply.setDisable(controller == null || !new SetFleetShieldPolicyCommand(owner, fleet.id(), fleet.shieldPolicy()).validate(state));
        modes.setDisable(apply.isDisabled());
        apply.setOnAction(event -> {
            if (modes.getValue() == null) return;
            controller.stageCommand(new SetFleetShieldPolicyCommand(owner, fleet.id(), modes.getValue()));
            feedback.setText(LocalizationCatalog.text("ui.fleet.shield.queued")); feedback.setTextFill(Color.LIGHTGREEN);
        });
        var reason = new Label(LocalizationCatalog.text("ui.fleet.shield.checking")); reason.setWrapText(true);
        reason.setId("shield-policy-reason"); reason.setTextFill(Color.LIGHTCYAN);
        if (state != null) refresh(reason, state, currentSnapshot, () -> FrontendWorkPool.supplyAsync(() ->
                LocalizationCatalog.format("ui.fleet.shield.reason",
                        LocalizationCatalog.text("ui.fleet.shield.mode." + fleet.shieldPolicy().name().toLowerCase(java.util.Locale.ROOT)),
                        reason(FleetShieldPolicy.decision(state, fleet, FleetShieldPolicy.travelling(fleet)).reason()))));
        var limits = new Label(LocalizationCatalog.text("ui.fleet.shield.limits"));
        limits.setWrapText(true); limits.setTextFill(Color.LIGHTGRAY);
        return new VBox(4, new HBox(8, new Label(LocalizationCatalog.text("ui.fleet.shield.title")), modes, apply), reason, limits);
    }
    static void refresh(Label label, GameState state, Supplier<GameState> currentSnapshot,
                        Supplier<CompletableFuture<String>> calculation) {
        var request = new Object(); label.setUserData(request);
        calculation.get().whenComplete((reason, failure) -> Platform.runLater(() -> {
            if (label.getUserData() != request || currentSnapshot.get() != state) return;
            label.setText(failure == null ? reason : LocalizationCatalog.text("ui.fleet.shield.unavailable"));
        }));
    }

    private static String reason(String value) {
        String key = switch (value) {
            case "Deferred by conserve energy policy." -> "deferred_conserve";
            case "Eligible by always charge policy." -> "eligible_always";
            case "Eligible while stationary under automatic policy." -> "eligible_stationary";
            case "Eligible for a live hostile contact under automatic policy." -> "eligible_live_contact";
            case "Eligible for a recent last-known threat under automatic policy." -> "eligible_recent_contact";
            case "Deferred during travel: no live or recent hostile contact." -> "deferred_travel";
            default -> "unknown_reason";
        };
        return LocalizationCatalog.text("ui.fleet.shield.reason." + key);
    }
}
