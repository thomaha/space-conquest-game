package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.CancelOrbitalTravelCommand;
import com.spaceconquest.control.command.RecoverOrbitalTravelCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import java.util.concurrent.CompletableFuture;

/** Immutable snapshot previews run off the JavaFX thread; actions only enqueue commands. */
final class StellarRecoveryCard {
    private StellarRecoveryCard() {}

    static VBox create(GameState state, Fleet fleet, HumanController controller, Label feedback) {
        var box = new VBox(5);
        var actual = OrbitalRecovery.initialState(state, fleet);
        if (actual == null) {
            box.getChildren().add(new Label(LocalizationCatalog.text("ui.orbital_recovery.unavailable_frame")));
            return box;
        }
        boolean recoverable = OrbitalRecovery.recoverable(fleet);
        boolean stellar = actual.gravity().frame().kind() == OrbitalFlight.CenterKind.STELLAR;
        String center = stellar ? LocalizationCatalog.text("ui.orbital_recovery.stellar")
                : FleetDisplayNames.body(state, actual.gravity().frame().centerBodyId());
        var status = new Label(LocalizationCatalog.format(recoverable
                ? "ui.orbital_recovery.choose_orbit" : "ui.orbital_recovery.maneuver_in_progress", center));
        status.setWrapText(true); box.getChildren().add(status);
        if (!recoverable) {
            var cancel = new Button(LocalizationCatalog.text("ui.orbital_recovery.cancel_maneuvers")); cancel.setId("cancel-stellar-travel");
            cancel.setDisable(controller == null);
            cancel.setOnAction(event -> controller.stageTrackedCommand(new CancelOrbitalTravelCommand(fleet.ownerEntityId(), fleet.id()))
                    .whenComplete((outcome, failure) -> Platform.runLater(() -> feedback.setText(failure == null
                            ? commandOutcome("ui.orbital_recovery.cancel", outcome)
                            : LocalizationCatalog.text("ui.orbital_recovery.cancel.failed")))));
            box.getChildren().add(cancel); return box;
        }
        double unit = stellar ? ShipSolarEnvironment.AU_KM * 1000 : 1000;
        double offset = stellar ? 0 : actual.gravity().minimumRadiusMeters();
        double minimum = stellar ? .1 : .01, maximum = stellar ? 10000 : (actual.gravity().maximumRadiusMeters() - offset) / unit - .01;
        var radius = new Spinner<Double>(minimum, maximum, Math.clamp((VectorFlight.norm(actual.position()) - offset) / unit, minimum, maximum), stellar ? .01 : 10);
        var phase = new Spinner<Double>(-360, 360, Math.toDegrees(Math.atan2(actual.position().yMeters(), actual.position().xMeters())), 1);
        radius.setId(stellar ? "stellar-recovery-radius" : "orbital-recovery-altitude"); phase.setId("stellar-recovery-phase");
        var preview = new Label(); preview.setWrapText(true);
        var recover = new Button(LocalizationCatalog.text("ui.orbital_recovery.recover")); recover.setId("recover-stellar-travel");
        Runnable refresh = () -> refresh(preview, recover, state, fleet, controller, offset + radius.getValue() * unit, Math.toRadians(phase.getValue()));
        radius.valueProperty().addListener((obs, old, value) -> refresh.run());
        phase.valueProperty().addListener((obs, old, value) -> refresh.run());
        recover.setOnAction(event -> controller.stageTrackedCommand(new RecoverOrbitalTravelCommand(fleet.ownerEntityId(), fleet.id(),
                        offset + radius.getValue() * unit, Math.toRadians(phase.getValue()), actual.gravity().frame()))
                .whenComplete((outcome, failure) -> Platform.runLater(() -> feedback.setText(failure == null
                        ? commandOutcome("ui.orbital_recovery.recover", outcome)
                        : LocalizationCatalog.text("ui.orbital_recovery.recover.failed")))));
        box.getChildren().addAll(new Label(LocalizationCatalog.text(stellar
                        ? "ui.orbital_recovery.orbit_radius" : "ui.orbital_recovery.parking_altitude")),
                radius, new Label(LocalizationCatalog.text("ui.orbital_recovery.orbit_phase")), phase, preview, recover);
        refresh.run(); return box;
    }

    private static void refresh(Label preview, Button recover, GameState state, Fleet fleet,
                                HumanController controller, double radius, double phase) {
        Object request = new Object(); preview.setUserData(request); recover.setDisable(true);
        preview.setText(LocalizationCatalog.text("ui.orbital_recovery.calculating"));
        FrontendWorkPool.supplyAsync(() -> new RecoverOrbitalTravelCommand(fleet.ownerEntityId(), fleet.id(), radius, phase,
                        OrbitalRecovery.frame(fleet)).preview(state))
                .whenComplete((plan, failure) -> Platform.runLater(() -> {
                    if (preview.getUserData() != request) return;
                    boolean ready = failure == null && plan != null;
                    recover.setDisable(controller == null || !ready);
                    preview.setText(ready ? LocalizationCatalog.format("ui.orbital_recovery.preview",
                            plan.days() * 24, plan.propellantKg().values().stream().mapToDouble(Double::doubleValue).sum())
                            : LocalizationCatalog.text("ui.orbital_recovery.no_funded_recovery"));
                }));
    }

    private static String commandOutcome(String actionKey, com.spaceconquest.control.command.CommandOutcome outcome) {
        return LocalizationCatalog.text(actionKey + "." + outcome.name().toLowerCase(java.util.Locale.ROOT));
    }
}
