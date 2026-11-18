package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.control.command.AttachIndependentShipCommand;
import com.spaceconquest.control.command.TargetSubsystemCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.TacticalCombatProcessor;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.FleetSupplySimulation;
import com.spaceconquest.engine.ship.ShipDesign;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.util.StringConverter;
import java.util.List;
import java.util.function.Supplier;

/** Snapshot-backed controls for independent ships. */
final class IndependentShipsCard {
    private IndependentShipsCard() {}

    static VBox create(GameState state, String owner, Supplier<GameState> current,
                       HumanController controller, Label feedback) {
        VBox card = new VBox(7);
        card.setPadding(new Insets(12));
        card.setStyle("-fx-background-color: rgba(25, 45, 75, 0.75); -fx-background-radius: 8;");
        Label title = new Label(LocalizationCatalog.text("ui.independent_ships.title"));
        title.setTextFill(Color.WHITE);
        card.getChildren().add(title);
        if (state == null) return card;
        var ships = state.independentShips().stream().filter(ship -> owner.equals(ship.ownerEntityId())).toList();
        if (ships.isEmpty()) {
            card.getChildren().add(new Label(LocalizationCatalog.text("ui.independent_ships.empty")));
            return card;
        }
        ships.forEach(ship -> {
            var shipRow = row(state, owner, ship, controller, feedback);
            var commandLink = CommandLinkStatus.label(CommandLinkStatus.forIndependentShip(state, ship));
            var powerControls = IndependentShipPowerCard.create(state, ship, controller, feedback);
            var localOrders = IndependentShipLocalOrdersCard.create(state, ship, controller, feedback);
            var interstellarOrders = IndependentShipInterstellarOrdersCard.create(state, ship, controller, feedback);
            var salvageOrders = ShipSalvageOrderCard.create(state, ship.ship(), ship.systemId(), ship.location(), controller, feedback);
            var cargoOrders = ShipCargoDeliveryCard.unload(state, ship.ship(), ship.location(), controller, feedback);
            var cargoPickup = ShipCargoDeliveryCard.pickup(state, ship.ship(), ship.location(), controller, feedback);
            var miningOrders = miningControls(state, owner, ship, current, controller, feedback);
            var transferControls = ShipSupplyTransferCard.create(state, ship.asFleetProxy(), ship.ship(),
                    FleetSupplySimulation.design(state, ship.ship()), controller, feedback);
            CommandLinkStatus.gateIndependentShip(state, ship,
                    List.of(shipRow, powerControls, localOrders, interstellarOrders, salvageOrders,
                            cargoOrders, cargoPickup, miningOrders, transferControls));
            card.getChildren().add(shipRow);
            if (commandLink != null) card.getChildren().add(commandLink);
            card.getChildren().addAll(powerControls, localOrders, interstellarOrders, salvageOrders, cargoOrders,
                    cargoPickup, miningOrders, transferControls);
        });
        return card;
    }

    private static VBox miningControls(GameState state, String owner, IndependentShip ship,
                                       Supplier<GameState> current, HumanController controller, Label feedback) {
        var section = AsteroidMiningBaseCard.createIndependent(state, ship, owner, current, controller, feedback);
        return section == null ? new VBox() : section;
    }

    private static HBox row(GameState state, String owner, IndependentShip ship,
                            HumanController controller, Label feedback) {
        HBox row = new HBox(8);
        ShipDesign design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.ship().designId()))
                .findFirst().orElse(null);
        String labelText = (design == null ? FleetDisplayNames.ship(state, ship.ship().id()) : design.name())
                + " | " + FleetDisplayNames.system(state, ship.systemId())
                + " / " + FleetDisplayNames.site(state, ship.location().current());
        Label details = new Label(labelText);
        details.setTextFill(Color.GAINSBORO);
        ComboBox<String> target = targets();
        target.setValue(ship.combatTargetSubsystem());
        Button setTarget = new Button(LocalizationCatalog.text("ui.independent_ships.set_combat_priority"));
        setTarget.setOnAction(event -> stageTarget(state, ship, target.getValue(), controller, feedback));
        ComboBox<Fleet> fleet = fleets(state, owner, ship);
        Button attach = new Button(LocalizationCatalog.text("ui.independent_ships.join_fleet"));
        attach.disableProperty().bind(fleet.valueProperty().isNull());
        attach.setOnAction(event -> stageAttach(state, owner, ship, fleet.getValue(), controller, feedback));
        row.getChildren().addAll(details, target, setTarget, fleet, attach);
        return row;
    }

    private static ComboBox<String> targets() {
        ComboBox<String> target = new ComboBox<>();
        target.getItems().addAll(TacticalCombatProcessor.TARGET_SUBSYSTEM_ALL,
                TacticalCombatProcessor.TARGET_SUBSYSTEM_WARP, TacticalCombatProcessor.TARGET_SUBSYSTEM_WEAPONS,
                TacticalCombatProcessor.TARGET_SUBSYSTEM_SHIELDS, TacticalCombatProcessor.TARGET_SUBSYSTEM_ENGINES);
        target.setConverter(new StringConverter<>() {
            @Override public String toString(String value) {
                if (value == null) return "";
                return switch (value) {
                    case TacticalCombatProcessor.TARGET_SUBSYSTEM_WARP -> LocalizationCatalog.text("ui.independent_ships.target.warp");
                    case TacticalCombatProcessor.TARGET_SUBSYSTEM_WEAPONS -> LocalizationCatalog.text("ui.independent_ships.target.weapons");
                    case TacticalCombatProcessor.TARGET_SUBSYSTEM_SHIELDS -> LocalizationCatalog.text("ui.independent_ships.target.shields");
                    case TacticalCombatProcessor.TARGET_SUBSYSTEM_ENGINES -> LocalizationCatalog.text("ui.independent_ships.target.engines");
                    default -> LocalizationCatalog.text("ui.independent_ships.target.any");
                };
            }
            @Override public String fromString(String value) { return value; }
        });
        target.setPromptText(LocalizationCatalog.text("ui.independent_ships.target_prompt"));
        return target;
    }

    private static ComboBox<Fleet> fleets(GameState state, String owner, IndependentShip ship) {
        ComboBox<Fleet> fleet = new ComboBox<>();
        fleet.getItems().addAll(state.fleets().stream().filter(item -> owner.equals(item.ownerEntityId()))
                .filter(item -> new AttachIndependentShipCommand(owner, ship.id(), item.id()).validate(state)).toList());
        fleet.setConverter(new StringConverter<>() {
            @Override public String toString(Fleet value) { return value == null ? LocalizationCatalog.text("ui.independent_ships.choose_fleet") : value.name(); }
            @Override public Fleet fromString(String value) { return null; }
        });
        return fleet;
    }

    private static void stageTarget(GameState state, IndependentShip ship, String target,
                                    HumanController controller, Label feedback) {
        if (controller == null || target == null) return;
        var command = new TargetSubsystemCommand(ship.id(), target);
        if (!command.validate(state)) return;
        controller.stageCommand(command);
        feedback.setText(LocalizationCatalog.format("ui.independent_ships.target_queued", displayTarget(target),
                FleetDisplayNames.ship(state, ship.ship().id())));
        feedback.setTextFill(Color.LIGHTGREEN);
    }

    private static void stageAttach(GameState state, String owner, IndependentShip ship, Fleet fleet,
                                    HumanController controller, Label feedback) {
        if (controller == null || fleet == null) return;
        var command = new AttachIndependentShipCommand(owner, ship.id(), fleet.id());
        if (!command.validate(state)) return;
        controller.stageCommand(command);
        feedback.setText(LocalizationCatalog.format("ui.independent_ships.join_queued",
                FleetDisplayNames.ship(state, ship.ship().id()), fleet.name()));
        feedback.setTextFill(Color.LIGHTGREEN);
    }

    private static String displayTarget(String target) {
        String key = switch (target) {
            case TacticalCombatProcessor.TARGET_SUBSYSTEM_WARP -> "warp";
            case TacticalCombatProcessor.TARGET_SUBSYSTEM_WEAPONS -> "weapons";
            case TacticalCombatProcessor.TARGET_SUBSYSTEM_SHIELDS -> "shields";
            case TacticalCombatProcessor.TARGET_SUBSYSTEM_ENGINES -> "engines";
            default -> "any";
        };
        return LocalizationCatalog.text("ui.independent_ships.target." + key);
    }
}
