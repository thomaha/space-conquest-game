package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.RescueRendezvous;
import com.spaceconquest.engine.ship.RescueStatus;
import com.spaceconquest.engine.ship.ShipInstance;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/** Renders persisted rescue feedback independently of the request controls and selected donor. */
final class RescueFeedbackCard {
    private RescueFeedbackCard() {}
    static VBox create(GameState state, ShipInstance ship) {
        VBox box = new VBox(4);
        var status = ship.powerState() == null ? null : ship.powerState().rescueStatus();
        if (status == null) return box;
        var order = status.order();
        String detail = LocalizationCatalog.text("ui.rescue.phase." + status.phase().name().toLowerCase(java.util.Locale.ROOT));
        if (status.phase() == RescueStatus.Phase.APPROACHING) {
            var rescuer = RescueRendezvous.find(state, status.rescuerFleetId());
            var motion = rescuer == null ? null : rescuer.flightMotion();
            if (motion != null && motion.trajectory() != null && order.equals(motion.trajectory().rescueOrder()))
                detail = LocalizationCatalog.format("ui.rescue.approaching_days", detail,
                        Math.max(0, motion.trajectory().totalSeconds() - motion.elapsedSeconds()) / 86400);
            else detail = LocalizationCatalog.format("ui.rescue.approaching_unavailable", detail);
        }
        Label heading = new Label(LocalizationCatalog.format("ui.rescue.heading",
                FleetDisplayNames.ship(state, order.receiverShipId()), FleetDisplayNames.ship(state, order.donorShipId()),
                order.quantityKg(), MaterialDisplayNames.name(order.fuelId()), status.turn()));
        Label result = new Label(detail);
        heading.setWrapText(true);
        result.setWrapText(true);
        heading.setTextFill(Color.LIGHTCYAN);
        result.setTextFill(status.phase() == RescueStatus.Phase.DELIVERED ? Color.LIGHTGREEN : Color.LIGHTCYAN);
        box.getChildren().addAll(heading, result);
        return box;
    }
}
