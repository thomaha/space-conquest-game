package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.MoveIndependentShipCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.IndependentShip;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.util.StringConverter;

/** Cross-system order controls for one independent ship. */
final class IndependentShipInterstellarOrdersCard {
    private IndependentShipInterstellarOrdersCard() {}

    static HBox create(GameState state, IndependentShip ship, HumanController controller, Label feedback) {
        ComboBox<String> destination = new ComboBox<>();
        if (state != null) state.solarSystems().stream().map(system -> system.id())
                .filter(id -> !id.equals(ship.systemId())).forEach(destination.getItems()::add);
        destination.setConverter(new StringConverter<>() {
            @Override public String toString(String id) { return FleetDisplayNames.system(state, id); }
            @Override public String fromString(String name) { return null; }
        });
        if (!destination.getItems().isEmpty()) destination.setValue(destination.getItems().getFirst());
        CheckBox emergency = new CheckBox(LocalizationCatalog.text("ui.fleet.local_orders.emergency"));
        Button move = new Button(LocalizationCatalog.text("ui.fleets.independent_interstellar.move"));
        move.disableProperty().bind(destination.valueProperty().isNull());
        move.setOnAction(event -> stage(state, ship, destination.getValue(), emergency.isSelected(), controller, feedback));
        destination.setPromptText(LocalizationCatalog.text("ui.fleets.independent_interstellar.destination_prompt"));
        return new HBox(8, new Label(LocalizationCatalog.text("ui.fleets.independent_interstellar.destination")), destination, emergency, move);
    }

    private static void stage(GameState state, IndependentShip ship, String destination, boolean emergency,
                              HumanController controller, Label feedback) {
        if (controller == null || destination == null) return;
        var command = new MoveIndependentShipCommand(ship.ownerEntityId(), ship.id(), destination, emergency);
        if (!command.validate(state)) {
            feedback.setText(LocalizationCatalog.format("ui.fleets.independent_interstellar.unavailable",
                    FleetDisplayNames.ship(state, ship.ship().id())));
            feedback.setTextFill(Color.SALMON);
            return;
        }
        controller.stageCommand(command);
        feedback.setText(LocalizationCatalog.format("ui.fleets.independent_interstellar.queued",
                FleetDisplayNames.ship(state, ship.ship().id()), FleetDisplayNames.system(state, destination)));
        feedback.setTextFill(Color.LIGHTGREEN);
    }
}
