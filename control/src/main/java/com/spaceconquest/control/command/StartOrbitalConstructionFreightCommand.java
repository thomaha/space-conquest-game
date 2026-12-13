package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.logistics.OrbitalFreightOrder;
import com.spaceconquest.engine.macrostructure.ConstructionDeploymentProject;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.ShipCapabilities;
import com.spaceconquest.engine.ship.ShipMiningProcessor;
import com.spaceconquest.engine.ship.ShipPayloadCapacity;

import java.util.ArrayList;

/** Assigns an orbital freighter to repeatedly deliver a project's construction bill. */
public record StartOrbitalConstructionFreightCommand(String ownerId, String shipId, String projectId,
        String sourceHubId, boolean sourceSurfaceLaunch) implements GameCommand {
    @Override public boolean validate(GameState state) {
        if (state == null || blank(ownerId) || blank(shipId) || blank(projectId) || blank(sourceHubId)
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)
                || state.orbitalFreightOrders().stream().anyMatch(order -> order.shipId().equals(shipId))) return false;
        ConstructionDeploymentProject project = state.constructionProjects().stream()
                .filter(item -> item.projectId().equals(projectId) && !item.isCompleted())
                .findFirst().orElse(null);
        var station = project == null ? null : state.orbitalStations().stream()
                .filter(item -> item.id().equals(project.targetStationId()) && item.isOperational())
                .findFirst().orElse(null);
        var hub = state.commercialHubs().stream().filter(item -> item.id().equals(sourceHubId))
                .findFirst().orElse(null);
        Fleet fleet = ShipMiningProcessor.fleet(state, shipId);
        if (project == null || station == null || hub == null || fleet == null
                || !ownerId.equals(project.ownerEntityId()) || !ownerId.equals(station.ownerEntityId())
                || !ownerId.equals(fleet.ownerEntityId())
                || !station.systemId().equals(project.targetSystemId())
                || !station.systemId().equals(ConstructionMaterials.systemForBody(state, hub.entityId()))
                || !station.systemId().equals(fleet.currentSystemId()) || fleet.ships().size() != 1
                || fleet.hasInterstellarOrder() || fleet.location().inTransit()
                || !atSource(fleet, hub.entityId())) return false;
        var design = state.shipDesigns().stream().filter(item -> item.id()
                .equals(fleet.ships().getFirst().designId())).findFirst().orElse(null);
        return ShipCapabilities.cargo(design)
                && ShipPayloadCapacity.remainingKg(design, fleet.ships().getFirst()) > 0
                && !hasCompetingOrder(state, shipId, fleet);
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var orders = new ArrayList<>(state.orbitalFreightOrders());
        orders.add(OrbitalFreightOrder.construction(ownerId, shipId,
                state.constructionProjects().stream().filter(item -> item.projectId().equals(projectId))
                        .findFirst().orElseThrow().targetStationId(), sourceHubId,
                sourceSurfaceLaunch, projectId, OrbitalFreightOrder.Phase.MONITORING));
        return state.withOrbitalFreightOrders(orders);
    }

    private boolean hasCompetingOrder(GameState state, String shipId, Fleet fleet) {
        return state.tradeRoutes().stream().filter(route -> route.isActive() || !"LOADING".equals(route.phase()))
                    .flatMap(route -> route.assignedFreighterIds().stream()).anyMatch(shipId::equals)
                || state.shipSalvageOrders().stream().anyMatch(order -> order.shipId().equals(shipId))
                || state.shipyardLedger().deployments().containsKey(shipId)
                || fleet.guardOrder() != null || fleet.escortOrder() != null || fleet.interceptOrder() != null
                || com.spaceconquest.engine.ship.ShipRefitPlan.reserved(state, fleet)
                || ShipMiningProcessor.committed(state, shipId)
                || com.spaceconquest.engine.ship.ShipReplacementPlan.committed(state, shipId)
                || !fleet.ships().getFirst().supplyState().orders().isEmpty();
    }

    private boolean blank(String value) { return value == null || value.isBlank(); }

    private boolean atSource(Fleet fleet, String bodyId) {
        var site = sourceSurfaceLaunch ? FleetLocation.Site.surface(bodyId) : FleetLocation.Site.orbit(bodyId);
        return fleet.location().stationaryAt(site);
    }
}
