package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.logistics.TradeLegReadiness;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.ship.FleetPortReadiness;
import javafx.application.Platform;
import javafx.scene.control.Label;
import java.util.concurrent.CompletableFuture;

/** Cosmetic route diagnostics from an injected snapshot, calculated away from the FX thread. */
final class TradeLegStatusCard {
    private TradeLegStatusCard() {}

    static Label create(GameState state, TradeRoute route) {
        var label = new Label(LocalizationCatalog.text("ui.trade_leg.checking"));
        label.setTextFill(javafx.scene.paint.Color.LIGHTCYAN);
        label.setWrapText(true);
        FrontendWorkPool.supplyAsync(() -> status(state, route)).whenComplete((message, failure) ->
                Platform.runLater(() -> label.setText(failure == null ? message
                        : LocalizationCatalog.text("ui.trade_leg.unavailable"))));
        return label;
    }

    static String status(GameState state, TradeRoute route) {
        if ((route.roaming() || TradeRoute.SUPPLY_REPOSITIONING.equals(route.phase())) && !route.status().isBlank())
            return TradeReadinessDisplayText.savedRouteStatus(state, route);
        var fleet = java.util.stream.Stream.concat(state.fleets().stream(), state.independentShips().stream()
                        .map(com.spaceconquest.engine.ship.IndependentShip::asFleetProxy))
                .filter(item -> item.ships().stream()
                .anyMatch(ship -> route.assignedFreighterIds().contains(ship.id()))).findFirst().orElse(null);
        if (fleet == null) return LocalizationCatalog.text("ui.trade_leg.no_carrier");
        if (fleet.hasInterstellarOrder() || fleet.location().inTransit())
            return LocalizationCatalog.text("ui.trade_leg.in_transit");
        String hubId = TradeRoute.RETURNING.equals(route.phase()) || TradeRoute.SUPPLY_REPOSITIONING.equals(route.phase())
                ? route.originEntityId() : route.destinationEntityId();
        var hub = state.commercialHubs().stream().filter(item -> item.id().equals(hubId)).findFirst().orElse(null);
        var readiness = TradeLegReadiness.inspect(state, fleet, hub);
        if (!readiness.ready() && hub != null) {
            var supplied = TradeLegReadiness.prepare(state, fleet, hub);
            var prepared = supplied.fleets().stream().filter(item -> item.id().equals(fleet.id())).findFirst().orElseThrow();
            if (TradeLegReadiness.inspect(supplied, prepared, hub).ready())
                return LocalizationCatalog.format("ui.trade_leg.ready_after_resupply",
                        TradeReadinessDisplayText.port(FleetPortReadiness.inspect(state, fleet, hub)));
        }
        return TradeReadinessDisplayText.tradeLeg(readiness.explanation()) + " "
                + TradeReadinessDisplayText.port(FleetPortReadiness.inspect(state, fleet, hub));
    }
}
