package com.spaceconquest.frontend;

import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.LoadConstructorBacklogCargoCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetPositioning;
import com.spaceconquest.engine.ship.FleetSupplySimulation;
import com.spaceconquest.engine.ship.ShipCapabilities;
import javafx.scene.control.Label;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/** Displays constructor stock that the completed site has not yet been able to store. */
final class ConstructionBacklogDisplay {
    private record ShipChoice(String id, String label) {
        @Override public String toString() { return label; }
    }
    private record StockChoice(String materialId, LoadConstructorBacklogCargoCommand.StockKind kind,
                               String label) {
        @Override public String toString() { return label; }
    }

    private ConstructionBacklogDisplay() { }

    static VBox create(ConstructionDeploymentProject project) {
        if (project == null || !project.isCompleted()) return null;
        double usable = mass(project.stagedMaterialsKg());
        double recyclable = mass(project.recyclableMaterialsKg());
        double assayedOre = project.recoveredOreInventory().lots().stream()
                .mapToDouble(com.spaceconquest.engine.industry.OreLot::massKg).sum();
        if (usable + recyclable <= 1e-6 && assayedOre <= 1e-6) return null;

        var section = new VBox(3);
        section.setId("construction-recovery-backlog");
        section.getChildren().add(label(LocalizationCatalog.text("ui.construction.backlog.heading"),
                "construction-backlog-heading"));
        if (usable > 1e-6) section.getChildren().add(label(
                LocalizationCatalog.format("ui.construction.backlog.usable", kg(usable)),
                "construction-backlog-usable"));
        if (recyclable > 1e-6) section.getChildren().add(label(
                LocalizationCatalog.format("ui.construction.backlog.recyclable", kg(recyclable)),
                "construction-backlog-recyclable"));
        if (assayedOre > 1e-6) section.getChildren().add(label(
                LocalizationCatalog.format("ui.construction.backlog.assayed_ore", kg(assayedOre)),
                "construction-backlog-assayed-ore"));
        AccessibleUi.apply(section);
        return section;
    }

    static VBox create(GameState state, ConstructionDeploymentProject project, String ownerId,
            Supplier<GameState> current, HumanController controller, Label feedback) {
        VBox section = create(project);
        if (section == null || state == null || ownerId == null) return section;
        var ships = new ComboBox<ShipChoice>();
        ships.setId("construction-backlog-ship");
        state.fleets().stream().filter(fleet -> ownerId.equals(fleet.ownerEntityId())
                        && FleetPositioning.atSpaceConstructionSite(state, fleet, project.targetSystemId(),
                        project.targetCelestialId()))
                .flatMap(fleet -> fleet.ships().stream()).filter(ship -> ownerId.equals(ship.ownerEntityId()))
                .filter(ship -> ShipCapabilities.cargo(FleetSupplySimulation.design(state, ship)))
                .map(ship -> new ShipChoice(ship.id(), FleetDisplayNames.ship(state, ship.id())))
                .forEach(ships.getItems()::add);
        state.independentShips().stream().filter(ship -> ownerId.equals(ship.ownerEntityId())
                        && FleetPositioning.atSpaceConstructionSite(state, ship.asFleetProxy(),
                        project.targetSystemId(), project.targetCelestialId()))
                .filter(ship -> ShipCapabilities.cargo(FleetSupplySimulation.design(state, ship.ship())))
                .map(ship -> new ShipChoice(ship.id(), FleetDisplayNames.ship(state, ship.id())))
                .forEach(ships.getItems()::add);
        if (!ships.getItems().isEmpty()) ships.getSelectionModel().selectFirst();
        var stock = new ComboBox<StockChoice>();
        stock.setId("construction-backlog-stock");
        project.stagedMaterialsKg().keySet().stream().sorted().forEach(material -> stock.getItems().add(
                new StockChoice(material, LoadConstructorBacklogCargoCommand.StockKind.USABLE,
                        MaterialDisplayNames.name(material) + " — "
                                + LocalizationCatalog.text("ui.construction.backlog.usable_short"))));
        project.recyclableMaterialsKg().keySet().stream().sorted().forEach(material -> stock.getItems().add(
                new StockChoice(material, LoadConstructorBacklogCargoCommand.StockKind.RECYCLABLE,
                        MaterialDisplayNames.name(material) + " — "
                                + LocalizationCatalog.text("ui.construction.backlog.recyclable_short"))));
        if (!stock.getItems().isEmpty()) stock.getSelectionModel().selectFirst();
        var quantity = new Spinner<Double>();
        quantity.setId("construction-backlog-quantity");
        var quantityFactory = new SpinnerValueFactory.DoubleSpinnerValueFactory(0, 1.0e12, 1, 1);
        quantity.setValueFactory(quantityFactory);
        quantity.setEditable(true);
        var transferCapacity = label("", "construction-backlog-transfer-capacity");
        var load = new Button(LocalizationCatalog.text("ui.construction.backlog.load_button"));
        load.setId("construction-backlog-load");
        Runnable refresh = () -> {
            ShipChoice shipChoice = ships.getValue();
            StockChoice stockChoice = stock.getValue();
            double amount = quantity.getValue() == null ? 0 : quantity.getValue();
            double available = stockChoice == null ? 0 : stockMass(project, stockChoice);
            double freeCargo = shipChoice == null ? 0 : freeCargoKg(state, shipChoice.id());
            double maximumTransfer = Math.min(available, freeCargo);
            quantityFactory.setMax(maximumTransfer);
            if (maximumTransfer >= quantityFactory.getMin() && quantity.getValue() > maximumTransfer)
                quantity.getValueFactory().setValue(maximumTransfer);
            transferCapacity.setText(LocalizationCatalog.format(
                    "ui.construction.backlog.transfer_capacity", kg(available), kg(freeCargo)));
            var command = shipChoice == null || stockChoice == null ? null
                    : new LoadConstructorBacklogCargoCommand(ownerId, project.projectId(), shipChoice.id(),
                    stockChoice.materialId(), stockChoice.kind(), amount);
            load.setDisable(controller == null || current == null || current.get() != state || command == null
                    || !command.validate(state));
        };
        ships.valueProperty().addListener((obs, old, value) -> refresh.run());
        stock.valueProperty().addListener((obs, old, value) -> refresh.run());
        quantity.valueProperty().addListener((obs, old, value) -> refresh.run());
        load.setOnAction(event -> {
            StockChoice selectedStock = stock.getValue();
            ShipChoice selectedShip = ships.getValue();
            if (selectedStock == null || selectedShip == null || controller == null || current == null
                    || current.get() != state) return;
            controller.stageCommand(new LoadConstructorBacklogCargoCommand(ownerId, project.projectId(),
                    selectedShip.id(), selectedStock.materialId(), selectedStock.kind(), quantity.getValue()));
            if (feedback != null) feedback.setText(LocalizationCatalog.text("ui.construction.backlog.load_queued"));
            load.setDisable(true);
        });
        refresh.run();
        section.getChildren().addAll(label(LocalizationCatalog.text("ui.construction.backlog.transport_help"),
                        "construction-backlog-transport-help"), ships, stock, transferCapacity,
                new HBox(6, quantity, load));
        if (ships.getItems().isEmpty()) section.getChildren().add(label(
                LocalizationCatalog.text("ui.construction.backlog.no_ship"), "construction-backlog-no-ship"));
        return section;
    }

    private static Label label(String text, String id) {
        var label = new Label(text);
        label.setId(id);
        return label;
    }

    private static double mass(Map<String, Double> stock) {
        return stock.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private static double stockMass(ConstructionDeploymentProject project, StockChoice choice) {
        Map<String, Double> stock = choice.kind() == LoadConstructorBacklogCargoCommand.StockKind.USABLE
                ? project.stagedMaterialsKg() : project.recyclableMaterialsKg();
        return stock.getOrDefault(choice.materialId(), 0.0);
    }

    private static double freeCargoKg(GameState state, String shipId) {
        var ship = state.fleets().stream().flatMap(fleet -> fleet.ships().stream())
                .filter(item -> shipId.equals(item.id())).findFirst()
                .orElseGet(() -> state.independentShips().stream().filter(item -> shipId.equals(item.id()))
                        .map(item -> item.ship()).findFirst().orElse(null));
        var design = ship == null ? null : FleetSupplySimulation.design(state, ship);
        if (design == null) return 0;
        double used = ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + ship.passengerCount() * 80.0;
        return Math.max(0, design.maxCargoMassKg() - used);
    }

    private static String kg(double value) {
        return String.format(Locale.getDefault(), "%,.0f", value);
    }
}
