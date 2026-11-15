package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.LoadShipFromMiningStationCommand;
import com.spaceconquest.control.command.UnloadShipToMiningStationCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipInstance;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.Comparator;
import java.util.TreeSet;

/** Snapshot-driven cargo controls for a docked freighter at a configured mining station. */
final class AsteroidMiningStationCargoCard {
    private record ShipChoice(String id, String label) {
        @Override public String toString() { return label; }
    }
    private record ResourceChoice(String id) {
        @Override public String toString() { return MaterialDisplayNames.name(id); }
    }

    private AsteroidMiningStationCargoCard() {}

    static VBox create(GameState state, OrbitalStation station, String ownerId, HumanController controller) {
        if (state == null || station == null || ownerId == null || !ownerId.equals(station.ownerEntityId())
                || !station.isOperational() || !station.hasModuleType(StationModule.TYPE_LOGISTICS)
                || station.cargoCapacityKg() <= 0)
            return null;
        var card = new VBox(5);
        card.setId("asteroid-mining-station-cargo-" + station.id());
        AccessibleUi.apply(card);
        card.getChildren().add(new Label(LocalizationCatalog.format("ui.asteroid_station_cargo.storage_used",
                String.format(java.util.Locale.getDefault(), "%,.0f", station.storedCargoMassKg()),
                String.format(java.util.Locale.getDefault(), "%,.0f", station.cargoCapacityKg()))));
        var dockedShips = java.util.stream.Stream.concat(state.fleets().stream(), state.independentShips().stream()
                        .map(com.spaceconquest.engine.ship.IndependentShip::asFleetProxy))
                .filter(fleet -> !fleet.hasInterstellarOrder()
                        && station.systemId().equals(fleet.currentSystemId())
                        && fleet.location().stationaryAt(FleetLocation.Site.docked(station.id())))
                .flatMap(fleet -> fleet.ships().stream()).filter(ship -> ownerId.equals(ship.ownerEntityId()))
                .sorted(Comparator.comparing(ShipInstance::id)).toList();
        if (dockedShips.isEmpty()) {
            card.getChildren().add(new Label(LocalizationCatalog.text("ui.asteroid_station_cargo.dock_freighter")));
            return card;
        }
        var ships = new ComboBox<ShipChoice>();
        ships.setId("mining-station-cargo-ship-" + station.id());
        dockedShips.forEach(ship -> ships.getItems().add(new ShipChoice(ship.id(), FleetDisplayNames.ship(state, ship.id()))));
        ships.getSelectionModel().selectFirst();
        var resources = new ComboBox<ResourceChoice>();
        resources.setId("mining-station-cargo-resource-" + station.id());
        var localDepositIds = state.geologicalDeposits().stream()
                .filter(deposit -> station.systemId().equals(
                        ConstructionMaterials.systemForBody(state, deposit.planetId())))
                .map(com.spaceconquest.engine.industry.GeologicalDeposit::id).collect(java.util.stream.Collectors.toSet());
        var materials = new TreeSet<String>();
        station.storedOreInventory().lots().stream().filter(lot -> localDepositIds.contains(lot.originId()))
                .map(com.spaceconquest.engine.industry.OreLot::materialId).forEach(materials::add);
        dockedShips.stream().flatMap(ship -> ship.oreInventory().lots().stream())
                .filter(lot -> localDepositIds.contains(lot.originId()))
                .map(com.spaceconquest.engine.industry.OreLot::materialId).forEach(materials::add);
        materials.forEach(material -> resources.getItems().add(new ResourceChoice(material)));
        if (!resources.getItems().isEmpty()) resources.getSelectionModel().selectFirst();
        var amount = new Spinner<Double>(new SpinnerValueFactory.DoubleSpinnerValueFactory(0.1, 1e9, 1000, 100));
        amount.setEditable(true);
        var unload = new Button(LocalizationCatalog.text("ui.asteroid_station_cargo.unload_button"));
        unload.setId("unload-mining-station-ore-" + station.id());
        var load = new Button(LocalizationCatalog.text("ui.asteroid_station_cargo.load_button"));
        load.setId("load-mining-station-ore-" + station.id());
        var feedback = new Label();
        Runnable refresh = () -> refresh(state, station, ownerId, controller, ships, resources, amount, unload, load);
        ships.valueProperty().addListener((obs, old, value) -> refresh.run());
        resources.valueProperty().addListener((obs, old, value) -> refresh.run());
        amount.valueProperty().addListener((obs, old, value) -> refresh.run());
        unload.setOnAction(event -> {
            var command = command(state, station, ownerId, ships, resources, amount, false);
            if (command instanceof UnloadShipToMiningStationCommand transfer && controller != null) {
                controller.stageTrackedCommand(transfer).whenComplete((outcome, failure) -> Platform.runLater(() ->
                        feedback.setText(failure == null ? LocalizationCatalog.format(
                                "ui.asteroid_station_cargo.unload_result", commandOutcome(outcome))
                                : LocalizationCatalog.text("ui.asteroid_station_cargo.unload_failed"))));
                unload.setDisable(true);
            }
        });
        load.setOnAction(event -> {
            var command = command(state, station, ownerId, ships, resources, amount, true);
            if (command instanceof LoadShipFromMiningStationCommand transfer && controller != null) {
                controller.stageTrackedCommand(transfer).whenComplete((outcome, failure) -> Platform.runLater(() ->
                        feedback.setText(failure == null ? LocalizationCatalog.format(
                                "ui.asteroid_station_cargo.load_result", commandOutcome(outcome))
                                : LocalizationCatalog.text("ui.asteroid_station_cargo.load_failed"))));
                load.setDisable(true);
            }
        });
        card.getChildren().addAll(new HBox(6, ships, resources, amount, unload, load), feedback);
        refresh.run();
        return card;
    }

    private static void refresh(GameState state, OrbitalStation station, String ownerId,
                                HumanController controller, ComboBox<ShipChoice> ships,
                                ComboBox<ResourceChoice> resources, Spinner<Double> amount,
                                Button unload, Button load) {
        unload.setDisable(controller == null || command(state, station, ownerId, ships, resources, amount, false) == null
                || !command(state, station, ownerId, ships, resources, amount, false).validate(state));
        load.setDisable(controller == null || command(state, station, ownerId, ships, resources, amount, true) == null
                || !command(state, station, ownerId, ships, resources, amount, true).validate(state));
    }

    private static com.spaceconquest.control.command.GameCommand command(GameState state, OrbitalStation station,
            String ownerId, ComboBox<ShipChoice> ships, ComboBox<ResourceChoice> resources,
            Spinner<Double> amount, boolean load) {
        var ship = ships.getValue();
        var resource = resources.getValue();
        if (ship == null || resource == null) return null;
        return load ? new LoadShipFromMiningStationCommand(ownerId, ship.id(), station.id(),
                resource.id(), amount.getValue())
                : new UnloadShipToMiningStationCommand(ownerId, ship.id(), station.id(),
                resource.id(), amount.getValue());
    }

    private static String commandOutcome(com.spaceconquest.control.command.CommandOutcome outcome) {
        return LocalizationCatalog.text(switch (outcome) {
            case EXECUTED -> "ui.command.outcome.executed";
            case REJECTED -> "ui.command.outcome.rejected";
            case CANCELLED -> "ui.command.outcome.cancelled";
        });
    }
}
