package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;

/** Starts a saved journey to a refit-capable yard in another star system. */
public record QueueCrossSystemShipyardTravelCommand(String ownerId, String fleetId,
        String targetDesignId, String systemId, FleetLocation.Kind yardKind, String yardId,
        String refitShipId, boolean wholeFleet, ShipyardTravelIntent.RefitPolicy refitPolicy) implements GameCommand {
    public QueueCrossSystemShipyardTravelCommand(String ownerId, String fleetId, String targetDesignId,
            String systemId, FleetLocation.Kind yardKind, String yardId) {
        this(ownerId, fleetId, targetDesignId, systemId, yardKind, yardId, "", false,
                ShipyardTravelIntent.RefitPolicy.NONE);
    }
    public QueueCrossSystemShipyardTravelCommand {
        refitShipId = refitShipId == null ? "" : refitShipId;
        refitPolicy = refitPolicy == null ? ShipyardTravelIntent.RefitPolicy.NONE : refitPolicy;
    }
    private MoveFleetCommand crossing() { return new MoveFleetCommand(fleetId, systemId); }
    private Fleet fleet(GameState state) {
        var fleet = state.fleets().stream().filter(item -> fleetId.equals(item.id())
                && ownerId.equals(item.ownerEntityId())).findFirst().orElse(null);
        if (fleet != null || !fleetId.startsWith(IndependentShip.FLEET_PROXY_PREFIX)) return fleet;
        String shipId = fleetId.substring(IndependentShip.FLEET_PROXY_PREFIX.length());
        return state.independentShips().stream().filter(ship -> shipId.equals(ship.id())
                && ownerId.equals(ship.ownerEntityId())).findFirst().map(IndependentShip::asFleetProxy).orElse(null);
    }
    private FleetLocation.Site destination() { return new FleetLocation.Site(yardKind, yardId, null); }
    @Override public boolean validate(GameState state) {
        Fleet fleet = fleet(state);
        if (fleet == null || targetDesignId == null || systemId == null || yardKind == null || yardId == null
                || fleet.currentSystemId().equals(systemId) || targetDesign(state) == null
                || refitPolicy != ShipyardTravelIntent.RefitPolicy.NONE && (refitShipId.isBlank()
                    || fleet.ships().stream().noneMatch(ship -> refitShipId.equals(ship.id())))
                || state.shipyardLedger().travelIntents().containsKey(fleetId)
                || ShipRefitPlan.reserved(state, fleet) || !yardExists(state)
                || ShipRefitQuote.provider(state, ownerId, systemId, yardId, targetDesign(state)) == null) return false;
        var projected = withProxy(state);
        var quote = crossing().preview(projected, false);
        if (quote == null || !quote.ready()) return false;
        return FleetDeploymentArrival.project(projected, fleet, systemId, quote.local(), quote.crossing(), destination(), 0) != null;
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        GameState moved = fleetId.startsWith(IndependentShip.FLEET_PROXY_PREFIX)
                ? new MoveIndependentShipCommand(ownerId, fleetId.substring(IndependentShip.FLEET_PROXY_PREFIX.length()), systemId, false).apply(state)
                : crossing().apply(state);
        var intent = new ShipyardTravelIntent(ownerId, fleetId, systemId, yardKind, yardId,
                refitShipId, targetDesignId, wholeFleet, refitPolicy);
        return moved.toBuilder().shipyardLedger(moved.shipyardLedger().travelIntent(fleetId, intent)).build();
    }
    private boolean yardExists(GameState state) {
        if (yardKind == FleetLocation.Kind.DOCKED) return state.orbitalStations().stream().anyMatch(station ->
                yardId.equals(station.id()) && systemId.equals(station.systemId()));
        return yardKind == FleetLocation.Kind.SURFACE && systemId.equals(
                com.spaceconquest.engine.industry.ConstructionMaterials.systemForBody(state, yardId));
    }
    private ShipDesign targetDesign(GameState state) {
        return state.shipDesigns().stream().filter(item -> targetDesignId.equals(item.id())
                && ownerId.equals(item.ownerEntityId())).findFirst().orElse(null);
    }
    private GameState withProxy(GameState state) {
        if (!fleetId.startsWith(IndependentShip.FLEET_PROXY_PREFIX)
                || state.independentShips().stream().anyMatch(ship -> ship.asFleetProxy().id().equals(fleetId)
                && ownerId.equals(ship.ownerEntityId())) == false) return state;
        var proxy = state.independentShips().stream().filter(ship -> ship.asFleetProxy().id().equals(fleetId))
                .findFirst().orElseThrow().asFleetProxy();
        return state.withFleets(java.util.stream.Stream.concat(state.fleets().stream(), java.util.stream.Stream.of(proxy)).toList());
    }
}
