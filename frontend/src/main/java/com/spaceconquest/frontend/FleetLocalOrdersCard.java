package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.MoveFleetLocalCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.CheckBox;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.util.StringConverter;

/** Local travel controls for one fleet card. */
final class FleetLocalOrdersCard {
    private FleetLocalOrdersCard() {}

    static HBox create(GameState snapshot, Fleet fleet, HumanController controller, Label feedback) {
        ComboBox<FleetLocation.Site> sites = new ComboBox<>();
        sites.setId("fleet-local-destination");
        addKnownSites(snapshot, fleet, sites);
        sites.getItems().add(FleetLocation.Site.deepSpace());
        sites.getItems().add(FleetLocation.Site.deepSpace(fleet.currentSystemId() + "_star"));
        addMegastructureSites(snapshot, fleet, sites);
        sites.setConverter(siteConverter(snapshot, fleet));
        if (!sites.getItems().isEmpty()) sites.setValue(sites.getItems().getFirst());
        CheckBox emergency = new CheckBox(LocalizationCatalog.text("ui.fleet.local_orders.emergency"));
        Label fuelPreview = new Label();
        fuelPreview.setWrapText(true);
        Button move = new Button(LocalizationCatalog.text("ui.fleet.local_orders.move"));
        Runnable refresh = () -> OrbitalTravelCard.refresh(fuelPreview, move, snapshot, fleet,
                sites.getValue(), emergency.isSelected());
        sites.valueProperty().addListener((observable, old, selected) -> refresh.run());
        emergency.selectedProperty().addListener((observable, old, selected) -> refresh.run());
        refresh.run();
        move.setOnAction(event -> stageMove(snapshot, sites, emergency, controller, feedback, fleet));
        sites.setPromptText(LocalizationCatalog.text("ui.fleet.local_orders.destination_prompt"));
        return new HBox(8, new Label(LocalizationCatalog.text("ui.fleet.local_orders.destination")), sites, move, emergency, fuelPreview);
    }

    private static void addKnownSites(GameState state, Fleet fleet, ComboBox<FleetLocation.Site> sites) {
        if (state == null) return;
        state.solarSystems().stream().filter(system -> system.id().equals(fleet.currentSystemId()))
                .findFirst().ifPresent(system -> system.planets().forEach(planet -> {
                    sites.getItems().add(FleetLocation.Site.surface(planet.id()));
                    sites.getItems().add(FleetLocation.Site.orbit(planet.id(), 500));
                    planet.moons().forEach(moon -> {
                        sites.getItems().add(FleetLocation.Site.surface(moon.id()));
                        sites.getItems().add(FleetLocation.Site.orbit(moon.id()));
                    });
                }));
        state.solarSystems().stream().filter(system -> system.id().equals(fleet.currentSystemId()))
                .flatMap(system -> system.asteroidBelts().stream()).filter(belt -> belt.distanceKm() != null)
                .map(belt -> FleetLocation.Site.deepSpace(belt.id())).forEach(sites.getItems()::add);
        state.orbitalStations().stream().filter(station -> station.systemId().equals(fleet.currentSystemId()))
                .map(station -> FleetLocation.Site.docked(station.id())).forEach(sites.getItems()::add);
    }

    private static void addMegastructureSites(GameState state, Fleet fleet, ComboBox<FleetLocation.Site> sites) {
        if (state == null) return;
        state.megastructures().stream().filter(mega -> fleet.currentSystemId().equals(mega.systemId()))
                .map(mega -> FleetLocation.Site.deepSpace(mega.targetCelestialId()))
                .filter(site -> !sites.getItems().contains(site)).forEach(sites.getItems()::add);
    }

    private static StringConverter<FleetLocation.Site> siteConverter(GameState state, Fleet fleet) {
        return new StringConverter<>() {
            @Override public String toString(FleetLocation.Site site) {
                if (site == null) return "";
                if (site.kind() == FleetLocation.Kind.DEEP_SPACE && state != null) {
                    String belt = state.solarSystems().stream().filter(system -> system.id().equals(fleet.currentSystemId()))
                            .flatMap(system -> system.asteroidBelts().stream()).filter(item -> item.id().equals(site.entityId()))
                            .map(item -> LocalizationCatalog.format("ui.fleet.local_orders.asteroid_belt",
                                    AsteroidBeltDisplayNames.name(item),
                                    item.distanceKm() / com.spaceconquest.engine.SolarRadiation.AU_KM)).findFirst().orElse(null);
                    if (belt != null) return belt;
                    if (FleetLocation.Site.deepSpace().equals(site)) return LocalizationCatalog.text("ui.fleet.local_orders.deep_space");
                    if ((fleet.currentSystemId() + "_star").equals(site.entityId())) return LocalizationCatalog.text("ui.fleet.local_orders.stellar_orbit");
                }
                return FleetDisplayNames.site(state, site);
            }
            @Override public FleetLocation.Site fromString(String value) { return null; }
        };
    }

    private static void stageMove(GameState snapshot, ComboBox<FleetLocation.Site> sites, CheckBox emergency,
                                  HumanController controller, Label feedback, Fleet fleet) {
        if (controller == null || sites.getValue() == null) return;
        FleetLocation.Site site = sites.getValue();
        controller.stageCommand(new MoveFleetLocalCommand(fleet.id(), site.kind(), site.entityId(),
                emergency.isSelected(), site.parkingAltitudeKm()));
        feedback.setText(LocalizationCatalog.format("ui.fleet.local_orders.queued", FleetDisplayNames.site(snapshot, site)));
        feedback.setTextFill(Color.LIGHTGREEN);
    }
}
