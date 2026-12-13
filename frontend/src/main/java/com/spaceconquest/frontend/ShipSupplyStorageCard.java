package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import java.util.List;

/** Dedicated supply inventory, paid loading and explicit next-voyage coasting orders. */
final class ShipSupplyStorageCard {
    private ShipSupplyStorageCard() {}
    static VBox create(GameState state, Fleet fleet, ShipInstance ship, ShipDesign design, HumanController controller, Label feedback) {
        return create(state, fleet, ship, design, controller, feedback, true);
    }
    static VBox create(GameState state, Fleet fleet, ShipInstance ship, ShipDesign design,
                       HumanController controller, Label feedback, boolean allowScheduledTransfers) {
        VBox box = new VBox(5);
        if (design == null) return box;
        double supplyCapacity = ShipSupplyCatalog.totalCapacity(design);
        boolean hasStationService = state.stationServiceOrders().stream()
                .anyMatch(order -> ship.id().equals(order.shipId()));
        if (supplyCapacity <= 0 && !hasStationService) return box;
        if (supplyCapacity > 0) {
            Label stock = new Label(LocalizationCatalog.format("ui.ship_supply_storage.inventory",
                    String.format("%,.0f", supplyCapacity), MaterialDisplayNames.quantitiesKg(ship.supplyState().materialsKg()),
                    String.format("%,.1f", ShipSupplyCatalog.transferKgPerHour(design))));
            stock.setWrapText(true);
            stock.setId("supply-inventory");
            box.getChildren().add(stock);
        }
        if (!ship.supplyState().preservation().lostKgToday().isEmpty()) box.getChildren().add(new Label(
                LocalizationCatalog.format("ui.ship_supply_storage.boiloff",
                        MaterialDisplayNames.quantitiesKg(ship.supplyState().preservation().lostKgToday()))));
        String outcome = ShipSupplyOutcomeDisplay.text(state, ship.supplyState().outcome());
        if (!outcome.isBlank()) {
            Label status = new Label(outcome);
            status.setWrapText(true);
            box.getChildren().add(status);
        }
        state.stationServiceOrders().stream().filter(order -> ship.id().equals(order.shipId())).forEach(order -> {
            Label service = new Label(StationServiceOrderDisplay.text(state, order));
            service.setWrapText(true);
            service.setId("station-service-" + order.id());
            box.getChildren().add(service);
        });
        if (controller == null || supplyCapacity <= 0) return box;
        if (ship.supplyState().order() != null) {
            for (var order : ship.supplyState().orders()) {
                Button remove = new Button(LocalizationCatalog.text("ui.ship_supply_storage.cancel_delivery"));
                remove.setOnAction(event -> stage(new CancelFleetSupplyCommand(ship.id(), order), box, controller, feedback));
                box.getChildren().add(new HBox(6, new Label(LocalizationCatalog.format("ui.ship_supply_storage.reserved_delivery",
                        ShipSupplyTransferCard.label(design, order.destination(), order.fuelId()),
                        String.format("%,.1f", order.quantityKg()), FleetDisplayNames.ship(state, order.receiverShipId()),
                        String.format("%,.1f", order.coastDelayHours()))), remove));
            }
            Button cancel = new Button(LocalizationCatalog.text("ui.ship_supply_storage.cancel_all"));
            cancel.setOnAction(event -> stage(new CancelFleetSupplyCommand(ship.id()), box, controller, feedback));
            box.getChildren().add(cancel);
        }
        if (fleet.hasInterstellarOrder() || fleet.location().inTransit()) return box;
        ComboBox<String> hub = new ComboBox<>();
        hub.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return marketName(state, id); }
            @Override public String fromString(String name) { return null; }
        });
        state.commercialHubs().stream()
                .filter(item -> fleet.currentSystemId().equals(FleetPositioning.systemForHub(state, item)))
                .filter(item -> canReachAtCurrentSite(state, fleet, item.entityId()))
                .map(com.spaceconquest.engine.CommercialHub::id).sorted().forEach(hub.getItems()::add);
        String siteId = fleet.location().current().entityId();
        String localHub = state.commercialHubs().stream().filter(item -> siteId.equals(item.entityId()))
                .map(com.spaceconquest.engine.CommercialHub::id).filter(hub.getItems()::contains).findFirst().orElse(null);
        if (localHub != null) hub.setValue(localHub);
        else state.orbitalStations().stream().filter(station -> station.id().equals(siteId)).map(station -> station.planetOrbitId())
                .flatMap(body -> state.commercialHubs().stream().filter(item -> body.equals(item.entityId())))
                .map(com.spaceconquest.engine.CommercialHub::id).filter(hub.getItems()::contains).findFirst().ifPresent(hub::setValue);
        ComboBox<String> material = new ComboBox<>();
        material.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return MaterialDisplayNames.name(id); }
            @Override public String fromString(String name) { return material.getItems().stream()
                    .filter(id -> MaterialDisplayNames.name(id).equals(name)).findFirst().orElse(null); }
        });
        material.getItems().addAll(ShipSupplyCatalog.materials(design));
        material.setValue(material.getItems().getFirst());
        Spinner<Double> kg = new Spinner<>(.001, 1e9, 1000.0, 100.0);
        kg.setEditable(true);
        hub.setPromptText(LocalizationCatalog.text("ui.ship_supply_storage.select_supplier"));
        Button buy = new Button(LocalizationCatalog.text("ui.ship_supply_storage.buy_bulk"));
        buy.setId("buy-supply-fuel");
        buy.setDisable(hub.getValue() == null || ship.supplyState().order() != null);
        hub.valueProperty().addListener((observable, old, selected) -> buy.setDisable(selected == null || ship.supplyState().order() != null));
        buy.setOnAction(event -> buySupply(state, ship, hub.getValue(), material.getValue(), kg.getValue(),
                box, controller, feedback));
        box.getChildren().add(new HBox(6, hub, material, kg, buy));
        if (allowScheduledTransfers && fleet.location().isAt(FleetLocation.Site.deepSpace()) && ShipSupplyCatalog.transferKgPerHour(design) > 0)
            box.getChildren().add(schedule(fleet, ship, state, controller, feedback));
        else if (allowScheduledTransfers)
            box.getChildren().add(new Label(LocalizationCatalog.text("ui.ship_supply_storage.move_to_space")));
        return box;
    }

    private static boolean canReachAtCurrentSite(GameState state, Fleet fleet, String entityId) {
        return fleet.location().stationaryAt(FleetLocation.Site.surface(entityId))
                || fleet.location().stationaryAt(FleetLocation.Site.orbit(entityId))
                || fleet.location().stationaryAt(FleetLocation.Site.docked(entityId))
                || state.orbitalStations().stream().anyMatch(station ->
                entityId.equals(station.planetOrbitId())
                        && fleet.location().stationaryAt(FleetLocation.Site.docked(station.id())));
    }

    private static String marketName(GameState state, String hubId) {
        var selected = state.commercialHubs().stream().filter(item -> hubId != null && hubId.equals(item.id()))
                .findFirst().orElse(null);
        if (selected == null) return "";
        int ordinal = (int) state.commercialHubs().stream().filter(item -> selected.entityId().equals(item.entityId()))
                .sorted(java.util.Comparator.comparing(com.spaceconquest.engine.CommercialHub::id))
                .takeWhile(item -> !item.id().equals(selected.id())).count() + 1;
        return FleetDisplayNames.body(state, selected.entityId()) + " · "
                + LocalizationCatalog.format("ui.ship.power.market_number", ordinal);
    }

    private static void buySupply(GameState state, ShipInstance ship, String hubId, String materialId,
                                  double quantityKg, VBox box, HumanController controller, Label feedback) {
        var command = new BuyShipSupplyFuelCommand(ship.id(), hubId, materialId, quantityKg);
        if (command.validate(state)) {
            stage(command, box, controller, feedback);
            return;
        }
        var quote = BuyShipSupplyFuelQuote.totalCost(state, command);
        if (quote.isEmpty()) {
            feedback.setText(LocalizationCatalog.text("ui.ship_supply_storage.rejected"));
            return;
        }
        String borrowerId = ship.ownerEntityId();
        String borrowerType = InvestmentOrderPurchaseQuote.ownerType(state, borrowerId);
        double shortfall = quote.getAsDouble()
                - com.spaceconquest.engine.economy.EconomicOwnership.cash(state, borrowerId);
        if (borrowerType == null || shortfall <= 0.000001) {
            feedback.setText(LocalizationCatalog.text("ui.ship_supply_storage.rejected"));
            return;
        }
        var result = InvestmentLoanConfirmation.offer(controller, state, borrowerType, borrowerId,
                "ship_supply_purchase", shortfall, command);
        if (result == InvestmentLoanConfirmation.Result.STAGED)
            feedback.setText(LocalizationCatalog.text("ui.finance.loan.confirmed"));
        else if (result == InvestmentLoanConfirmation.Result.NO_OFFER)
            feedback.setText(LocalizationCatalog.text("ui.finance.loan.unavailable"));
    }

    private static VBox schedule(Fleet fleet, ShipInstance ship, GameState state, HumanController controller, Label feedback) {
        VBox box = new VBox(5);
        ComboBox<String> receiver = new ComboBox<>();
        receiver.setId("scheduled-supply-receiver");
        receiver.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return FleetDisplayNames.ship(state, id); }
            @Override public String fromString(String name) { return fleet.ships().stream()
                    .filter(item -> FleetDisplayNames.ship(state, item.id()).equals(name))
                    .map(ShipInstance::id).findFirst().orElse(null); }
        });
        fleet.ships().stream().filter(item -> !item.id().equals(ship.id())).map(ShipInstance::id).forEach(receiver.getItems()::add);
        ComboBox<ShipSupplyTransferCard.Supply> fuel = new ComboBox<>();
        fuel.setId("scheduled-supply-fuel");
        Spinner<Double> kg = new Spinner<>(.001, 1e9, 1.0, 1.0);
        kg.setId("scheduled-supply-kg");
        kg.setEditable(true);
        Spinner<Double> delay = new Spinner<>(0.0, 1e9, 0.0, 1.0);
        delay.setId("scheduled-supply-delay");
        delay.setEditable(true);
        receiver.valueProperty().addListener((observable, old, selected) -> {
            var target = fleet.ships().stream().filter(item -> item.id().equals(selected)).findFirst().orElse(null);
            var design = target == null ? null : FleetSupplySimulation.design(state, target);
            List<ShipSupplyTransferCard.Supply> choices = scheduledChoices(design, ship);
            fuel.getItems().setAll(choices);
            fuel.setValue(choices.isEmpty() ? null : choices.getFirst());
        });
        Button schedule = new Button(LocalizationCatalog.text("ui.ship_supply_storage.schedule"));
        schedule.setId("schedule-fleet-supply");
        Runnable refresh = () -> schedule.setDisable(fuel.getValue() == null || !new ScheduleFleetSupplyCommand(ship.id(), receiver.getValue(),
                fuel.getValue().id(), kg.getValue(), delay.getValue(), fuel.getValue().destination()).validate(state));
        fuel.valueProperty().addListener((observable, old, selected) -> refresh.run());
        kg.valueProperty().addListener((observable, old, selected) -> refresh.run());
        delay.valueProperty().addListener((observable, old, selected) -> refresh.run());
        schedule.setDisable(true);
        schedule.setOnAction(event -> stage(new ScheduleFleetSupplyCommand(ship.id(), receiver.getValue(), fuel.getValue().id(), kg.getValue(), delay.getValue(),
                fuel.getValue().destination()),
                box, controller, feedback));
        receiver.setPromptText(LocalizationCatalog.text("ui.ship_supply_storage.select_receiver"));
        box.getChildren().addAll(new Label(LocalizationCatalog.text("ui.ship_supply_storage.next_voyage_instructions")),
                new HBox(6, receiver, fuel, kg, delay, schedule),
                new Label(LocalizationCatalog.text("ui.ship_supply_storage.multiple_deliveries")));
        if (!receiver.getItems().isEmpty()) receiver.setValue(receiver.getItems().getFirst());
        return box;
    }

    private static List<ShipSupplyTransferCard.Supply> scheduledChoices(com.spaceconquest.engine.ship.ShipDesign design,
                                                                         ShipInstance supplier) {
        if (design == null) return List.of();
        var choices = new java.util.ArrayList<>(ShipSupplyTransferCard.supplies(design).stream()
                .filter(item -> (item.destination() == ShipSupplyTransfer.Destination.PROPELLANT
                        ? PropulsionCatalog.drive(item.id()).propellantMaterials(1)
                        : item.destination() == ShipSupplyTransfer.Destination.DRIVE_REACTOR ? java.util.Map.of(item.id(), 1.0)
                        : design.powerProfile().fuels().get(item.id()).materials(1)).keySet().stream()
                        .allMatch(id -> supplier.supplyState().materialsKg().getOrDefault(id, 0.0) > 0)).toList());
        supplier.storedCargoKg().entrySet().stream().filter(entry -> entry.getValue() > 1e-9)
                .sorted(java.util.Map.Entry.comparingByKey()).forEach(entry -> choices.add(new ShipSupplyTransferCard.Supply(
                        ShipSupplyTransfer.Destination.CARGO_HOLD, entry.getKey(),
                        LocalizationCatalog.format("ui.ship_supply.cargo_hold", MaterialDisplayNames.name(entry.getKey())))));
        return List.copyOf(choices);
    }
    private static void stage(GameCommand command, VBox box, HumanController controller, Label feedback) {
        box.setDisable(true);
        feedback.setText(LocalizationCatalog.text("ui.ship_supply_storage.queued"));
        controller.stageTrackedCommand(command).whenComplete((outcome, failure) -> Platform.runLater(() -> feedback.setText(
                failure != null ? LocalizationCatalog.text("ui.ship_supply_storage.failed") : switch (outcome) {
                    case EXECUTED -> LocalizationCatalog.text("ui.ship_supply_storage.completed");
                    case REJECTED -> LocalizationCatalog.text("ui.ship_supply_storage.rejected");
                    case CANCELLED -> LocalizationCatalog.text("ui.ship_supply_storage.cancelled");
                })));
    }
}
