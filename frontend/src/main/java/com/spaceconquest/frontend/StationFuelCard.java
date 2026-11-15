package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.RefuelShipFromStationCommand;
import com.spaceconquest.control.command.StoreShipFuelAtStationCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.PropulsionCatalog;
import com.spaceconquest.engine.ship.ShipInstance;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import java.util.Comparator;
import java.util.TreeSet;

/** Snapshot-driven stock transfer and ship refueling controls for orbital hangars. */
final class StationFuelCard {
    private record ShipChoice(String id, String name) { @Override public String toString() { return name; } }
    private record FuelChoice(String id, String name) { @Override public String toString() { return name; } }

    private StationFuelCard() {}

    static VBox create(GameState state, OrbitalStation station, String ownerId, HumanController controller) {
        if (state == null || station == null || ownerId == null || !ownerId.equals(station.ownerEntityId())
                || !station.isOperational() || station.fuelStorageCapacityKg() <= 0) return null;
        var card = new VBox(5);
        card.setId("station-fuel-" + station.id());
        AccessibleUi.apply(card);
        card.getChildren().add(new Label(LocalizationCatalog.format("ui.station_fuel.stock",
                station.storedFuelMassKg(), station.fuelStorageCapacityKg())));
        var dockedShips = java.util.stream.Stream.concat(state.fleets().stream(), state.independentShips().stream()
                        .map(com.spaceconquest.engine.ship.IndependentShip::asFleetProxy))
                .filter(fleet -> !fleet.hasInterstellarOrder()
                        && station.systemId().equals(fleet.currentSystemId())
                        && fleet.location().stationaryAt(FleetLocation.Site.docked(station.id())))
                .flatMap(fleet -> fleet.ships().stream()).filter(ship -> ownerId.equals(ship.ownerEntityId()))
                .sorted(Comparator.comparing(ShipInstance::id)).toList();
        if (dockedShips.isEmpty()) {
            card.getChildren().add(new Label(LocalizationCatalog.text("ui.station_fuel.no_docked_ships")));
            return card;
        }
        var ships = new ComboBox<ShipChoice>();
        ships.setId("station-fuel-ship-" + station.id());
        dockedShips.forEach(ship -> ships.getItems().add(new ShipChoice(ship.id(), FleetDisplayNames.ship(state, ship.id()))));
        ships.getSelectionModel().selectFirst();
        var fuels = new ComboBox<FuelChoice>();
        fuels.setId("station-fuel-resource-" + station.id());
        var fuelIds = new TreeSet<String>(station.storedFuelKg().keySet());
        dockedShips.forEach(ship -> ship.storedCargoKg().keySet().stream()
                .filter(StationFuelCard::isFuel).forEach(fuelIds::add));
        fuelIds.forEach(id -> fuels.getItems().add(new FuelChoice(id, MaterialDisplayNames.name(id))));
        if (!fuels.getItems().isEmpty()) fuels.getSelectionModel().selectFirst();
        var amount = new Spinner<Double>(new SpinnerValueFactory.DoubleSpinnerValueFactory(0.1, 1e9, 1000, 100));
        amount.setEditable(true);
        var store = new Button(LocalizationCatalog.text("ui.station_fuel.store"));
        store.setId("store-station-fuel-" + station.id());
        var refuel = new Button(LocalizationCatalog.text("ui.station_fuel.refuel"));
        refuel.setId("refuel-from-station-" + station.id());
        var feedback = new Label();
        Runnable refresh = () -> refresh(state, station, ownerId, controller, ships, fuels, amount, store, refuel);
        ships.valueProperty().addListener((obs, old, value) -> refresh.run());
        fuels.valueProperty().addListener((obs, old, value) -> refresh.run());
        amount.valueProperty().addListener((obs, old, value) -> refresh.run());
        store.setOnAction(event -> {
            var command = storeCommand(state, station, ownerId, ships, fuels, amount);
            if (command != null && controller != null) {
                controller.stageTrackedCommand(command).whenComplete((outcome, failure) -> Platform.runLater(() ->
                        feedback.setText(failure == null ? outcomeText("store", outcome.name())
                                : LocalizationCatalog.text("ui.station_fuel.store.failed"))));
                store.setDisable(true);
            }
        });
        refuel.setOnAction(event -> {
            var command = refuelCommand(state, station, ownerId, ships, amount);
            if (command != null && controller != null) {
                controller.stageTrackedCommand(command).whenComplete((outcome, failure) -> Platform.runLater(() ->
                        feedback.setText(failure == null ? outcomeText("refuel", outcome.name())
                                : LocalizationCatalog.text("ui.station_fuel.refuel.failed"))));
                refuel.setDisable(true);
            }
        });
        card.getChildren().addAll(new HBox(6, ships, fuels, amount, store, refuel), feedback);
        refresh.run();
        return card;
    }

    private static boolean isFuel(String id) {
        for (String driveId : PropulsionCatalog.availableMainDriveIds()) {
            var drive = PropulsionCatalog.drive(driveId);
            if (drive != null && (drive.propellantMaterials(1).containsKey(id)
                    || PropulsionCatalog.reactorFuel(driveId, id) != null)) return true;
        }
        return false;
    }

    private static String outcomeText(String action, String outcome) {
        String key = "ui.station_fuel." + action + "." + outcome.toLowerCase(java.util.Locale.ROOT);
        return LocalizationCatalog.text(key);
    }

    private static void refresh(GameState state, OrbitalStation station, String ownerId, HumanController controller,
                                ComboBox<ShipChoice> ships, ComboBox<FuelChoice> fuels, Spinner<Double> amount,
                                Button store, Button refuel) {
        var storeCommand = storeCommand(state, station, ownerId, ships, fuels, amount);
        var refuelCommand = refuelCommand(state, station, ownerId, ships, amount);
        store.setDisable(controller == null || storeCommand == null || !storeCommand.validate(state));
        refuel.setDisable(controller == null || refuelCommand == null || !refuelCommand.validate(state));
    }

    private static StoreShipFuelAtStationCommand storeCommand(GameState state, OrbitalStation station, String ownerId,
            ComboBox<ShipChoice> ships, ComboBox<FuelChoice> fuels, Spinner<Double> amount) {
        var ship = ships.getValue(); var fuel = fuels.getValue();
        return ship == null || fuel == null ? null : new StoreShipFuelAtStationCommand(ownerId,
                ship.id(), station.id(), fuel.id(), amount.getValue());
    }

    private static RefuelShipFromStationCommand refuelCommand(GameState state, OrbitalStation station, String ownerId,
            ComboBox<ShipChoice> ships, Spinner<Double> amount) {
        var ship = ships.getValue();
        return ship == null ? null : new RefuelShipFromStationCommand(ownerId,
                ship.id(), station.id(), amount.getValue());
    }
}
