package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.MoveIndependentShipLocalCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.IndependentShip;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.util.StringConverter;

/** Local travel controls for a saved independent ship. */
final class IndependentShipLocalOrdersCard {
    private IndependentShipLocalOrdersCard() {}

    static HBox create(GameState state, IndependentShip ship, HumanController controller, Label feedback) {
        ComboBox<FleetLocation.Site> destination = new ComboBox<>();
        destination.getItems().addAll(sites(state, ship));
        destination.setConverter(new StringConverter<>() {
            @Override public String toString(FleetLocation.Site site) {
                return FleetDisplayNames.site(state, site);
            }
            @Override public FleetLocation.Site fromString(String value) { return null; }
        });
        destination.getItems().stream().filter(site -> !site.equals(ship.location().current()))
                .findFirst().ifPresent(destination::setValue);
        CheckBox emergency = new CheckBox(LocalizationCatalog.text("ui.fleet.local_orders.emergency"));
        Button move = new Button(LocalizationCatalog.text("ui.fleet.local_orders.move"));
        move.disableProperty().bind(destination.valueProperty().isNull());
        move.setOnAction(event -> stage(state, ship, destination.getValue(), emergency.isSelected(), controller, feedback));
        destination.setPromptText(LocalizationCatalog.text("ui.fleet.local_orders.destination_prompt"));
        return new HBox(8, new Label(LocalizationCatalog.text("ui.fleet.local_orders.independent_destination")), destination, emergency, move);
    }

    private static java.util.List<FleetLocation.Site> sites(GameState state, IndependentShip ship) {
        var result = new java.util.ArrayList<FleetLocation.Site>();
        if (state == null) return result;
        state.solarSystems().stream().filter(system -> system.id().equals(ship.systemId())).findFirst()
                .ifPresent(system -> system.planets().forEach(planet -> {
                    result.add(FleetLocation.Site.surface(planet.id()));
                    result.add(FleetLocation.Site.orbit(planet.id(), 500));
                    planet.moons().forEach(moon -> {
                        result.add(FleetLocation.Site.surface(moon.id()));
                        result.add(FleetLocation.Site.orbit(moon.id()));
                    });
                }));
        state.solarSystems().stream().filter(system -> system.id().equals(ship.systemId()))
                .flatMap(system -> system.asteroidBelts().stream()).filter(belt -> belt.distanceKm() != null)
                .map(belt -> FleetLocation.Site.deepSpace(belt.id())).forEach(result::add);
        state.orbitalStations().stream().filter(station -> station.systemId().equals(ship.systemId()))
                .map(station -> FleetLocation.Site.docked(station.id())).forEach(result::add);
        result.add(FleetLocation.Site.deepSpace());
        result.add(FleetLocation.Site.deepSpace(ship.systemId() + "_star"));
        return result.stream().distinct().toList();
    }

    private static void stage(GameState state, IndependentShip ship, FleetLocation.Site site, boolean emergency,
                              HumanController controller, Label feedback) {
        if (controller == null || site == null) return;
        var command = new MoveIndependentShipLocalCommand(ship.ownerEntityId(), ship.id(), site.kind(),
                site.entityId(), emergency, site.parkingAltitudeKm());
        if (!command.validate(state)) {
            feedback.setText(LocalizationCatalog.format("ui.fleet.local_orders.unavailable",
                    FleetDisplayNames.ship(state, ship.ship().id())));
            feedback.setTextFill(Color.SALMON);
            return;
        }
        controller.stageCommand(command);
        feedback.setText(LocalizationCatalog.format("ui.fleet.local_orders.ship_queued",
                FleetDisplayNames.ship(state, ship.ship().id()), FleetDisplayNames.site(state, site)));
        feedback.setTextFill(Color.LIGHTGREEN);
    }
}
