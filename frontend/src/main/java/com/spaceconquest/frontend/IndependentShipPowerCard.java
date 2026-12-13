package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.ChargeShipBatteryCommand;
import com.spaceconquest.control.command.InvestmentOrderPurchaseQuote;
import com.spaceconquest.control.command.RefuelShipCommand;
import com.spaceconquest.control.command.ResupplyShipPowerCommand;
import com.spaceconquest.control.command.SetShipSolarArraysCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.Map;

/** Snapshot-backed electrical status and local resupply actions for an independent ship. */
final class IndependentShipPowerCard {
    private IndependentShipPowerCard() {}

    static VBox create(GameState state, IndependentShip ship, HumanController controller, Label feedback) {
        var box = new VBox(5);
        box.setId("independent-ship-power-" + ship.id());
        var design = FleetSupplySimulation.design(state, ship.ship());
        box.getChildren().add(ShipSupplyStorageCard.create(state, ship.asFleetProxy(), ship.ship(), design,
                controller, feedback, false));
        box.getChildren().add(ShipAtmosphereSupplyCard.create(ship.ship(), design));
        box.getChildren().add(ShipHouseholdSupplyCard.create(ship.ship(), design));
        if (design == null || design.powerProfile() == null) {
            box.getChildren().add(new Label(LocalizationCatalog.text("ui.ship.power.equipment_unavailable")));
            return box;
        }
        var profile = design.powerProfile(ship.ship());
        var power = ShipPowerProcessor.reserves(ship.ship());
        box.getChildren().add(new Label(LocalizationCatalog.format("ui.ship.power.electrical_reserves",
                String.format("%.1f", power.batteryChargeKwh()), String.format("%.1f", profile.batteryKwh()),
                MaterialDisplayNames.quantitiesKg(power.generatorMaterialsKg()))));
        addArrayControl(box, state, ship, controller, power);
        if (!ship.location().underway()) {
            addPropellantControls(box, state, ship, controller, feedback, design);
            addElectricalFuelControls(box, state, ship, controller, feedback, design, profile, power);
            addBatteryControls(box, state, ship, controller, feedback, profile);
        }
        return box;
    }

    private static void addArrayControl(VBox box, GameState state, IndependentShip ship,
                                        HumanController controller, ShipPowerState power) {
        var design = FleetSupplySimulation.design(state, ship.ship());
        if (design == null || design.powerProfile() == null || design.powerProfile().solarKw() <= 0) return;
        var command = new SetShipSolarArraysCommand(ship.id(), !power.arraysDeployed());
        var button = new Button(LocalizationCatalog.text(power.arraysDeployed()
                ? "ui.ship.power.stow_arrays" : "ui.ship.power.deploy_arrays"));
        button.setDisable(controller == null || !command.validate(state));
        CommandLinkStatus.gateIndependentShip(state, ship, button);
        button.setOnAction(event -> {
            if (!command.validate(state)) return;
            controller.stageCommand(command);
            button.setDisable(true);
        });
        box.getChildren().add(button);
    }

    private static void addElectricalFuelControls(VBox box, GameState state, IndependentShip ship,
            HumanController controller, Label feedback, ShipDesign design, ShipPowerProfile profile,
            ShipPowerState power) {
        if (controller == null || profile.chemicalKw() + profile.fissionKw() <= 0) return;
        var source = sources(state, ship);
        var fuel = new ComboBox<String>();
        fuel.setPromptText(LocalizationCatalog.text("ui.ship.power.select_fuel"));
        fuel.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return MaterialDisplayNames.name(id); }
            @Override public String fromString(String name) { return null; }
        });
        profile.fuels().entrySet().stream().filter(entry -> entry.getValue().oxidizerId() == null
                        ? profile.fissionKw() > 0 : profile.chemicalKw() > 0)
                .map(Map.Entry::getKey).sorted().forEach(fuel.getItems()::add);
        fuel.setValue(profile.chemicalKw() > 0 ? power.chemicalMixture() : power.reactorFuel());
        if (fuel.getValue() == null && !fuel.getItems().isEmpty()) fuel.getSelectionModel().selectFirst();
        var quantity = new Spinner<Double>(.01, Math.max(15_000, design.fuelCapacityKg()),
                profile.chemicalKw() > 0 ? 1000 : 10, 1);
        quantity.setEditable(true);
        var buy = new Button(LocalizationCatalog.text("ui.ship.power.buy_electrical_fuel"));
        Runnable refresh = () -> buy.setDisable(!canBuyPowerFuel(state, ship, source.getValue(),
                fuel.getValue(), quantity.getValue()));
        refresh.run();
        source.valueProperty().addListener((observable, old, selected) -> refresh.run());
        fuel.valueProperty().addListener((observable, old, selected) -> refresh.run());
        quantity.valueProperty().addListener((observable, old, selected) -> refresh.run());
        CommandLinkStatus.gateIndependentShip(state, ship, buy);
        buy.setOnAction(event -> {
            var command = new ResupplyShipPowerCommand(ship.id(), source.getValue(), fuel.getValue(), quantity.getValue());
            ShipPowerCard.submitPaidShipOrder(state, ship.ship(), controller, feedback, command,
                    "ship_generator_fuel_purchase", "ui.ship.power.electrical_fuel_queued",
                    "ui.ship.power.electrical_fuel_unavailable");
        });
        box.getChildren().add(new HBox(6, source, fuel, quantity, buy));
    }

    private static void addPropellantControls(VBox box, GameState state, IndependentShip ship,
            HumanController controller, Label feedback, ShipDesign design) {
        if (controller == null || PropulsionCatalog.mainDrive(design.equippedModuleIds()) == null) return;
        var source = sources(state, ship);
        double maximum = Math.max(1, design.fuelCapacityKg());
        var quantity = new Spinner<Double>(.01, maximum, Math.min(1000, maximum), 100);
        quantity.setEditable(true);
        var buy = new Button(LocalizationCatalog.text("ui.ship.power.buy_main_propellant"));
        buy.setId("buy-independent-main-propellant");
        buy.setDisable(!canRefuel(state, ship, source.getValue(), quantity.getValue()));
        source.valueProperty().addListener((observable, old, selected) ->
                buy.setDisable(!canRefuel(state, ship, selected, quantity.getValue())));
        quantity.valueProperty().addListener((observable, old, selected) ->
                buy.setDisable(!canRefuel(state, ship, source.getValue(), selected)));
        CommandLinkStatus.gateIndependentShip(state, ship, buy);
        buy.setOnAction(event -> {
            var command = new RefuelShipCommand(ship.id(), source.getValue(), quantity.getValue());
            ShipPowerCard.submitPaidShipOrder(state, ship.ship(), controller, feedback, command,
                    "ship_propellant_purchase", "ui.ship.power.main_propellant_queued",
                    "ui.ship.power.main_propellant_unavailable");
        });
        box.getChildren().add(new HBox(6, source, quantity, buy));
    }

    private static boolean canRefuel(GameState state, IndependentShip ship, String source, Double quantity) {
        if (source == null || quantity == null) return false;
        var command = new RefuelShipCommand(ship.id(), source, quantity);
        String ownerId = ship.ship().ownerEntityId();
        return InvestmentLoanConfirmation.canSubmitOrOffer(state,
                InvestmentOrderPurchaseQuote.ownerType(state, ownerId), ownerId, command);
    }

    private static boolean canBuyPowerFuel(GameState state, IndependentShip ship, String source,
                                            String fuelId, Double quantity) {
        if (source == null || fuelId == null || quantity == null) return false;
        var command = new ResupplyShipPowerCommand(ship.id(), source, fuelId, quantity);
        String ownerId = ship.ship().ownerEntityId();
        return InvestmentLoanConfirmation.canSubmitOrOffer(state,
                InvestmentOrderPurchaseQuote.ownerType(state, ownerId), ownerId, command);
    }

    private static ComboBox<String> sources(GameState state, IndependentShip ship) {
        var choices = new ComboBox<String>();
        choices.setPromptText(LocalizationCatalog.text("ui.ship.power.local_supplier"));
        choices.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) {
                var hub = state.commercialHubs().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
                return hub == null ? "" : FleetDisplayNames.body(state, hub.entityId()) + " · "
                        + LocalizationCatalog.format("ui.ship.power.market_number",
                        state.commercialHubs().stream().filter(item -> item.entityId().equals(hub.entityId()))
                                .sorted(java.util.Comparator.comparing(com.spaceconquest.engine.CommercialHub::id))
                                .toList().indexOf(hub) + 1);
            }
            @Override public String fromString(String name) { return null; }
        });
        var local = ship.location().current().entityId();
        var systemId = ship.systemId();
        state.commercialHubs().stream()
                .filter(hub -> systemId.equals(com.spaceconquest.engine.industry.ConstructionMaterials
                        .systemForBody(state, hub.entityId())))
                .filter(hub -> reachableMarket(state, ship, hub.entityId()))
                .map(com.spaceconquest.engine.CommercialHub::id).sorted().forEach(choices.getItems()::add);
        state.commercialHubs().stream().filter(hub -> hub.entityId().equals(local))
                .map(com.spaceconquest.engine.CommercialHub::id).findFirst().ifPresent(choices::setValue);
        return choices;
    }

    private static boolean reachableMarket(GameState state, IndependentShip ship, String entityId) {
        return ship.location().stationaryAt(FleetLocation.Site.surface(entityId))
                || ship.location().stationaryAt(FleetLocation.Site.orbit(entityId))
                || ship.location().stationaryAt(FleetLocation.Site.docked(entityId));
    }

    private static void addBatteryControls(VBox box, GameState state, IndependentShip ship,
                                           HumanController controller, Label feedback,
                                           ShipPowerProfile profile) {
        if (controller == null || profile.batteryKwh() <= 0) return;
        var source = ship.location().current().entityId();
        var quantity = new Spinner<Double>(.01, Math.max(.01, profile.batteryKwh() / .9),
                Math.min(100, profile.batteryKwh() / .9), 10);
        quantity.setEditable(true);
        var command = new ChargeShipBatteryCommand(ship.id(), source, quantity.getValue());
        var charge = new Button(LocalizationCatalog.text("ui.ship.power.buy_grid_electricity"));
        String ownerId = ship.ship().ownerEntityId();
        charge.setDisable(!InvestmentLoanConfirmation.canSubmitOrOffer(state,
                InvestmentOrderPurchaseQuote.ownerType(state, ownerId), ownerId, command));
        quantity.valueProperty().addListener((observable, old, selected) -> {
            var updated = new ChargeShipBatteryCommand(ship.id(), source, selected);
            charge.setDisable(!InvestmentLoanConfirmation.canSubmitOrOffer(state,
                    InvestmentOrderPurchaseQuote.ownerType(state, ownerId), ownerId, updated));
        });
        CommandLinkStatus.gateIndependentShip(state, ship, charge);
        charge.setOnAction(event -> {
            var selected = new ChargeShipBatteryCommand(ship.id(), source, quantity.getValue());
            ShipPowerCard.submitPaidShipOrder(state, ship.ship(), controller, feedback, selected,
                    "ship_grid_electricity_purchase", "ui.ship.power.charge_queued",
                    "ui.ship.power.charge_unavailable");
        });
        box.getChildren().add(new HBox(6, quantity, charge));
    }
}
