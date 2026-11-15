package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.ShipComponentCatalog;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import java.util.List;

/** Persistent automatic salvage-and-delivery orders available to ships in a fleet. */
final class FleetDebrisSalvageCard {
    private static final String CAPACITY_STAT = "debrisSalvageCapacityKgPerDay";
    private FleetDebrisSalvageCard() {}

    static VBox create(GameState snapshot, Fleet fleet, HumanController controller, Label feedback) {
        VBox card = new VBox(6);
        if (snapshot == null || fleet == null) return card;
        List<ShipInstance> ships = new java.util.ArrayList<>(salvageShips(snapshot, fleet));
        fleet.ships().stream().filter(ship -> snapshot.shipSalvageOrders().stream()
                .anyMatch(order -> order.shipId().equals(ship.id())))
                .filter(ship -> ships.stream().noneMatch(item -> item.id().equals(ship.id())))
                .forEach(ships::add);
        boolean active = snapshot.shipSalvageOrders().stream().anyMatch(order ->
                fleet.ships().stream().anyMatch(ship -> ship.id().equals(order.shipId())));
        boolean nearbyWreck = snapshot.fleetEngagements().stream().flatMap(item -> item.debrisFields().stream())
                .anyMatch(field -> field.systemId().equals(fleet.currentSystemId())
                        && field.siteKind().equals(fleet.location().current().kind().name())
                        && field.siteEntityId().equals(fleet.location().current().entityId()));
        if (!nearbyWreck && !active) return card;
        Label title = new Label(LocalizationCatalog.text("ui.salvage.cycles_title"));
        title.setTextFill(javafx.scene.paint.Color.GAINSBORO);
        card.getChildren().add(title);
        for (ShipInstance ship : ships) card.getChildren().add(ShipSalvageOrderCard.create(snapshot, ship,
                fleet.currentSystemId(), fleet.location(), controller, feedback));
        return card;
    }

    private static List<ShipInstance> salvageShips(GameState state, Fleet fleet) {
        return fleet.ships().stream().filter(ship -> {
            ShipDesign design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId()))
                    .findFirst().orElse(null);
            return design != null && design.equippedModuleIds().stream().map(ShipComponentCatalog::module)
                    .filter(java.util.Objects::nonNull)
                    .anyMatch(module -> module.operationalStats().getOrDefault(CAPACITY_STAT, 0.0) > 0);
        }).toList();
    }
}
