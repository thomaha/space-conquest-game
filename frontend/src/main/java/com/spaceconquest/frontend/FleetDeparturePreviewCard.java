package com.spaceconquest.frontend;

import com.spaceconquest.control.command.MoveFleetCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.InterstellarTravel;
import com.spaceconquest.engine.ship.FleetSupplySimulation;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Cosmetic departure details calculated from an injected immutable snapshot. */
final class FleetDeparturePreviewCard {
    private static final Object PREVIEW_VERSION = new Object();
    private FleetDeparturePreviewCard() {}

    static void refresh(VBox box, Button move, GameState state, Fleet fleet, String target) {
        refresh(box, move, state, fleet, target, false);
    }
    static void refresh(VBox box, Button move, GameState state, Fleet fleet, String target, boolean emergencyOverride) {
        box.getChildren().clear();
        Object version = new Object();
        box.getProperties().put(PREVIEW_VERSION, version);
        if (FleetSupplySimulation.hasOrders(fleet)) {
            move.setDisable(true);
            box.getChildren().add(line(LocalizationCatalog.text("ui.fleets.departure.scheduled_loading")));
            FrontendWorkPool.supplyAsync(() -> new MoveFleetCommand(fleet.id(), target, emergencyOverride).preview(state))
                    .whenComplete((preview, failure) -> Platform.runLater(() -> {
                        if (box.getProperties().get(PREVIEW_VERSION) != version) return;
                        box.getChildren().clear();
                        if (failure != null) {
                            box.getChildren().add(line(LocalizationCatalog.text("ui.fleets.departure.preview_failed")));
                            return;
                        }
                        render(box, move, preview, state);
                    }));
            return;
        }
        var preview = new MoveFleetCommand(fleet.id(), target, emergencyOverride).preview(state, false);
        render(box, move, preview, state);
        if (preview != null && preview.ready()) {
            Label pending = line(LocalizationCatalog.text("ui.fleets.departure.return_calculating"));
            box.getChildren().add(pending);
            FrontendWorkPool.supplyAsync(() -> new MoveFleetCommand(fleet.id(), target, emergencyOverride).preview(state))
                    .whenComplete((complete, failure) -> Platform.runLater(() -> {
                        if (box.getProperties().get(PREVIEW_VERSION) != version) return;
                        box.getChildren().remove(pending);
                        if (failure == null && complete != null) returnReserve(box, complete, state);
                        else box.getChildren().add(line(LocalizationCatalog.text("ui.fleets.departure.return_failed")));
                    }));
        }
    }

    private static void render(VBox box, Button move, MoveFleetCommand.DeparturePreview preview, GameState state) {
        move.setDisable(preview == null || !preview.ready());
        if (preview == null) {
            box.getChildren().add(line(LocalizationCatalog.text("ui.fleets.departure.unavailable")));
            return;
        }
        if (preview.emergencyOverride()) box.getChildren().add(line(LocalizationCatalog.text("ui.fleets.departure.emergency")));
        for (var fuel : preview.fuelReserves()) box.getChildren().add(line(LocalizationCatalog.format("ui.fleets.departure.fuel_row",
                FleetDisplayNames.ship(state, fuel.shipId()), fuel.departureKg(), fuel.plannedBurnKg(), fuel.arrivalKg(), fuel.protectedKg(), fuel.shortfallKg())));
        var crossing = preview.crossing();
        String mode = LocalizationCatalog.text(Fleet.MODE_WARP.equals(crossing.mode()) ? "ui.fleets.departure.mode.warp" : "ui.fleets.departure.mode.sublight");
        double localDays = preview.local() == null ? 0 : Math.ceil(preview.local().days());
        String years = preview.totalDays() >= 365.25 ? LocalizationCatalog.format("ui.fleets.departure.years_suffix", preview.totalDays() / 365.25) : "";
        box.getChildren().add(line(LocalizationCatalog.format("ui.fleets.departure.summary", mode, preview.totalDays(), years,
                localDays, preview.totalDays() - localDays)));
        if (Fleet.MODE_SUBLIGHT.equals(crossing.mode()))
            box.getChildren().add(line(LocalizationCatalog.format("ui.fleets.departure.sublight", crossing.distanceMeters() / InterstellarTravel.METERS_PER_LIGHT_YEAR,
                    crossing.peakSpeedMps() / 1000)));
        double localFuel = preview.local() == null ? 0 : total(preview.local().propellantKg());
        box.getChildren().add(line(LocalizationCatalog.format("ui.fleets.departure.propellant", localFuel, total(crossing.fuelBudgetKg()))));
        if (preview.scheduledArrivalDays() > 0) box.getChildren().add(line(
                LocalizationCatalog.text("ui.fleets.departure.scheduled_refill")));
        if (preview.local() != null) reactorFuel(box, "ui.fleets.departure.local_drive_fuel", preview.local().reactorFuelKg(), state);
        reactorFuel(box, "ui.fleets.departure.crossing_drive_fuel", crossing.reactorFuelBudgetKg(), state);
        if (preview.launchCostCredits() > 0)
            box.getChildren().add(line(LocalizationCatalog.format("ui.fleets.departure.launch_charge", preview.launchCostCredits())));
        for (var power : preview.electrical()) {
            String status = LocalizationCatalog.text(power.ready() ? "ui.fleets.departure.electrical.ready" : "ui.fleets.departure.electrical.insufficient");
            box.getChildren().add(line(power.modeled() ? LocalizationCatalog.format("ui.fleets.departure.electrical",
                    FleetDisplayNames.ship(state, power.shipId()), status, power.journeyKwh(), power.arrivalReserveKwh(), power.generatorFuelUsedKg())
                    : LocalizationCatalog.format("ui.fleets.departure.electrical_unmodeled", FleetDisplayNames.ship(state, power.shipId()))));
            if (!power.ready()) box.getChildren().add(line(LocalizationCatalog.text("ui.fleets.departure.electrical.explanation")));
        }
        returnReserve(box, preview, state);
    }

    private static void returnReserve(VBox box, MoveFleetCommand.DeparturePreview preview, GameState state) {
        var reserve = preview.returnReserve();
        if (reserve == null) return;
        box.getChildren().add(line(LocalizationCatalog.text(reserve.ready() ? "ui.fleets.departure.return_ready" : "ui.fleets.departure.return_unavailable")));
        for (var ship : reserve.destination()) box.getChildren().add(line(LocalizationCatalog.format("ui.fleets.departure.return_ship",
                FleetDisplayNames.ship(state, ship.shipId()), ship.propellantKg(), ship.electricalFuelKg(), ship.bulkSupplyKg())));
        if (reserve.ready()) box.getChildren().add(line(LocalizationCatalog.format("ui.fleets.departure.return_days", reserve.returnDays())));
        box.getChildren().add(line(LocalizationCatalog.text("ui.fleets.departure.return_note")));
    }

    private static double total(Map<String, Double> quantities) {
        return quantities.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private static Label line(String text) {
        Label label = new Label(text);
        label.setTextFill(Color.LIGHTCYAN);
        label.setWrapText(true);
        return label;
    }

    private static void reactorFuel(VBox box, String labelField, Map<String, InterstellarTravel.ReactorFuelUse> fuels, GameState state) {
        fuels.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> box.getChildren()
                .add(line(LocalizationCatalog.format("ui.fleets.departure.reactor_fuel", LocalizationCatalog.text(labelField),
                        FleetDisplayNames.ship(state, entry.getKey()), entry.getValue().quantityKg(),
                        MaterialDisplayNames.name(entry.getValue().materialId())))));
    }
}
