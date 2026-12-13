package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.CancelOrbitalTravelCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import java.util.concurrent.CompletableFuture;

/** Snapshot-only orbital status and asynchronous shared departure checks. */
final class OrbitalTravelCard {
    private OrbitalTravelCard() {}

    static VBox status(Fleet fleet, HumanController controller, Label feedback) {
        return status(null, fleet, controller, feedback);
    }

    static VBox status(GameState state, Fleet fleet, HumanController controller, Label feedback) {
        var box = new VBox(4);
        var flight = fleet.location().orbitalFlight();
        if (flight == null) return box;
        var position = flight.position();
        var label = new Label(LocalizationCatalog.format("ui.orbital_travel.status_line", OrbitalTravelText.status(flight.status()),
                flight.elapsedSeconds() / 86400, position.speedMps() / 1000, OrbitalTravelText.message(flight)));
        label.setWrapText(true);
        var cancel = new Button(LocalizationCatalog.text(flight.atSource() ? "ui.orbital_travel.cancel_waiting" : "ui.orbital_travel.cancel_maneuvers"));
        cancel.setId("cancel-orbital-travel");
        cancel.setDisable(controller == null);
        cancel.setOnAction(event -> {
            controller.stageTrackedCommand(new CancelOrbitalTravelCommand(fleet.ownerEntityId(), fleet.id()))
                    .whenComplete((outcome, failure) -> Platform.runLater(() -> feedback.setText(failure == null
                            ? LocalizationCatalog.format("ui.orbital_travel.cancelled", LocalizationCatalog.text("ui.command.outcome." + outcome.name().toLowerCase(java.util.Locale.ROOT)))
                            : LocalizationCatalog.text("ui.orbital_travel.cancel_failed"))));
        });
        box.getChildren().addAll(label, OrbitalJourneyDiagram.create(flight, state), cancel);
        if (flight.failed()) box.getChildren().add(new Label(OrbitalTravelText.recoveryProblem(OrbitalTravel.recoveryProblem(fleet))));
        return box;
    }

    static void refresh(Label preview, Button move, GameState state, Fleet fleet, FleetLocation.Site target, boolean emergency) {
        Object request = new Object(); preview.setUserData(request);
        move.setDisable(true); preview.setText(LocalizationCatalog.text("ui.orbital_travel.calculating"));
        if (com.spaceconquest.engine.galaxy.CommandLinkCoverage.requiresRemoteCommandLink(state, fleet)
                && !com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, fleet)) {
            preview.setText(LocalizationCatalog.text("ui.orbital_travel.no_command_path"));
            move.setTooltip(new javafx.scene.control.Tooltip(LocalizationCatalog.text("ui.orbital_travel.command_path_tooltip")));
            return;
        }
        if (state == null || target == null || fleet.location().inTransit() && !RecoveredParkingTravel.ready(fleet) || fleet.hasInterstellarOrder()) {
            preview.setText(LocalizationCatalog.text("ui.orbital_travel.choose_stationary")); return;
        }
        Fleet planning = emergency ? fleet.withFuelPolicy(new FleetFuelPolicy(0, 0, 0)) : fleet;
        FrontendWorkPool.supplyAsync(() -> {
            if (target.kind() == FleetLocation.Kind.DOCKED
                    && !StationDockingCapacity.canDockAt(state, target.entityId(), planning))
                return new Result(false, LocalizationCatalog.text("ui.orbital_travel.docking_unavailable"));
            var plan = LocalTravel.plan(state, planning, target);
            if (plan == null) return new Result(false, LocalizationCatalog.text(OrbitalTravel.applies(state, planning, target)
                    ? "ui.orbital_travel.orbital_plan_unavailable" : "ui.orbital_travel.local_plan_unavailable"));
            boolean ready = ShipPowerForecast.ready(ShipPowerForecast.departure(state, planning, target, plan, null));
            String details = FleetFuelReserveCard.localPreview(state, fleet, target, emergency);
            if (plan.orbital() != null) details = LocalizationCatalog.format("ui.orbital_travel.orbital_plan",
                    LocalizationCatalog.text(plan.orbital().parkingTransfer() ? "ui.orbital_travel.kind.parking" : plan.orbital().lunarTransfer()
                            ? "ui.orbital_travel.kind.lunar" : "ui.orbital_travel.kind.orbital"),
                    plan.orbital().waitSeconds() / 86400, plan.orbital().coastDurationSeconds() / 86400,
                    plan.propellantKg().values().stream().mapToDouble(Double::doubleValue).sum(), details);
            else if (plan.physical() != null && plan.physical().vectorTrajectory() != null
                    && plan.physical().vectorTrajectory().gravity() != null && target.kind() == FleetLocation.Kind.DOCKED)
                details = LocalizationCatalog.format("ui.orbital_travel.physical_plan", approachName(plan.physical()), plan.days() * 24, details);
            else details = LocalizationCatalog.format("ui.orbital_travel.local_plan", details);
            if (plan.orbital() != null && plan.orbital().docking() != null)
                details += LocalizationCatalog.format("ui.orbital_travel.docking_phase", approachName(plan.orbital().docking().physical()),
                        plan.orbital().docking().physical().days() * 24);
            return new Result(ready, details + LocalizationCatalog.text(ready ? "ui.orbital_travel.power_ready" : "ui.orbital_travel.power_insufficient"));
        }).whenComplete((result, failure) -> Platform.runLater(() -> {
            if (preview.getUserData() != request) return;
            preview.setText(failure == null ? result.text() : LocalizationCatalog.text("ui.orbital_travel.preview_failed"));
            move.setDisable(failure != null || !result.ready());
        }));
    }

    private record Result(boolean ready, String text) {}

    private static String approachName(LocalSpaceTravel.Plan physical) {
        var trajectory = physical.vectorTrajectory();
        return LocalizationCatalog.text(trajectory != null && trajectory.coastSeconds() > 20 * trajectory.burnSeconds()
                ? "ui.orbital_travel.approach.orbital_phasing" : "ui.orbital_travel.approach.station_rendezvous");
    }
}
