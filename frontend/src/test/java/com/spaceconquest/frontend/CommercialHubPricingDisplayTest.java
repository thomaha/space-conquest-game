package com.spaceconquest.frontend;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CommercialHubPricingDisplayTest {
    @BeforeAll
    static void initializeJavaFx() {
        try { Platform.startup(() -> {}); } catch (IllegalStateException ignored) { /* Already initialized. */ }
    }

    @Test
    void marketRowsDisplayBuyerPriceWithMarginBeforeTariff() throws Exception {
        var hub = new CommercialHub("hub", "earth", 0.10, 1_000, 100, 10,
                Map.of("steel", new MarketOrder("steel", 100, 0, 100, 0)))
                .withTransactionProfitMarginRate(0.10);
        var state = GameState.builder().commercialHubs(List.of(hub)).build();
        assertEquals(110, PlanetCommodityTable.rows(state, "earth").stream()
                .filter(row -> row.material().equals("steel")).findFirst().orElseThrow().price(), 1e-9);
        var task = new FutureTask<Void>(() -> {
            var view = new CommercialHubView(null);
            view.initializeAfterConstruction();
            view.updateData(state);
            view.show(state.commercialHubs());
            String expectedBuyerPrice = String.format(Locale.getDefault(), "%,.2f", 110.0);
            assertTrue(nodes(view.getRoot()).filter(Text.class::isInstance).map(Text.class::cast)
                    .anyMatch(text -> text.getText().contains("Buyer price before tariff " + expectedBuyerPrice)));
            return null;
        });
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    @Test
    void lostFreightRouteDisplaysItsUnresolvedClaim() throws Exception {
        var hub = new CommercialHub("hub", "earth", 0.10, 1_000, 100, 10,
                Map.of("steel", new MarketOrder("steel", 100, 0, 100, 0)));
        var lostRoute = new com.spaceconquest.engine.logistics.TradeRoute("route", "Freight", "terran_confederation",
                "source", "destination", "steel", 10, 0, 100, List.of("destroyed-carrier"),
                0, false, com.spaceconquest.engine.logistics.TradeRoute.LOST, 10, 100, 0, 0,
                false, "Carrier lost", Map.of("steel", new com.spaceconquest.engine.logistics.TradeCargo(10, 100)));
        var recoveringRoute = lostRoute.withWreckRecovery(0.25, 0.8, false);
        var recoveredRoute = lostRoute.withWreckRecovery(0.5, 0.8, true);
        var routes = List.of(lostRoute, recoveringRoute, recoveredRoute);
        var state = GameState.builder().commercialHubs(List.of(hub)).tradeRoutes(routes).build();
        var task = new FutureTask<Void>(() -> {
            var view = new CommercialHubView(null);
            view.initializeAfterConstruction();
            view.updateData(state);
            view.show(List.of(hub), routes);
            var texts = nodes(view.getRoot()).map(node -> node instanceof Text text ? text.getText()
                    : node instanceof javafx.scene.control.Label label ? label.getText() : "").toList();
            assertTrue(texts.stream().anyMatch(text -> text.contains(LocalizationCatalog.text("ui.commercial_hubs.route_phase.lost"))));
            assertTrue(texts.contains(LocalizationCatalog.text("ui.commercial_hubs.route_status.lost_details")));
            assertTrue(texts.stream().anyMatch(text -> text.contains(
                    LocalizationCatalog.text("ui.commercial_hubs.route_phase.recovering"))));
            assertTrue(texts.stream().anyMatch(text -> text.contains(
                    LocalizationCatalog.text("ui.commercial_hubs.route_phase.recovered"))));
            assertTrue(texts.contains(LocalizationCatalog.text("ui.commercial_hubs.route_status.recovering_details")));
            assertTrue(texts.contains(LocalizationCatalog.text("ui.commercial_hubs.route_status.recovered_details")));
            assertTrue(texts.stream().anyMatch(text -> text.contains("10.00 kg")));
            return null;
        });
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    private Stream<Node> nodes(Node node) {
        Stream<Node> descendants = node instanceof ScrollPane pane ? nodes(pane.getContent())
                : node instanceof Parent parent ? parent.getChildrenUnmodifiable().stream().flatMap(this::nodes)
                : Stream.empty();
        return Stream.concat(Stream.of(node), descendants);
    }
}
