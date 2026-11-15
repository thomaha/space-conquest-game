package com.spaceconquest.control.command;

import com.spaceconquest.control.ai.AIShipDeploymentIntent;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.galaxy.CommandLinkCoverage;
import com.spaceconquest.engine.ship.*;

/** Recomputes the best funded recovery choice at the command tick, including duplicate reservations. */
public record RequestAIShipLifecycleCommand(String ownerId, String shipId) implements GameCommand {
    @Override public boolean validate(GameState state) {
        return CommandLinkCoverage.shipCanReceiveOrders(state, shipId)
                && AIShipLifecycleQuote.inspect(state, ownerId, shipId) != null;
    }
    @Override public GameState apply(GameState state) {
        if (!CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return state;
        var quote = AIShipLifecycleQuote.inspect(state, ownerId, shipId); if (quote == null) return state;
        if (quote.action() == AIShipLifecycleQuote.Action.REPAIR) return FleetRepairOrders.advance(state, quote.fleetId());
        var registered = AIShipResearchRevision.register(state, quote.target());
        if (quote.action() == AIShipLifecycleQuote.Action.REFIT) return new QueueShipRefitCommand(ownerId, shipId, quote.target().id()).apply(registered);
        var fleet = ShipRetirementPlan.fleet(state, shipId);
        if (fleet == null) return state;
        var built = new QueueShipBuildCommand(ownerId, quote.target().id(), fleet.currentSystemId()).apply(registered);
        if (built.shipConstructionOrders().size() <= state.shipConstructionOrders().size()) return state;
        var order = built.shipConstructionOrders().getLast();
        boolean independentSource = state.independentShips().stream().anyMatch(ship -> shipId.equals(ship.id()));
        built = built.withShipConstructionOrders(built.shipConstructionOrders().stream().map(item -> item.id().equals(order.id())
                ? item.withReplacement(new ShipReplacementPlan(shipId, independentSource)) : item).toList());
        return independentSource ? built : AIShipDeploymentIntent.capture(built, ownerId);
    }
}
