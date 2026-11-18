package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.SellShipCargoCommand;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRetirementSalvage;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.Map;

/** Sells carried cargo to the commercial hub at the ship's current site. */
final class ShipCargoMarketSaleCard {
    private ShipCargoMarketSaleCard() {}

    static VBox create(GameState state, ShipInstance ship, FleetLocation location,
                       HumanController controller, Label feedback) {
        var card = new VBox(4);
        if (state == null || ship == null || location == null || location.inTransit() || ship.storedCargoKg().isEmpty()
                || state.shipSalvageOrders().stream().anyMatch(order -> order.shipId().equals(ship.id()))) return card;
        String entityId = localEntity(location);
        CommercialHub hub = state.commercialHubs().stream().filter(item -> item.entityId().equals(entityId))
                .findFirst().orElse(null);
        if (hub == null) return card;
        var choices = new ComboBox<String>();
        choices.setId("sell-cargo-material-" + ship.id());
        choices.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(String id) { return id == null ? "" : MaterialDisplayNames.name(id); }
            @Override public String fromString(String value) { return choices.getItems().stream()
                    .filter(id -> MaterialDisplayNames.name(id).equals(value)).findFirst().orElse(null); }
        });
        ship.storedCargoKg().entrySet().stream().filter(entry -> entry.getValue() > 1e-6)
                .filter(entry -> hub.activeOrders().containsKey(entry.getKey()))
                .map(Map.Entry::getKey).sorted().forEach(choices.getItems()::add);
        if (choices.getItems().isEmpty()) return card;
        choices.setValue(choices.getItems().getFirst());
        var quantity = quantity(ship, choices.getValue());
        var estimate = new Label();
        var sell = new Button(LocalizationCatalog.text("ui.ship_cargo.sell_to_market"));
        sell.setId("sell-cargo-to-market-" + ship.id());
        sell.setDisable(controller == null);
        Runnable refresh = () -> refresh(state, ship, hub, choices, quantity, estimate, sell, controller != null);
        choices.valueProperty().addListener((observable, old, selected) -> {
            if (selected != null) setQuantityMaximum(quantity, ship.storedCargoKg().get(selected));
            refresh.run();
        });
        quantity.valueProperty().addListener((observable, old, selected) -> refresh.run());
        sell.setOnAction(event -> sell(state, ship, hub, choices, quantity, controller, feedback, sell));
        refresh.run();
        card.getChildren().addAll(new Label(LocalizationCatalog.text("ui.ship_cargo.market_sale_heading")),
                new HBox(6, choices, quantity, sell), estimate);
        AccessibleUi.apply(card);
        return card;
    }

    private static String localEntity(FleetLocation location) {
        return switch (location.current().kind()) {
            case SURFACE, DOCKED, DEEP_SPACE -> location.current().entityId();
            default -> null;
        };
    }

    private static Spinner<Double> quantity(ShipInstance ship, String material) {
        double max = ship.storedCargoKg().get(material);
        var spinner = new Spinner<Double>(.001, max, Math.min(100, max), .1);
        spinner.setEditable(true);
        spinner.setId("sell-cargo-quantity-" + ship.id());
        return spinner;
    }

    private static void setQuantityMaximum(Spinner<Double> quantity, double max) {
        var factory = (javafx.scene.control.SpinnerValueFactory.DoubleSpinnerValueFactory) quantity.getValueFactory();
        factory.setMax(max);
        if (quantity.getValue() > max) factory.setValue(max);
    }

    private static void refresh(GameState state, ShipInstance ship, CommercialHub hub, ComboBox<String> choices,
                                Spinner<Double> quantity, Label estimate, Button sell, boolean canSubmit) {
        String material = choices.getValue();
        if (material == null) return;
        var quote = quote(state, ship, hub, material, quantity.getValue());
        estimate.setText(quote.ready()
                ? LocalizationCatalog.format("ui.ship_cargo.market_sale_estimate", quantity.getValue(), quote.credits())
                : LocalizationCatalog.text("ui.ship_cargo.market_sale_unavailable"));
        sell.setDisable(!canSubmit || !quote.ready());
    }

    private static ShipRetirementSalvage.Sale quote(GameState state, ShipInstance ship, CommercialHub hub,
                                                     String material, double quantity) {
        return ShipRetirementSalvage.quote(state, ship.ownerEntityId(), hub.entityId(), Map.of(material, quantity),
                ship.oreInventory().take(material, quantity, ship.storedCargoKg().getOrDefault(material, 0.0)));
    }

    private static void sell(GameState state, ShipInstance ship, CommercialHub hub, ComboBox<String> choices,
                            Spinner<Double> quantity, HumanController controller, Label feedback, Button button) {
        if (controller == null || choices.getValue() == null) return;
        var command = new SellShipCargoCommand(ship.ownerEntityId(), ship.id(), hub.id(), choices.getValue(), quantity.getValue());
        if (!command.validate(state)) {
            feedback.setText(LocalizationCatalog.text("ui.ship_cargo.market_sale_unavailable"));
            return;
        }
        controller.stageCommand(command);
        button.setDisable(true);
        feedback.setText(LocalizationCatalog.format("ui.ship_cargo.market_sale_queued",
                quantity.getValue(), MaterialDisplayNames.name(choices.getValue()), FleetDisplayNames.ship(state, ship.id())));
    }
}
