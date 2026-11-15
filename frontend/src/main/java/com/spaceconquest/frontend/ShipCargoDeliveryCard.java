package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.DeliverShipCargoToStationCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipInstance;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;

/** Delivers a ship's carried materials when it is docked at a station with cargo storage. */
final class ShipCargoDeliveryCard {
    private ShipCargoDeliveryCard() {}

    static HBox create(GameState state, ShipInstance ship, FleetLocation location,
                       HumanController controller, Label feedback) {
        if (state == null || ship == null || location == null
                || location.current().kind() != FleetLocation.Kind.DOCKED) return new HBox();
        if (state.shipSalvageOrders().stream().anyMatch(order -> order.shipId().equals(ship.id()))) return new HBox();
        String stationId = location.current().entityId();
        var command = new DeliverShipCargoToStationCommand(ship.id(), stationId);
        if (!command.validate(state)) return new HBox();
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
        return new HBox(8, new Label(LocalizationCatalog.format("ui.ship_cargo.mass", mass)), deliver);
    }
}
