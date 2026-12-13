package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.combat.SpaceDebrisField;
import com.spaceconquest.engine.combat.SpaceDebrisSalvageProcessor;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipSalvageOrder;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.ShipMiningProcessor;
import com.spaceconquest.engine.ship.ShipRefitPlan;
import com.spaceconquest.engine.ship.ShipReplacementPlan;
import com.spaceconquest.engine.ship.StationDockingCapacity;

import java.util.ArrayList;

/** Assigns a ship to salvage one local wreck and cycle cargo through a selected orbital station. */
public record StartShipSalvageOrderCommand(String ownerId, String shipId, String debrisFieldId,
                                           String stationId) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || ownerId == null || shipId == null || debrisFieldId == null || stationId == null
                || state.shipSalvageOrders().stream().anyMatch(order -> order.shipId().equals(shipId))) return false;
        Fleet fleet = findFleet(state, shipId);
        SpaceDebrisField field = field(state, debrisFieldId);
        OrbitalStation station = station(state, stationId);
        return fleet != null && ownerId.equals(fleet.ownerEntityId())
                && com.spaceconquest.engine.galaxy.CommandLinkCoverage.canReceiveOrders(state, fleet)
                && !fleet.location().inTransit()
                && !fleet.hasInterstellarOrder() && field != null && field.systemId().equals(fleet.currentSystemId())
                && atWreck(fleet, field) && station != null && station.isOperational()
                && StationDockingCapacity.hasDockingService(station)
                && ownerId.equals(station.ownerEntityId()) && station.systemId().equals(field.systemId())
                && station.cargoCapacityKg() > 0
                && SpaceDebrisSalvageProcessor.hasSalvageCapability(state, shipId, debrisFieldId)
                && !hasAutomatedWork(state, fleet);
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var orders = new ArrayList<>(state.shipSalvageOrders());
        orders.add(new ShipSalvageOrder(ownerId, shipId, debrisFieldId, stationId,
                ShipSalvageOrder.Phase.SALVAGING, 0));
        return state.withShipSalvageOrders(orders);
    }

    private boolean atWreck(Fleet fleet, SpaceDebrisField field) {
        try {
            var target = new FleetLocation.Site(FleetLocation.Kind.valueOf(field.siteKind()), field.siteEntityId());
            return fleet.location().stationaryAt(target);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private SpaceDebrisField field(GameState state, String id) {
        return state.fleetEngagements().stream().flatMap(item -> item.debrisFields().stream())
                .filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }

    private OrbitalStation station(GameState state, String id) {
        return state.orbitalStations().stream().filter(item -> item.id().equals(id)).findFirst().orElse(null);
    }

    private Fleet findFleet(GameState state, String id) {
        Fleet fleet = state.fleets().stream().filter(item -> item.ships().stream()
                .anyMatch(ship -> ship.id().equals(id))).findFirst().orElse(null);
        if (fleet != null) return fleet;
        return state.independentShips().stream().filter(item -> item.id().equals(id))
                .map(IndependentShip::asFleetProxy).findFirst().orElse(null);
    }

    private boolean hasAutomatedWork(GameState state, Fleet fleet) {
        return fleet.guardOrder() != null || fleet.escortOrder() != null || fleet.interceptOrder() != null
                || ShipRefitPlan.reserved(state, fleet)
                || fleet.ships().stream().anyMatch(ship -> ShipMiningProcessor.committed(state, ship.id())
                || state.shipSalvageOrders().stream().anyMatch(order -> order.shipId().equals(ship.id()))
                || tradeCommitted(state, ship.id()) || ShipReplacementPlan.committed(state, ship.id())
                || state.shipyardLedger().deployments().containsKey(ship.id())
                || !ship.supplyState().orders().isEmpty());
    }

    private boolean tradeCommitted(GameState state, String shipId) {
        return state.tradeRoutes().stream().filter(route -> route.isActive()
                        || !TradeRoute.LOADING.equals(route.phase()))
                .flatMap(route -> route.assignedFreighterIds().stream()).anyMatch(shipId::equals);
    }
}
