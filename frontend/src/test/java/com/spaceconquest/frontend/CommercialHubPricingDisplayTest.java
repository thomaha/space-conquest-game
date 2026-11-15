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

    private Stream<Node> nodes(Node node) {
        Stream<Node> descendants = node instanceof ScrollPane pane ? nodes(pane.getContent())
                : node instanceof Parent parent ? parent.getChildrenUnmodifiable().stream().flatMap(this::nodes)
                : Stream.empty();
        return Stream.concat(Stream.of(node), descendants);
    }
}
