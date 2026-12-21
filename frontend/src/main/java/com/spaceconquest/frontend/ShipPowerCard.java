package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.ChargeShipBatteryCommand;
import com.spaceconquest.control.command.InvestmentOrderPurchaseQuote;
import com.spaceconquest.control.command.ResupplyShipPowerCommand;
import com.spaceconquest.control.command.RecoverFleetTravelCommand;
import com.spaceconquest.control.command.SetShipSolarArraysCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FlightRecoveryReadiness;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipPowerProcessor;
import com.spaceconquest.engine.ship.ShipSolarEnvironment;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/** Electrical equipment and resupply controls using only the injected snapshot. */
final class ShipPowerCard {
    private ShipPowerCard() {}

    static VBox create(GameState state, Fleet fleet, ShipInstance ship, ShipDesign design,
                       HumanController controller, Label feedback) {
        VBox box = new VBox(5);
        box.getChildren().add(ShipSupplyStorageCard.create(state, fleet, ship, design, controller, feedback));
        box.getChildren().add(ShipAtmosphereSupplyCard.create(ship, design));
        box.getChildren().add(ShipHouseholdSupplyCard.create(ship, design));
        box.getChildren().add(RescueFeedbackCard.create(state, ship));
        box.getChildren().add(RescueRendezvousCard.create(state, fleet, ship, design, controller, feedback));
        addRecovery(box, state, fleet, controller, feedback);
        if (design == null || design.powerProfile() == null) {
            box.getChildren().add(label(LocalizationCatalog.text("ui.ship.power.legacy_mode")));
            return box;
        }
        var power = ShipPowerProcessor.reserves(ship);
        var profile = design.powerProfile(ship);
        if (!power.cargoPreservation().exposureHours().isEmpty())
            box.getChildren().add(label(LocalizationCatalog.format("ui.ship.power.cargo_exposure",
                    MaterialDisplayNames.quantitiesHours(power.cargoPreservation().exposureHours()))));
        if (!power.cargoPreservation().lostKgToday().isEmpty())
            box.getChildren().add(label(LocalizationCatalog.format("ui.ship.power.cargo_lost",
                    MaterialDisplayNames.quantitiesKg(power.cargoPreservation().lostKgToday()))));
        var environment = fleet.location().inTransit()
                ? ShipSolarEnvironment.journey(state, fleet, fleet.location().destination())
                : ShipSolarEnvironment.at(state, fleet, fleet.location().current());
        box.getChildren().addAll(label(LocalizationCatalog.format("ui.ship.power.electricity",
                String.format("%.1f", power.batteryChargeKwh()), String.format("%.1f", profile.batteryKwh()),
                MaterialDisplayNames.quantitiesKg(power.generatorMaterialsKg()))),
                label(LocalizationCatalog.format("ui.ship.power.loads",
                        String.format("%.1f", profile.criticalKw(profile.essentialKw(ship, design))),
                        String.format("%.1f", profile.serviceLoadsKw().values().stream().mapToDouble(Double::doubleValue).sum()),
                        String.format("%.1f", ShipPowerProcessor.cargoKw(profile, ship, design)),
                        String.format("%.1f", profile.driveKw()))));
        if (!power.shedServices().isEmpty())
            box.getChildren().add(label(LocalizationCatalog.format("ui.ship.power.shed_services",
                    String.join(", ", com.spaceconquest.engine.ship.ShipServicePower.PRIORITY.stream()
                            .filter(power.shedServices()::contains)
                            .map(service -> LocalizationCatalog.text("ui.ship.power.service." + service)).toList()))));
        if (profile.solarKw() > 0) {
            box.getChildren().add(label(LocalizationCatalog.format("ui.ship.power.solar",
                    String.format("%.1f", ShipPowerProcessor.solarKw(profile, power, environment)),
                    String.format("%.2f", environment.fluxRelativeToEarth()),
                    ShipSolarEnvironmentDisplayText.description(environment))));
            Button arrays = new Button(LocalizationCatalog.text(power.arraysDeployed()
                    ? "ui.ship.power.stow_arrays" : "ui.ship.power.deploy_arrays"));
            arrays.setDisable(controller == null || !new SetShipSolarArraysCommand(ship.id(), !power.arraysDeployed()).validate(state));
            CommandLinkStatus.gateFleet(state, fleet, arrays);
            arrays.setOnAction(event -> {
                controller.stageCommand(new SetShipSolarArraysCommand(ship.id(), !power.arraysDeployed()));
                feedback.setText(LocalizationCatalog.text("ui.ship.power.arrays_queued"));
            });
            box.getChildren().add(arrays);
        }
        if (power.unmetEssentialHours() > 0 || power.unmetDriveKwh() > 0 || power.unmetCargoKwh() > 0)
            box.getChildren().add(label(LocalizationCatalog.format("ui.ship.power.shortage",
                    String.format("%.2f", power.unmetEssentialHours()), String.format("%.1f", power.unmetDriveKwh()),
                    String.format("%.1f", power.unmetCargoKwh()))));
        if (controller == null || fleet.hasInterstellarOrder() || fleet.location().underway()) return box;
        ComboBox<String> source = new ComboBox<>();
        source.setPromptText(LocalizationCatalog.text("ui.ship.power.local_supplier"));
        source.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return marketName(state, id); }
            @Override public String fromString(String name) { return null; }
        });
        String current = fleet.location().current().entityId();
        state.commercialHubs().stream().filter(hub -> fleet.currentSystemId().equals(
                        com.spaceconquest.engine.ship.FleetPositioning.systemForHub(state, hub)))
                .filter(hub -> canReachAtCurrentSite(state, fleet, hub.entityId()))
                .map(com.spaceconquest.engine.CommercialHub::id).sorted().forEach(source.getItems()::add);
        state.commercialHubs().stream().filter(hub -> current.equals(hub.entityId()))
                .map(com.spaceconquest.engine.CommercialHub::id).findFirst().ifPresent(source::setValue);
        if (source.getValue() == null) state.orbitalStations().stream().filter(station -> station.id().equals(current))
                .flatMap(station -> state.commercialHubs().stream()
                        .filter(hub -> station.id().equals(hub.entityId())))
                .map(com.spaceconquest.engine.CommercialHub::id).filter(source.getItems()::contains)
                .findFirst().ifPresent(source::setValue);
        if (profile.chemicalKw() > 0 || profile.fissionKw() > 0) {
            ComboBox<String> fuel = new ComboBox<>();
            fuel.setPromptText(LocalizationCatalog.text("ui.ship.power.select_fuel"));
            fuel.setConverter(new javafx.util.StringConverter<>() {
                @Override public String toString(String id) { return MaterialDisplayNames.name(id); }
                @Override public String fromString(String name) { return fuel.getItems().stream()
                        .filter(id -> MaterialDisplayNames.name(id).equals(name)).findFirst().orElse(null); }
            });
            profile.fuels().entrySet().stream().filter(entry -> entry.getValue().oxidizerId() == null
                    ? profile.fissionKw() > 0 : profile.chemicalKw() > 0).map(java.util.Map.Entry::getKey)
                    .sorted().forEach(fuel.getItems()::add);
            fuel.setValue(profile.chemicalKw() > 0 ? power.chemicalMixture() : power.reactorFuel());
            Spinner<Double> kg = new Spinner<>(.01, 15_000, profile.chemicalKw() > 0 ? 1000 : 10, 1);
            kg.setEditable(true);
            Button buy = new Button(LocalizationCatalog.text("ui.ship.power.buy_electrical_fuel"));
            buy.setDisable(controller == null);
            CommandLinkStatus.gateFleet(state, fleet, buy);
            buy.setOnAction(event -> {
                var command = new ResupplyShipPowerCommand(ship.id(), source.getValue(), fuel.getValue(), kg.getValue());
                submitPaidShipOrder(state, ship, controller, feedback, command,
                        "ship_generator_fuel_purchase", "ui.ship.power.electrical_fuel_queued",
                        "ui.ship.power.electrical_fuel_unavailable");
            });
            box.getChildren().add(new HBox(6, source, fuel, kg, buy));
        }
        if (profile.batteryKwh() <= 0) return box;
        Spinner<Double> kwh = new Spinner<>(.01, profile.batteryKwh() / .9,
                Math.min(100, profile.batteryKwh() / .9), 10);
        kwh.setEditable(true);
        Button charge = new Button(LocalizationCatalog.text("ui.ship.power.buy_grid_electricity"));
        charge.setId("buy-grid-electricity");
        charge.setDisable(controller == null);
        CommandLinkStatus.gateFleet(state, fleet, charge);
        charge.setOnAction(event -> {
            var command = new ChargeShipBatteryCommand(ship.id(), current, kwh.getValue());
            submitPaidShipOrder(state, ship, controller, feedback, command,
                    "ship_grid_electricity_purchase", "ui.ship.power.charge_queued",
                    "ui.ship.power.charge_unavailable");
        });
        box.getChildren().add(new HBox(6, kwh, charge));
        return box;
    }

    static void submitPaidShipOrder(GameState state, ShipInstance ship, HumanController controller,
            Label feedback, com.spaceconquest.control.command.InvestmentOrderCommand command,
            String purpose, String queuedKey, String rejectedKey) {
        boolean direct = command.validate(state);
        String ownerId = ship.ownerEntityId();
        String ownerType = InvestmentOrderPurchaseQuote.ownerType(state, ownerId);
        var result = InvestmentLoanConfirmation.submitOrOffer(controller, state, ownerType, ownerId,
                purpose, command);
        if (result == InvestmentLoanConfirmation.Result.STAGED) {
            feedback.setText(direct ? LocalizationCatalog.format(queuedKey, FleetDisplayNames.ship(state, ship.id()))
                    : LocalizationCatalog.text("ui.finance.loan.confirmed"));
        } else if (result == InvestmentLoanConfirmation.Result.NO_OFFER) {
            feedback.setText(LocalizationCatalog.text("ui.finance.loan.unavailable"));
        } else if (result == InvestmentLoanConfirmation.Result.INVALID) {
            feedback.setText(LocalizationCatalog.text(rejectedKey));
        }
    }

    private static void addRecovery(VBox box, GameState state, Fleet fleet,
                                    HumanController controller, Label feedback) {
        if (com.spaceconquest.engine.ship.OrbitalRecovery.applies(fleet)) {
            box.getChildren().add(StellarRecoveryCard.create(state, fleet, controller, feedback));
            return;
        }
        if (Fleet.MODE_POWER_INTERRUPTED.equals(fleet.interstellarMode())
                || fleet.location().localFlight() != null && fleet.location().localFlight().interrupted()) {
            box.getChildren().add(label(LocalizationCatalog.text("ui.ship.power.recovery.interrupted")));
            if (fleet.location().localFlight() != null) box.getChildren().add(label(fleet.location().localFlight().vectorFlight() != null
                    ? LocalizationCatalog.format("ui.ship.power.recovery.system_drift",
                    String.format("%.1f", fleet.location().localFlight().motion().velocityMps()))
                    : LocalizationCatalog.format("ui.ship.power.recovery.local_drift",
                    String.format("%.1f", fleet.location().localFlight().motion().positionMeters() / 1000),
                    String.format("%.1f", fleet.location().localFlight().motion().velocityMps()))));
            if (!fleet.location().inTransit() && fleet.flightMotion() != null && fleet.interstellarDistanceMeters() > 0)
                box.getChildren().add(label(LocalizationCatalog.format("ui.ship.power.recovery.coasting",
                        String.format("%.2f", fleet.flightMotion().positionMeters() / 1000),
                        String.format("%.1f", fleet.flightMotion().velocityMps()))));
            var command = new RecoverFleetTravelCommand(fleet.id());
            var paused = command.pausedPreview(state);
            var readiness = paused == null ? FlightRecoveryReadiness.check(state, fleet) : null;
            var recovery = readiness != null && readiness.ready() ? readiness.plan() : null;
            boolean passengersReady = paused != null ? command.passengersReady(state, paused.remainingDays())
                    : recovery == null || command.passengersReady(state, recovery.trajectory().totalSeconds() / 86400);
            Button resume = new Button(LocalizationCatalog.text("ui.ship.power.recovery.plan"));
            resume.setDisable(controller == null || !passengersReady || (paused == null ? recovery == null : !paused.ready()));
            CommandLinkStatus.gateFleet(state, fleet, resume);
            resume.setOnAction(event -> {
                controller.stageCommand(command);
                feedback.setText(LocalizationCatalog.text(paused == null
                        ? "ui.ship.power.recovery.trajectory_queued" : "ui.ship.power.recovery.resume_queued"));
            });
            box.getChildren().add(resume);
            var emergency = new RecoverFleetTravelCommand(fleet.id(), true);
            Button useReserve = new Button(LocalizationCatalog.text("ui.ship.power.recovery.emergency"));
            useReserve.setDisable(controller == null || !emergency.validate(state));
            CommandLinkStatus.gateFleet(state, fleet, useReserve);
            useReserve.setOnAction(event -> {
                controller.stageCommand(emergency);
                feedback.setText(LocalizationCatalog.text("ui.ship.power.recovery.emergency_queued"));
            });
            box.getChildren().add(useReserve);
            if (!passengersReady) box.getChildren().add(label(LocalizationCatalog.text("ui.ship.power.recovery.passenger_supplies")));
            if (paused != null) {
                String travelType = LocalizationCatalog.text(paused.local()
                        ? "ui.ship.power.recovery.local_transfer" : "ui.ship.power.recovery.warp_journey");
                String note = paused.physical() != null ? LocalizationCatalog.text("ui.ship.power.recovery.new_braking")
                        : paused.local() ? LocalizationCatalog.text("ui.ship.power.recovery.fuel_committed") : "";
                box.getChildren().add(label(LocalizationCatalog.format("ui.ship.power.recovery.paused",
                        travelType, String.format("%.1f", (paused.local() ? fleet.location().progress()
                                : fleet.transitProgress()) * 100), String.format("%.0f", paused.remainingDays()), note)));
                if (!paused.ready()) paused.electrical().stream().filter(check -> !check.ready())
                        .forEach(check -> box.getChildren().add(label(ShipPowerReadinessText.forecast(
                                state, check.shipId(), check.explanation()))));
            } else if (fleet.location().localFlight() != null)
                box.getChildren().add(label(LocalizationCatalog.text("ui.ship.power.recovery.local_unavailable")));
            else if (!readiness.ready()) readiness.blockers().forEach(reason -> box.getChildren().add(label(
                    ShipPowerReadinessText.recovery(state, reason))));
            else if (passengersReady) box.getChildren().add(label(LocalizationCatalog.format("ui.ship.power.recovery.ready",
                    String.format("%.2f", recovery.trajectory().totalSeconds() / 86400),
                    String.format("%.1f", recovery.fuelKg().values().stream().mapToDouble(Double::doubleValue).sum()))));
        }
    }

    private static boolean canReachAtCurrentSite(GameState state, Fleet fleet, String entityId) {
        return fleet.location().stationaryAt(com.spaceconquest.engine.ship.FleetLocation.Site.surface(entityId))
                || fleet.location().stationaryAt(com.spaceconquest.engine.ship.FleetLocation.Site.orbit(entityId))
                || fleet.location().stationaryAt(com.spaceconquest.engine.ship.FleetLocation.Site.docked(entityId))
                || state.orbitalStations().stream().anyMatch(station ->
                entityId.equals(station.planetOrbitId())
                        && fleet.location().stationaryAt(com.spaceconquest.engine.ship.FleetLocation.Site.docked(station.id())));
    }

    private static String marketName(GameState state, String hubId) {
        var hub = state.commercialHubs().stream().filter(item -> hubId != null && hubId.equals(item.id()))
                .findFirst().orElse(null);
        if (hub == null) return "";
        int ordinal = (int) state.commercialHubs().stream().filter(item -> hub.entityId().equals(item.entityId()))
                .sorted(java.util.Comparator.comparing(com.spaceconquest.engine.CommercialHub::id))
                .takeWhile(item -> !item.id().equals(hub.id())).count() + 1;
        return FleetDisplayNames.body(state, hub.entityId()) + " · "
                + LocalizationCatalog.format("ui.ship.power.market_number", ordinal);
    }

    private static Label label(String text) {
        Label label = new Label(text);
        label.setTextFill(Color.LIGHTCYAN);
        label.setWrapText(true);
        return label;
    }
}
