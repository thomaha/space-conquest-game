package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.logistics.OrbitalFreightOrder;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipCapabilities;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipMiningProcessor;
import com.spaceconquest.engine.ship.ShipPayloadCapacity;
import com.spaceconquest.engine.ship.StationDockingCapacity;

import java.util.ArrayList;

/** Assigns a cargo ship to monitor and automatically replenish an owned orbital station. */
public record StartOrbitalStationResupplyCommand(String ownerId, String shipId, String stationId,
        String sourceHubId, boolean sourceSurfaceLaunch, double triggerDays, double targetDays) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || blank(ownerId) || blank(shipId) || blank(stationId) || blank(sourceHubId)
                || !Double.isFinite(triggerDays) || !Double.isFinite(targetDays)
                || triggerDays <= 0 || targetDays <= triggerDays
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)
                || state.orbitalFreightOrders().stream().anyMatch(order -> order.shipId().equals(shipId))) return false;
        var station = state.orbitalStations().stream().filter(item -> item.id().equals(stationId)
                && item.isOperational()).findFirst().orElse(null);
        var hub = state.commercialHubs().stream().filter(item -> item.id().equals(sourceHubId)).findFirst().orElse(null);
        Fleet fleet = ShipMiningProcessor.fleet(state, shipId);
        if (station == null || !StationDockingCapacity.hasDockingService(station)
                || hub == null || fleet == null || !ownerId.equals(fleet.ownerEntityId())
                || !ownerId.equals(station.ownerEntityId()) || station.cargoCapacityKg() <= 0
                || !station.systemId().equals(ConstructionMaterials.systemForBody(state, hub.entityId()))
                || !station.systemId().equals(fleet.currentSystemId())
                || fleet.ships().size() != 1 || fleet.hasInterstellarOrder() || fleet.location().inTransit()
                || !ShipCapabilities.cargo(design(state, fleet))
                || ShipPayloadCapacity.remainingKg(design(state, fleet), fleet.ships().getFirst()) <= 0
                || hasCompetingOrder(state, shipId, fleet)) return false;
        boolean atSource = atSource(fleet, hub.entityId());
        boolean stagedAtDestination = sourceSurfaceLaunch && fleet.location()
                .stationaryAt(FleetLocation.Site.docked(station.id()))
                && StationDockingCapacity.shipHasStationBerth(state, fleet, shipId, station.id());
        if (!atSource && !stagedAtDestination) return false;
        if (stagedAtDestination && com.spaceconquest.engine.ship.LocalTravel.plan(state, fleet,
                FleetLocation.Site.surface(hub.entityId())) == null) return false;
        return true;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        Fleet fleet = ShipMiningProcessor.fleet(state, shipId);
        var phase = atSource(fleet, state.commercialHubs().stream()
                .filter(item -> item.id().equals(sourceHubId)).findFirst().orElseThrow().entityId())
                ? OrbitalFreightOrder.Phase.MONITORING : OrbitalFreightOrder.Phase.TO_SOURCE;
        var orders = new ArrayList<>(state.orbitalFreightOrders());
        orders.add(OrbitalFreightOrder.resupply(ownerId, shipId, stationId, sourceHubId,
                sourceSurfaceLaunch, triggerDays, targetDays, phase));
        return state.withOrbitalFreightOrders(orders);
    }

    private boolean hasCompetingOrder(GameState state, String shipId, Fleet fleet) {
        return state.tradeRoutes().stream().filter(route -> route.isActive() || !"LOADING".equals(route.phase()))
                    .flatMap(route -> route.assignedFreighterIds().stream()).anyMatch(shipId::equals)
                || state.shipSalvageOrders().stream().anyMatch(order -> order.shipId().equals(shipId))
                || state.shipyardLedger().deployments().containsKey(shipId)
                || fleet.guardOrder() != null || fleet.escortOrder() != null || fleet.interceptOrder() != null
                || com.spaceconquest.engine.ship.ShipRefitPlan.reserved(state, fleet)
                || com.spaceconquest.engine.ship.ShipMiningProcessor.committed(state, shipId)
                || com.spaceconquest.engine.ship.ShipReplacementPlan.committed(state, shipId)
                || !fleet.ships().getFirst().supplyState().orders().isEmpty();
    }

    private ShipDesign design(GameState state, Fleet fleet) {
        String designId = fleet.ships().getFirst().designId();
        return state.shipDesigns().stream().filter(item -> item.id().equals(designId)).findFirst().orElse(null);
    }

    private boolean atSource(Fleet fleet, String bodyId) {
        var site = sourceSurfaceLaunch ? FleetLocation.Site.surface(bodyId) : FleetLocation.Site.orbit(bodyId);
        return fleet.location().stationaryAt(site);
    }

    private boolean blank(String value) { return value == null || value.isBlank(); }
}
