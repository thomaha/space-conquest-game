package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.SetFleetFuelPolicyCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetFuelPolicy;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.LocalTravel;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;

/** Snapshot-only contingency display and queued edits to normal fleet targets. */
final class FleetFuelReserveCard {
    private FleetFuelReserveCard() {}

    static HBox create(GameState state, Fleet fleet, HumanController controller, Label feedback) {
        var policy = fleet.fuelPolicy();
        Spinner<Double> routine = percent(policy.routineFraction()), elevated = percent(policy.elevatedFraction()), war = percent(policy.wartimeFraction());
        Button save = new Button(LocalizationCatalog.text("ui.fleet.fuel_reserve.save"));
        save.setDisable(controller == null);
        save.setOnAction(event -> {
            try {
                var chosen = new FleetFuelPolicy(routine.getValue() / 100, elevated.getValue() / 100, war.getValue() / 100);
                controller.stageCommand(new SetFleetFuelPolicyCommand(fleet.ownerEntityId(), fleet.id(), chosen));
                feedback.setText(LocalizationCatalog.text("ui.fleet.fuel_reserve.queued"));
            } catch (IllegalArgumentException invalid) {
                feedback.setText(LocalizationCatalog.text("ui.fleet.fuel_reserve.invalid"));
            }
        });
        String risk = state == null ? "" : LocalizationCatalog.text("ui.fleet.fuel_reserve.risk." + policy.risk(state, fleet).toLowerCase(java.util.Locale.ROOT));
        String current = state == null ? "" : LocalizationCatalog.format("ui.fleet.fuel_reserve.current",
                policy.fraction(state, fleet) * 100, risk);
        return new HBox(6, new Label(LocalizationCatalog.text("ui.fleet.fuel_reserve.routine")), routine,
                new Label(LocalizationCatalog.text("ui.fleet.fuel_reserve.elevated")), elevated,
                new Label(LocalizationCatalog.text("ui.fleet.fuel_reserve.war")), war, save, new Label(current));
    }

    private static Spinner<Double> percent(double fraction) {
        var spinner = new Spinner<Double>(0, 99, fraction * 100, 1);
        spinner.setPrefWidth(75);
        return spinner;
    }

    static String localPreview(GameState state, Fleet fleet, FleetLocation.Site site, boolean emergency) {
        if (state == null || site == null) return "";
        var planning = emergency ? fleet.withFuelPolicy(new FleetFuelPolicy(0, 0, 0)) : fleet;
        var plan = LocalTravel.plan(state, planning, site);
        if (plan == null) return LocalizationCatalog.text("ui.fleet.fuel_reserve.no_plan");
        var rows = com.spaceconquest.control.command.FuelReservePreview.inspect(state, fleet, plan.propellantKg(), java.util.Map.of(), null);
        return String.join(LocalizationCatalog.text("ui.fleet.fuel_reserve.row_separator"), rows.stream().map(fuel -> LocalizationCatalog.format(
                "ui.fleet.fuel_reserve.ship_row", FleetDisplayNames.ship(state, fuel.shipId()), fuel.departureKg(), fuel.plannedBurnKg(),
                fuel.arrivalKg(), fuel.protectedKg(), fuel.shortfallKg(), emergency ? LocalizationCatalog.text("ui.fleet.fuel_reserve.emergency") : "")).toList());
    }
}
