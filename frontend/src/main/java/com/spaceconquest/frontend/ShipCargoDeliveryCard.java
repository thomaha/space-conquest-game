package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.DeliverShipCargoToStationCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipInstance;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/** Unloads cargo to station storage or sells it through a local commercial hub. */
final class ShipCargoDeliveryCard {
    private ShipCargoDeliveryCard() {}

    static HBox create(GameState state, ShipInstance ship, FleetLocation location,
                       HumanController controller, Label feedback) {
        HBox card = unload(state, ship, location, controller, feedback);
        var pickup = pickup(state, ship, location, controller, feedback);
        if (!pickup.getChildren().isEmpty()) card.getChildren().add(pickup);
        return card;
    }

    static HBox unload(GameState state, ShipInstance ship, FleetLocation location,
                       HumanController controller, Label feedback) {
        if (state == null || ship == null || location == null) return new HBox();
        if (state.shipSalvageOrders().stream().anyMatch(order -> order.shipId().equals(ship.id()))) return new HBox();
        HBox card = new HBox(8);
        if (location.current().kind() == FleetLocation.Kind.DOCKED) {
            String stationId = location.current().entityId();
            var command = new DeliverShipCargoToStationCommand(ship.id(), stationId);
            if (command.validate(state)) {
                double mass = ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum();
                Button deliver = new Button(LocalizationCatalog.text("ui.ship_cargo.deliver"));
                deliver.setId("deliver-cargo-" + ship.id());
                deliver.setOnAction(event -> {
                    if (controller == null || !new DeliverShipCargoToStationCommand(ship.id(), stationId).validate(state)) return;
                    controller.stageCommand(new DeliverShipCargoToStationCommand(ship.id(), stationId));
                    feedback.setText(LocalizationCatalog.format("ui.ship_cargo.queued", mass,
                            FleetDisplayNames.ship(state, ship.id()), FleetDisplayNames.body(state, stationId)));
                    feedback.setTextFill(Color.LIGHTGREEN);
                });
                deliver.setDisable(controller == null);
                card.getChildren().add(new HBox(8,
                        new Label(LocalizationCatalog.format("ui.ship_cargo.mass", mass)), deliver));
            }
        }
        var sale = ShipCargoMarketSaleCard.create(state, ship, location, controller, feedback);
        if (!sale.getChildren().isEmpty()) card.getChildren().add(sale);
        return card;
    }

    static VBox pickup(GameState state, ShipInstance ship, FleetLocation location,
                       HumanController controller, Label feedback) {
        return state == null || ship == null || location == null ? new VBox()
                : ShipCargoPickupCard.create(state, ship, location, controller, feedback);
    }
}
