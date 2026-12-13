package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.TransferShipSuppliesCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.PropulsionCatalog;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipSupplyTransfer;
import com.spaceconquest.engine.ship.ShipSupplyCatalog;
import com.spaceconquest.engine.ship.ShipCargoAvailability;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import java.util.ArrayList;
import java.util.List;

/** Emergency supply controls built from the current immutable snapshot. */
final class ShipSupplyTransferCard {
    record Supply(ShipSupplyTransfer.Destination destination, String id, String label) {
        @Override public String toString() { return label; }
    }
    private ShipSupplyTransferCard() {}

    static String label(ShipDesign design, ShipSupplyTransfer.Destination destination, String supplyId) {
        if (destination == ShipSupplyTransfer.Destination.CARGO_HOLD)
            return LocalizationCatalog.format("ui.ship_supply.cargo_hold", MaterialDisplayNames.name(supplyId));
        if (destination == ShipSupplyTransfer.Destination.SUPPLY_STORAGE)
            return LocalizationCatalog.format("ui.ship_supply.internal_store", MaterialDisplayNames.name(supplyId));
        return supplies(design).stream().filter(item -> item.destination() == destination && item.id().equals(supplyId))
                .map(Supply::label).findFirst().orElse(MaterialDisplayNames.name(supplyId));
    }

    static VBox create(GameState state, Fleet fleet, ShipInstance receiver, ShipDesign design,
                       HumanController controller, Label feedback) {
        VBox box = new VBox(5);
        if (controller == null || design == null) return box;
        ComboBox<String> donor = new ComboBox<>();
        donor.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return FleetDisplayNames.ship(state, id); }
            @Override public String fromString(String name) { return donorFleets(state).stream().flatMap(item -> item.ships().stream())
                    .filter(ship -> FleetDisplayNames.ship(state, ship.id()).equals(name)).map(ShipInstance::id).findFirst().orElse(null); }
        });
        donorFleets(state).stream().filter(item -> ShipSupplyTransfer.coLocated(item, fleet))
                .flatMap(item -> item.ships().stream())
                .filter(ship -> ship.ownerEntityId().equals(receiver.ownerEntityId())
                        && (!ship.id().equals(receiver.id())
                        || ShipSupplyCatalog.transferKgPerHour(design) > 0
                        && ShipSupplyCatalog.totalCapacity(design) > 0
                        || PropulsionCatalog.mainDrive(design.equippedModuleIds()) != null
                        || design.powerProfile() != null))
                .map(ShipInstance::id).sorted().forEach(donor.getItems()::add);
        if (donor.getItems().isEmpty()) return box;
        donor.setValue(donor.getItems().getFirst());
        ComboBox<Supply> supply = new ComboBox<>();
        ComboBox<ShipSupplyTransfer.Source> source = new ComboBox<>();
        source.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(ShipSupplyTransfer.Source value) {
                return value == null ? "" : LocalizationCatalog.text("ui.ship_supply.source." + value.name().toLowerCase(java.util.Locale.ROOT));
            }
            @Override public ShipSupplyTransfer.Source fromString(String value) { return null; }
        });
        source.getItems().addAll(ShipSupplyTransfer.Source.values());
        source.setValue(ShipSupplyTransfer.Source.CARGO);
        refreshSupplies(state, design, donor, supply, source, receiver.id());
        if (supply.getItems().isEmpty()) return box;
        Spinner<Double> quantity = new Spinner<>(.001, 1e9, 1, 1);
        quantity.setEditable(true);
        Button transfer = new Button(LocalizationCatalog.text("ui.ship_supply.transfer"));
        donor.valueProperty().addListener((observable, old, selected) ->
                refreshSupplies(state, design, donor, supply, source, receiver.id()));
        source.valueProperty().addListener((observable, old, selected) ->
                refreshSupplies(state, design, donor, supply, source, receiver.id()));
        transfer.setOnAction(event -> {
            Supply selected = supply.getValue();
            if (selected == null) return;
            var command = new TransferShipSuppliesCommand(donor.getValue(), receiver.id(), source.getValue(),
                    selected.destination(), selected.id(), quantity.getValue());
            if (!command.validate(state)) {
                feedback.setText(LocalizationCatalog.text("ui.ship_supply.invalid_transfer"));
                return;
            }
            controller.stageCommand(command);
            transfer.setDisable(true);
            feedback.setText(LocalizationCatalog.format("ui.ship_supply.queued",
                    FleetDisplayNames.ship(state, receiver.id())));
        });
        box.getChildren().addAll(new Label(LocalizationCatalog.text("ui.ship_supply.instructions")),
                new HBox(6, donor, supply), new HBox(6, source, quantity, transfer));
        return box;
    }

    private static void refreshSupplies(GameState state, ShipDesign design, ComboBox<String> donor,
                                        ComboBox<Supply> supply, ComboBox<ShipSupplyTransfer.Source> source,
                                        String receiverId) {
        Supply prior = supply.getValue();
        var donorShip = donorFleets(state).stream().flatMap(item -> item.ships().stream())
                .filter(ship -> ship.id().equals(donor.getValue())).findFirst().orElse(null);
        List<Supply> choices = new ArrayList<>(supplies(design));
        if (source.getValue() == ShipSupplyTransfer.Source.CARGO && donorShip != null) {
            var availableCargo = ShipCargoAvailability.ownerCargoKg(state, donorShip);
            availableCargo.entrySet().stream().filter(entry -> entry.getValue() > 1e-9
                            && !donorShip.id().equals(receiverId))
                    .sorted(java.util.Map.Entry.comparingByKey()).forEach(entry -> choices.add(new Supply(
                            ShipSupplyTransfer.Destination.CARGO_HOLD, entry.getKey(),
                            LocalizationCatalog.format("ui.ship_supply.cargo_hold", MaterialDisplayNames.name(entry.getKey())))));
            if (ShipSupplyCatalog.transferKgPerHour(design) > 0)
                availableCargo.entrySet().stream().filter(entry -> entry.getValue() > 1e-9
                        && ShipSupplyCatalog.capacity(design, entry.getKey()) > 0)
                        .sorted(java.util.Map.Entry.comparingByKey()).forEach(entry -> choices.add(new Supply(
                                ShipSupplyTransfer.Destination.SUPPLY_STORAGE, entry.getKey(),
                                LocalizationCatalog.format("ui.ship_supply.internal_store", MaterialDisplayNames.name(entry.getKey())))));
        }
        supply.getItems().setAll(choices);
        supply.setValue(choices.stream().filter(item -> prior != null && item.destination() == prior.destination()
                && item.id().equals(prior.id())).findFirst().orElse(choices.isEmpty() ? null : choices.getFirst()));
    }

    private static List<Fleet> donorFleets(GameState state) {
        var result = new ArrayList<>(state.fleets());
        state.independentShips().stream().map(com.spaceconquest.engine.ship.IndependentShip::asFleetProxy)
                .forEach(result::add);
        return result;
    }

    static List<Supply> supplies(ShipDesign design) {
        List<Supply> result = new ArrayList<>();
        var profile = design.powerProfile();
        if (profile != null) profile.fuels().entrySet().stream()
                .filter(entry -> entry.getValue().oxidizerId() == null ? profile.fissionKw() > 0 : profile.chemicalKw() > 0)
                .sorted(java.util.Map.Entry.comparingByKey()).forEach(entry -> result.add(new Supply(
                        ShipSupplyTransfer.Destination.ELECTRICAL_FUEL, entry.getKey(),
                        LocalizationCatalog.format("ui.ship_supply.electrical_fuel", MaterialDisplayNames.name(entry.getKey())))));
        var drive = PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive != null) {
            result.add(new Supply(ShipSupplyTransfer.Destination.PROPELLANT, drive.moduleId(),
                    LocalizationCatalog.format("ui.ship_supply.propellant", drive.propellantLabel())));
            PropulsionCatalog.reactorFuels(drive.moduleId(), design).stream().filter(fuel -> fuel.kgPerPropellantKg() > 0)
                    .forEach(fuel -> result.add(new Supply(ShipSupplyTransfer.Destination.DRIVE_REACTOR,
                            fuel.materialId(), LocalizationCatalog.format("ui.ship_supply.drive_reactor",
                                    MaterialDisplayNames.name(fuel.materialId())))));
        }
        return result;
    }
}
