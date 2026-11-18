package com.spaceconquest.frontend;

import com.spaceconquest.control.HumanController;
import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShipCargoPickupCardTest {
    @BeforeAll static void initializeJavaFx() {
        try { Platform.startup(() -> {}); }
        catch (IllegalStateException alreadyStarted) { /* Shared test toolkit is already running. */ }
    }

    @Test void localMarketPickupRendersForSurfaceAndOrbitLocations() throws Exception {
        var task = new FutureTask<>(() -> {
            GameState state = state();
            var ship = new ShipInstance("ship", "design", "owner", 100, 0, 0, Map.of());
            for (var site : List.of(FleetLocation.Site.surface("earth"), FleetLocation.Site.orbit("earth"))) {
                var card = ShipCargoPickupCard.create(state, ship, FleetLocation.at(site),
                        new HumanController(), new Label());
                assertNotNull(findButton(card, "buy-market-cargo-ship"));
                assertTrue(hasLabel(card, "Buy cargo from this body's commercial hub"));
            }
            var loadedShip = new ShipInstance("ship", "design", "owner", 100, 0, 0,
                    Map.of("refined_iron", 5.0));
            var saleCard = ShipCargoDeliveryCard.unload(state, loadedShip,
                    FleetLocation.at(FleetLocation.Site.surface("earth")), new HumanController(), new Label());
            assertNotNull(findButton(saleCard, "sell-cargo-to-market-ship"));
            var underway = FleetLocation.at(FleetLocation.Site.surface("earth"))
                    .depart(FleetLocation.Site.orbit("earth"), 1);
            assertTrue(ShipCargoPickupCard.create(state, ship, underway,
                    new HumanController(), new Label()).getChildren().isEmpty());
            assertTrue(ShipCargoMarketSaleCard.create(state, loadedShip, underway,
                    new HumanController(), new Label()).getChildren().isEmpty());
            return null;
        });
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    private static GameState state() {
        var design = new ShipDesign("design", "Freighter", "owner", ShipRole.EXPLORER,
                "steel", List.of(), "steel", 0, 1000, 1000, 0, 0, 1, 0, 0, false, false);
        var hub = new CommercialHub("earth-market", "earth", 0, 1000, 100, 10,
                Map.of("refined_iron", new MarketOrder("refined_iron", 100, 0, 2, 0)));
        return GameState.builder().shipDesigns(List.of(design)).commercialHubs(List.of(hub)).build();
    }

    private static Button findButton(Node node, String id) {
        if (node instanceof Button button && id.equals(button.getId())) return button;
        if (node instanceof Parent parent) return parent.getChildrenUnmodifiable().stream()
                .map(child -> findButton(child, id)).filter(java.util.Objects::nonNull).findFirst().orElse(null);
        return null;
    }

    private static boolean hasLabel(Node node, String text) {
        if (node instanceof Label label && label.getText().contains(text)) return true;
        return node instanceof Parent parent && parent.getChildrenUnmodifiable().stream()
                .anyMatch(child -> hasLabel(child, text));
    }
}
