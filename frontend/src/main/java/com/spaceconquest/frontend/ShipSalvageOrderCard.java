package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.CancelShipSalvageOrderCommand;
import com.spaceconquest.control.command.ChangeShipSalvageDeliveryStationCommand;
import com.spaceconquest.control.command.SalvageSpaceDebrisCommand;
import com.spaceconquest.control.command.StartShipSalvageOrderCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.SpaceDebrisField;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipSalvageOrder;
import javafx.collections.FXCollections;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.List;

/** Starts, monitors or cancels a persistent salvage-and-delivery cycle for one ship. */
final class ShipSalvageOrderCard {
    private ShipSalvageOrderCard() {}

    static VBox create(GameState state, ShipInstance ship, String systemId, FleetLocation location,
                       HumanController controller, Label feedback) {
        VBox card = new VBox(5);
        if (state == null || ship == null || location == null) return card;
        ShipSalvageOrder active = state.shipSalvageOrders().stream()
                .filter(item -> item.shipId().equals(ship.id())).findFirst().orElse(null);
        if (active != null) {
            addActiveOrder(card, state, active, ship, controller, feedback);
            return card;
        }
        List<SpaceDebrisField> fields = nearbyFields(state, systemId, location);
        if (fields.isEmpty()) return card;
        card.getChildren().add(new Label(LocalizationCatalog.format("ui.salvage.order_for", shipName(state, ship))));
        ComboBox<SpaceDebrisField> debris = debrisSelector(state, fields);
        ComboBox<OrbitalStation> station = stationSelector(state, ship, systemId);
        Button start = new Button(LocalizationCatalog.text("ui.salvage.start"));
        Runnable refresh = () -> {
            boolean linked = CommandLinkStatus.shipCanReceiveOrders(state, ship.id());
            start.setDisable(controller == null || !linked || debris.getValue() == null || station.getValue() == null
                    || !new StartShipSalvageOrderCommand(ship.ownerEntityId(), ship.id(), debris.getValue().id(), station.getValue().id())
                    .validate(state));
            start.setTooltip(linked ? null : new javafx.scene.control.Tooltip(CommandLinkStatus.forShip(state, ship.id())));
        };
        debris.valueProperty().addListener((observable, old, value) -> refresh.run());
        station.valueProperty().addListener((observable, old, value) -> refresh.run());
        refresh.run();
        start.setOnAction(event -> start(state, ship, debris.getValue(), station.getValue(), controller, feedback));
        Label cargo = cargoStatus(state, ship);
        card.getChildren().addAll(new javafx.scene.layout.HBox(8,
                new Label(LocalizationCatalog.text("ui.salvage.wreck")), debris,
                new Label(LocalizationCatalog.text("ui.salvage.delivery_station")), station, start), cargo);
        if (station.getItems().isEmpty()) {
            Label unavailable = new Label(LocalizationCatalog.text("ui.salvage.no_delivery_station"));
            unavailable.setTextFill(Color.GOLD);
            card.getChildren().add(unavailable);
        }
        return card;
    }

    private static void addActiveOrder(VBox card, GameState state, ShipSalvageOrder order, ShipInstance ship,
                                       HumanController controller, Label feedback) {
        card.getChildren().add(new Label(LocalizationCatalog.format("ui.salvage.active_order",
                status(state, order, ship), wreckName(state, order.debrisFieldId()),
                stationName(state, order.deliveryStationId()), cargoMass(ship))));
        Button cancel = new Button(LocalizationCatalog.text("ui.salvage.cancel"));
        boolean linked = CommandLinkStatus.shipCanReceiveOrders(state, ship.id());
        cancel.setDisable(controller == null || !linked);
        cancel.setTooltip(linked ? null : new javafx.scene.control.Tooltip(CommandLinkStatus.forShip(state, ship.id())));
        cancel.setOnAction(event -> {
            if (controller == null) return;
            controller.stageCommand(new CancelShipSalvageOrderCommand(order.ownerId(), order.shipId()));
            feedback.setText(LocalizationCatalog.format("ui.salvage.cancel_queued", shipName(state, ship)));
            feedback.setTextFill(Color.LIGHTGREEN);
        });
        card.getChildren().add(cancel);
        addDeliveryStationEditor(card, state, order, ship, controller, feedback);
    }

    private static void addDeliveryStationEditor(VBox card, GameState state, ShipSalvageOrder order,
                                                  ShipInstance ship, HumanController controller, Label feedback) {
        String systemId = state.fleetEngagements().stream().flatMap(item -> item.debrisFields().stream())
                .filter(field -> field.id().equals(order.debrisFieldId())).map(SpaceDebrisField::systemId)
                .findFirst().orElse("");
        ComboBox<OrbitalStation> station = stationSelector(state, ship, systemId);
        station.setValue(null);
        station.getItems().removeIf(item -> item.id().equals(order.deliveryStationId()));
        if (!station.getItems().isEmpty()) station.setValue(station.getItems().getFirst());
        Button change = new Button(LocalizationCatalog.text("ui.salvage.change_delivery_station"));
        boolean linked = CommandLinkStatus.shipCanReceiveOrders(state, ship.id());
        change.setDisable(controller == null || !linked || station.getValue() == null
                || station.getValue().id().equals(order.deliveryStationId()));
        change.setTooltip(linked ? null : new javafx.scene.control.Tooltip(CommandLinkStatus.forShip(state, ship.id())));
        station.valueProperty().addListener((observable, old, value) -> change.setDisable(controller == null || !linked
                || value == null || value.id().equals(order.deliveryStationId())));
        change.setOnAction(event -> {
            if (controller == null || station.getValue() == null) return;
            var command = new ChangeShipSalvageDeliveryStationCommand(order.ownerId(), order.shipId(), station.getValue().id());
            if (!command.validate(state)) return;
            controller.stageCommand(command);
            feedback.setText(LocalizationCatalog.format("ui.salvage.delivery_change_queued", shipName(state, ship)));
            feedback.setTextFill(Color.LIGHTGREEN);
        });
        card.getChildren().add(new javafx.scene.layout.HBox(8,
                new Label(LocalizationCatalog.text("ui.salvage.redirect_deliveries")), station, change));
        if (station.getItems().isEmpty()) {
            Label unavailable = new Label(LocalizationCatalog.text("ui.salvage.no_alternate_station"));
            unavailable.setTextFill(Color.GOLD);
            card.getChildren().add(unavailable);
        }
    }

    private static String status(GameState state, ShipSalvageOrder order, ShipInstance ship) {
        OrbitalStation station = state.orbitalStations().stream()
                .filter(item -> item.id().equals(order.deliveryStationId())).findFirst().orElse(null);
        if (station == null) return LocalizationCatalog.text("ui.salvage.status.missing_station");
        if (!station.isOperational()) return LocalizationCatalog.text("ui.salvage.status.station_offline");
        if (order.phase() == ShipSalvageOrder.Phase.TO_STATION) {
            if (cargoMass(ship) > 1e-6 && station.remainingCargoCapacityKg() <= 1e-6)
                return LocalizationCatalog.text("ui.salvage.status.station_full");
            Fleet fleet = fleetFor(state, ship.id());
            if (fleet != null && fleet.location().inTransit()) return LocalizationCatalog.text("ui.salvage.status.to_station");
            return LocalizationCatalog.text("ui.salvage.status.waiting_for_station_travel");
        }
        if (order.phase() == ShipSalvageOrder.Phase.TO_WRECK) {
            Fleet fleet = fleetFor(state, ship.id());
            return LocalizationCatalog.text(fleet != null && fleet.location().inTransit()
                    ? "ui.salvage.status.to_wreck" : "ui.salvage.status.waiting_for_wreck_travel");
        }
        return phase(order.phase());
    }

    private static Fleet fleetFor(GameState state, String shipId) {
        Fleet fleet = state.fleets().stream().filter(item -> item.ships().stream()
                .anyMatch(member -> member.id().equals(shipId))).findFirst().orElse(null);
        if (fleet != null) return fleet;
        return state.independentShips().stream().filter(item -> item.id().equals(shipId))
                .map(IndependentShip::asFleetProxy).findFirst().orElse(null);
    }

    private static void start(GameState state, ShipInstance ship, SpaceDebrisField field, OrbitalStation station,
                              HumanController controller, Label feedback) {
        if (field == null || station == null || controller == null) return;
        var command = new StartShipSalvageOrderCommand(ship.ownerEntityId(), ship.id(), field.id(), station.id());
        if (!command.validate(state)) return;
        controller.stageCommand(command);
        feedback.setText(LocalizationCatalog.format("ui.salvage.start_queued", shipName(state, ship)));
        feedback.setTextFill(Color.LIGHTGREEN);
    }

    private static List<SpaceDebrisField> nearbyFields(GameState state, String systemId, FleetLocation location) {
        if (location.inTransit()) return List.of();
        var site = location.current();
        return state.fleetEngagements().stream().flatMap(battle -> battle.debrisFields().stream())
                .filter(field -> field.systemId().equals(systemId) && field.siteKind().equals(site.kind().name())
                        && field.siteEntityId().equals(site.entityId())).toList();
    }

    private static ComboBox<SpaceDebrisField> debrisSelector(GameState state, List<SpaceDebrisField> fields) {
        ComboBox<SpaceDebrisField> selector = new ComboBox<>(FXCollections.observableArrayList(fields));
        selector.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(SpaceDebrisField value) {
                return value == null ? LocalizationCatalog.text("ui.salvage.choose_wreck")
                        : LocalizationCatalog.format("ui.salvage.wreck_option", wreckName(state, value), value.debrisMassKg());
            }
            @Override public SpaceDebrisField fromString(String value) { return null; }
        });
        selector.setValue(fields.getFirst());
        return selector;
    }

    private static ComboBox<OrbitalStation> stationSelector(GameState state, ShipInstance ship, String systemId) {
        List<OrbitalStation> stations = state.orbitalStations().stream()
                .filter(item -> item.isOperational() && item.cargoCapacityKg() > 0
                        && item.ownerEntityId().equals(ship.ownerEntityId()) && item.systemId().equals(systemId)).toList();
        ComboBox<OrbitalStation> selector = new ComboBox<>(FXCollections.observableArrayList(stations));
        selector.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(OrbitalStation value) {
                return value == null ? LocalizationCatalog.text("ui.salvage.choose_station") : value.name();
            }
            @Override public OrbitalStation fromString(String value) { return null; }
        });
        if (!stations.isEmpty()) selector.setValue(stations.getFirst());
        return selector;
    }

    private static String shipName(GameState state, ShipInstance ship) {
        return state.shipDesigns().stream().filter(design -> design.id().equals(ship.designId()))
                .map(com.spaceconquest.engine.ship.ShipDesign::name).findFirst()
                .orElse(LocalizationCatalog.text("ui.salvage.unknown_ship"));
    }

    private static String wreckName(GameState state, SpaceDebrisField field) {
        if (field == null) return LocalizationCatalog.text("ui.salvage.unknown_wreck");
        if (field.sourceDesignId().startsWith("station:"))
            return LocalizationCatalog.text("ui.salvage.destroyed_station");
        String designName = state.shipDesigns().stream().filter(design -> design.id().equals(field.sourceDesignId()))
                .map(com.spaceconquest.engine.ship.ShipDesign::name).findFirst()
                .orElse(LocalizationCatalog.text("ui.salvage.unknown_wreck"));
        return LocalizationCatalog.format("ui.salvage.ship_wreck", designName);
    }

    private static String wreckName(GameState state, String fieldId) {
        return state.fleetEngagements().stream().flatMap(item -> item.debrisFields().stream())
                .filter(field -> field.id().equals(fieldId)).findFirst()
                .map(field -> wreckName(state, field)).orElse(LocalizationCatalog.text("ui.salvage.unknown_wreck"));
    }

    private static String stationName(GameState state, String stationId) {
        return state.orbitalStations().stream().filter(station -> station.id().equals(stationId))
                .map(OrbitalStation::name).findFirst().orElse(LocalizationCatalog.text("ui.salvage.unknown_station"));
    }

    private static Label cargoStatus(GameState state, ShipInstance ship) {
        double capacity = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId()))
                .mapToDouble(item -> item.maxCargoMassKg()).findFirst().orElse(0);
        double mass = cargoMass(ship);
        Label label = new Label(LocalizationCatalog.format("ui.salvage.cargo", mass, capacity));
        label.setTextFill(mass >= capacity - 1e-6 ? Color.GOLD : Color.GAINSBORO);
        return label;
    }

    private static double cargoMass(ShipInstance ship) {
        return ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum();
    }

    private static String phase(ShipSalvageOrder.Phase phase) {
        return switch (phase) {
            case SALVAGING -> LocalizationCatalog.text("ui.salvage.status.working_at_wreck");
            case TO_STATION -> LocalizationCatalog.text("ui.salvage.status.to_station");
            case TO_WRECK -> LocalizationCatalog.text("ui.salvage.status.to_wreck");
        };
    }
}
