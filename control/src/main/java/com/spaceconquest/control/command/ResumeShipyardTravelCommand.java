package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;

/** Continues a saved remote-yard trip after the interstellar crossing. */
public record ResumeShipyardTravelCommand(String fleetId) implements GameCommand {
    private ShipyardTravelIntent intent(GameState state) { return state.shipyardLedger().travelIntents().get(fleetId); }
    private Fleet fleet(GameState state) {
        var fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())).findFirst().orElse(null);
        if (fleet != null || !fleetId.startsWith(IndependentShip.FLEET_PROXY_PREFIX)) return fleet;
        String shipId = fleetId.substring(IndependentShip.FLEET_PROXY_PREFIX.length());
        return state.independentShips().stream().filter(ship -> shipId.equals(ship.id()))
                .findFirst().map(IndependentShip::asFleetProxy).orElse(null);
    }
    private MoveFleetLocalCommand approach(ShipyardTravelIntent order) {
        return fleetId.startsWith(IndependentShip.FLEET_PROXY_PREFIX)
                ? null : new MoveFleetLocalCommand(fleetId, order.destinationKind(), order.yardId());
    }
    @Override public boolean validate(GameState state) {
        var intent = intent(state); var fleet = fleet(state);
        if (intent == null) return false;
        if (fleet == null || fleet.ships().stream().noneMatch(ship -> ship.currentHullHealth() > 0)) return true;
        if (!intent.ownerId().equals(fleet.ownerEntityId())) return true;
        if (!refitTargetAlive(fleet, intent)) return true;
        if (fleet.hasInterstellarOrder() || fleet.isInWarp())
            return !intent.systemId().equals(fleet.targetSystemId());
        if (!intent.systemId().equals(fleet.currentSystemId())) return true;
        if (fleet.location().inTransit()) return false;
        if (!intent.arrivedAt(fleet)) return false;
        if (!destinationExists(state, intent)) return true;
        if (atYard(fleet, intent)) return !intent.queuesRefit() || !intent.arrivalAttempted();
        return fleetId.startsWith(IndependentShip.FLEET_PROXY_PREFIX)
                ? new MoveIndependentShipLocalCommand(intent.ownerId(), fleet.ships().getFirst().id(),
                        intent.destinationKind(), intent.yardId(), false, null).validate(state)
                : approach(intent).validate(state);
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var intent = intent(state); var fleet = fleet(state);
        if (fleet == null || fleet.ships().stream().noneMatch(ship -> ship.currentHullHealth() > 0)
                || !intent.ownerId().equals(fleet.ownerEntityId())
                || !refitTargetAlive(fleet, intent)
                || (fleet.hasInterstellarOrder() || fleet.isInWarp())
                && !intent.systemId().equals(fleet.targetSystemId())
                || !intent.systemId().equals(fleet.currentSystemId())
                && !intent.systemId().equals(fleet.targetSystemId()))
            return state.toBuilder().shipyardLedger(state.shipyardLedger().travelIntent(fleetId, null)).build();
        if (intent.systemId().equals(fleet.currentSystemId()) && !destinationExists(state, intent))
            return state.toBuilder().shipyardLedger(state.shipyardLedger().travelIntent(fleetId, null)).build();
        if (!atYard(fleet, intent)) return fleetId.startsWith(IndependentShip.FLEET_PROXY_PREFIX)
                ? new MoveIndependentShipLocalCommand(intent.ownerId(), fleet.ships().getFirst().id(),
                        intent.destinationKind(), intent.yardId(), false, null).apply(state)
                : approach(intent).apply(state);
        if (intent.queuesRefit()) {
            var queued = refitCommand(intent).apply(state);
            if (queued.shipConstructionOrders().size() > state.shipConstructionOrders().size())
                return queued.toBuilder().shipyardLedger(queued.shipyardLedger().travelIntent(fleetId, null)).build();
            return state.toBuilder().shipyardLedger(state.shipyardLedger()
                    .travelIntent(fleetId, intent.attemptedAtArrival())).build();
        }
        return state.toBuilder().shipyardLedger(state.shipyardLedger().travelIntent(fleetId, null)).build();
    }
    private GameCommand refitCommand(ShipyardTravelIntent intent) {
        var policy = intent.refitPolicy() == ShipyardTravelIntent.RefitPolicy.WAIT_FOR_REQUESTED
                ? QueueShipRefitCommand.StockPolicy.WAIT_FOR_REQUESTED
                : QueueShipRefitCommand.StockPolicy.BEST_AVAILABLE;
        return intent.wholeFleet() ? new QueueArrivedFleetRefitCommand(intent.ownerId(), fleetId, intent.targetDesignId(), policy)
                : new QueueShipRefitCommand(intent.ownerId(), intent.shipId(), intent.targetDesignId(), policy);
    }
    private boolean atYard(Fleet fleet, ShipyardTravelIntent intent) {
        return fleet.location().current().kind() == intent.destinationKind()
                && intent.yardId().equals(fleet.location().current().entityId());
    }
    private boolean refitTargetAlive(Fleet fleet, ShipyardTravelIntent intent) {
        return !intent.queuesRefit() || intent.wholeFleet() || fleet.ships().stream()
                .anyMatch(ship -> intent.shipId().equals(ship.id()) && ship.currentHullHealth() > 0);
    }
    private boolean destinationExists(GameState state, ShipyardTravelIntent intent) {
        if (intent.destinationKind() == FleetLocation.Kind.DOCKED) return state.orbitalStations().stream()
                .anyMatch(station -> intent.yardId().equals(station.id())
                        && intent.systemId().equals(station.systemId()));
        return intent.destinationKind() == FleetLocation.Kind.SURFACE
                && intent.systemId().equals(com.spaceconquest.engine.industry.ConstructionMaterials
                        .systemForBody(state, intent.yardId()));
    }
}
