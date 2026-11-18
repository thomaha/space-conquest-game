package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.LoadDockedCargoCommand;
import com.spaceconquest.control.command.LoadOrbitalCargoCommand;
import com.spaceconquest.control.command.LoadSurfaceCargoCommand;
import com.spaceconquest.control.command.LoadShipCargoFromStationCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/** Loads cargo from station stock or buys it from a local commercial hub. */
final class ShipCargoPickupCard {
    private ShipCargoPickupCard() {}

    static VBox create(GameState state, ShipInstance ship, FleetLocation location,
                       HumanController controller, Label feedback) {
        var card = new VBox(4);
        if (state == null || ship == null || location == null || location.inTransit()) return card;
        FleetLocation.Kind kind = location.current().kind();
        if (kind != FleetLocation.Kind.DOCKED && kind != FleetLocation.Kind.SURFACE
                && kind != FleetLocation.Kind.ORBIT) return card;
        String siteId = location.current().entityId();
        OrbitalStation station = kind == FleetLocation.Kind.DOCKED ? state.orbitalStations().stream()
                .filter(item -> item.id().equals(siteId))
                .filter(OrbitalStation::isOperational)
                .findFirst().orElse(null) : null;
        ShipDesign design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId()))
                .findFirst().orElse(null);
        if (design == null) return card;
        double cargoMass = ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + ship.passengerCount() * 80.0;
        double freeCapacity = design.maxCargoMassKg() - cargoMass;
        if (freeCapacity < .001) return card;
        if (station != null && station.cargoCapacityKg() > 0
                && station.ownerEntityId().equals(ship.ownerEntityId()))
            addStationStockControls(card, state, station, ship, controller, feedback, freeCapacity);
        var market = marketPurchase(state, ship, location, controller, feedback, freeCapacity);
        if (!market.getChildren().isEmpty()) card.getChildren().add(market);
        return card;
    }

    private static void addStationStockControls(VBox card, GameState state, OrbitalStation station, ShipInstance ship,
                                                HumanController controller, Label feedback, double freeCapacity) {
        var materials = new ComboBox<String>();
        materials.setId("station-cargo-material-" + ship.id());
        materials.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return MaterialDisplayNames.name(id); }
            @Override public String fromString(String name) { return materials.getItems().stream()
                    .filter(id -> MaterialDisplayNames.name(id).equals(name)).findFirst().orElse(null); }
        });
        station.storedCargoKg().entrySet().stream().filter(entry -> entry.getValue() >= .001)
                .map(java.util.Map.Entry::getKey).sorted().forEach(materials.getItems()::add);
        if (materials.getItems().isEmpty()) return;
        materials.setValue(materials.getItems().getFirst());
        double maximum = Math.min(freeCapacity, station.storedCargoKg().get(materials.getValue()));
        var quantity = new Spinner<Double>(.001, maximum, Math.min(100, maximum), .1);
        quantity.setId("station-cargo-quantity-" + ship.id());
        quantity.setEditable(true);
        Button load = new Button(LocalizationCatalog.text("ui.ship_cargo.load_from_station"));
        load.setId("load-cargo-from-station-" + ship.id());
        load.setDisable(controller == null);
        materials.valueProperty().addListener((observable, old, selected) -> {
            if (selected == null) return;
            double updatedMaximum = Math.min(freeCapacity, station.storedCargoKg().getOrDefault(selected, 0.0));
            ((javafx.scene.control.SpinnerValueFactory.DoubleSpinnerValueFactory)
                    quantity.getValueFactory()).setMax(updatedMaximum);
            if (quantity.getValue() > updatedMaximum) quantity.getValueFactory().setValue(updatedMaximum);
        });
        load.setOnAction(event -> {
            var command = new LoadShipCargoFromStationCommand(ship.id(), station.id(), materials.getValue(), quantity.getValue());
            if (!command.validate(state)) {
                feedback.setText(LocalizationCatalog.text("ui.ship_cargo.load_unavailable"));
                return;
            }
            controller.stageCommand(command);
            load.setDisable(true);
            feedback.setText(LocalizationCatalog.format("ui.ship_cargo.load_queued",
                    MaterialDisplayNames.name(materials.getValue()), quantity.getValue()));
        });
        card.setId("station-cargo-pickup-" + ship.id());
        card.getChildren().addAll(new Label(LocalizationCatalog.text("ui.ship_cargo.station_stock")),
                new HBox(6, materials, quantity, load));
    }

    private static VBox marketPurchase(GameState state, ShipInstance ship, FleetLocation location,
                                       HumanController controller, Label feedback, double freeCapacity) {
        var box = new VBox(4);
        FleetLocation.Kind kind = location.current().kind();
        String marketEntityId = kind == FleetLocation.Kind.DOCKED
                ? state.orbitalStations().stream().filter(item -> item.id().equals(location.current().entityId()))
                    .filter(com.spaceconquest.engine.macrostructure.OrbitalStation::isOperational)
                    .map(OrbitalStation::id).findFirst().orElse(null)
                : location.current().entityId();
        if (marketEntityId == null) return box;
        var market = state.commercialHubs().stream().filter(item -> item.entityId().equals(marketEntityId))
                .findFirst().orElse(null);
        if (market == null || freeCapacity < .001) return box;
        var materials = new ComboBox<String>();
        materials.setId("market-cargo-material-" + ship.id());
        materials.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return MaterialDisplayNames.name(id); }
            @Override public String fromString(String name) { return materials.getItems().stream()
                    .filter(id -> MaterialDisplayNames.name(id).equals(name)).findFirst().orElse(null); }
        });
        market.activeOrders().values().stream().filter(order -> order.supplyKg() >= .001
                        && Double.isFinite(order.pricePerKg()) && order.pricePerKg() >= 0)
                .map(com.spaceconquest.engine.MarketOrder::resourceId).sorted().forEach(materials.getItems()::add);
        if (materials.getItems().isEmpty()) return box;
        materials.setValue(materials.getItems().getFirst());
        double maximum = Math.min(freeCapacity, market.activeOrders().get(materials.getValue()).supplyKg());
        var quantity = new Spinner<Double>(.001, maximum, Math.min(100, maximum), .1);
        quantity.setEditable(true);
        var estimate = new Label();
        Button buy = new Button(LocalizationCatalog.text("ui.ship_cargo.buy_from_market"));
        buy.setId("buy-market-cargo-" + ship.id());
        buy.setDisable(controller == null);
        Runnable refresh = () -> {
            String selected = materials.getValue();
            if (selected == null) return;
            double stock = market.activeOrders().get(selected).supplyKg();
            double limit = Math.min(freeCapacity, stock);
            ((javafx.scene.control.SpinnerValueFactory.DoubleSpinnerValueFactory) quantity.getValueFactory()).setMax(limit);
            if (quantity.getValue() > limit) quantity.getValueFactory().setValue(limit);
            double price = com.spaceconquest.engine.market.MarketTariffPolicy.quote(state, market,
                    ship.ownerEntityId(), market.activeOrders().get(selected).pricePerKg()).totalPricePerKg();
            estimate.setText(LocalizationCatalog.format("ui.ship_cargo.market_estimate", stock,
                    quantity.getValue() * price));
        };
        materials.valueProperty().addListener((observable, old, selected) -> refresh.run());
        quantity.valueProperty().addListener((observable, old, selected) -> refresh.run());
        buy.setOnAction(event -> {
            var command = marketOrder(ship, location, market, materials.getValue(), quantity.getValue());
            if (command == null) return;
            if (!command.validate(state)) {
                feedback.setText(LocalizationCatalog.text("ui.ship_cargo.market_purchase_unavailable"));
                return;
            }
            controller.stageCommand(command);
            buy.setDisable(true);
            feedback.setText(LocalizationCatalog.format("ui.ship_cargo.market_purchase_queued",
                    MaterialDisplayNames.name(materials.getValue()), quantity.getValue()));
        });
        refresh.run();
        String heading = switch (kind) {
            case ORBIT -> "ui.ship_cargo.market_stock_orbit";
            case SURFACE -> "ui.ship_cargo.market_stock_surface";
            default -> "ui.ship_cargo.market_stock";
        };
        box.getChildren().addAll(new Label(LocalizationCatalog.text(heading)),
                new HBox(6, materials, quantity, buy), estimate);
        if (kind == FleetLocation.Kind.ORBIT)
            box.getChildren().add(new Label(LocalizationCatalog.text("ui.ship_cargo.orbital_lift_fee_extra")));
        AccessibleUi.apply(box);
        return box;
    }

    private static com.spaceconquest.control.command.GameCommand marketOrder(ShipInstance ship,
            FleetLocation location, com.spaceconquest.engine.CommercialHub market,
            String material, double quantity) {
        return switch (location.current().kind()) {
            case DOCKED -> new LoadDockedCargoCommand(ship.id(), location.current().entityId(), material, quantity);
            case SURFACE -> new LoadSurfaceCargoCommand(ship.id(), market.id(), material, quantity);
            case ORBIT -> new LoadOrbitalCargoCommand(ship.id(), market.id(), material, quantity);
            default -> null;
        };
    }
}
