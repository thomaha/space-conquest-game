package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.logistics.TradeRoute;
import com.spaceconquest.engine.ship.ShipRole;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Command to establish an automated cargo trade route between commercial hubs.
 */
public record CreateTradeRouteCommand(
        String ownerEntityId,
        String name,
        String originEntityId,
        String destinationEntityId,
        String materialId,
        double transferAmountPerTurnKg,
        double minSourceThresholdKg,
        double maxDestinationCapacityKg,
        List<String> assignedFreighterIds,
        boolean roaming
) implements GameCommand {

    public CreateTradeRouteCommand(String ownerEntityId, String name, String originEntityId, String destinationEntityId,
                                   String materialId, double transferAmountPerTurnKg, double minSourceThresholdKg,
                                   double maxDestinationCapacityKg, List<String> assignedFreighterIds) {
        this(ownerEntityId, name, originEntityId, destinationEntityId, materialId, transferAmountPerTurnKg,
                minSourceThresholdKg, maxDestinationCapacityKg, assignedFreighterIds, false);
    }

    @Override
    public boolean validate(GameState state) {
        if (state == null || ownerEntityId == null || originEntityId == null
                || destinationEntityId == null || materialId == null
                || assignedFreighterIds == null || assignedFreighterIds.size() != 1) {
            return false;
        }
        String candidateShipId = assignedFreighterIds.getFirst();
        if (candidateShipId == null || candidateShipId.isBlank()) return false;
        if (!com.spaceconquest.engine.galaxy.CommandLinkCoverage
                .shipCanReceiveOrders(state, candidateShipId)) return false;
        if (state.shipSalvageOrders().stream().anyMatch(order -> order.shipId().equals(candidateShipId))) return false;
        boolean fleetHasSalvager = Stream.concat(state.fleets().stream(), state.independentShips().stream()
                        .map(com.spaceconquest.engine.ship.IndependentShip::asFleetProxy))
                .filter(fleet -> fleet.ships().stream().anyMatch(ship -> candidateShipId.equals(ship.id())))
                .anyMatch(fleet -> fleet.ships().stream().anyMatch(ship -> state.shipSalvageOrders().stream()
                        .anyMatch(order -> order.shipId().equals(ship.id()))));
        if (fleetHasSalvager) return false;
        if ((!roaming && originEntityId.equals(destinationEntityId))
                || (state.corporations().stream().noneMatch(item -> ownerEntityId.equals(item.id()))
                && state.empires().stream().noneMatch(item -> ownerEntityId.equals(item.id())))
                || state.commercialHubs().stream().noneMatch(hub -> originEntityId.equals(hub.id()))
                || state.commercialHubs().stream().noneMatch(hub -> destinationEntityId.equals(hub.id()))) {
            return false;
        }
        var miningBase = state.asteroidMiningBases().stream().filter(base -> state.commercialHubs().stream()
                .anyMatch(hub -> originEntityId.equals(hub.id()) && base.beltId().equals(hub.entityId())))
                .findFirst().orElse(null);
        if (miningBase != null && !ownerEntityId.equals(miningBase.ownerEntityId())) return false;
        if (!Double.isFinite(transferAmountPerTurnKg) || transferAmountPerTurnKg <= 0
                || !Double.isFinite(minSourceThresholdKg) || minSourceThresholdKg < 0
                || !Double.isFinite(maxDestinationCapacityKg) || maxDestinationCapacityKg <= 0)
            return false;
        String shipId = candidateShipId;
        if (shipId == null || shipId.isBlank()) return false;
        if (com.spaceconquest.engine.ship.ShipRefitPlan.reserved(state, shipId)) return false;
        if (state.tradeRoutes().stream().anyMatch(route -> route.carrierCommitted()
                && route.assignedFreighterIds().contains(shipId))) return false;
        var carrierFleets = Stream.concat(state.fleets().stream(), state.independentShips().stream()
                .map(com.spaceconquest.engine.ship.IndependentShip::asFleetProxy));
        boolean fleetIsCommitted = carrierFleets.filter(fleet ->
                fleet.ships().stream().anyMatch(ship -> shipId.equals(ship.id())))
                .anyMatch(fleet -> state.tradeRoutes().stream().filter(TradeRoute::carrierCommitted)
                        .flatMap(route -> route.assignedFreighterIds().stream())
                        .anyMatch(assigned -> fleet.ships().stream()
                                .anyMatch(ship -> assigned.equals(ship.id()))));
        if (fleetIsCommitted) return false;
        return Stream.concat(state.fleets().stream(), state.independentShips().stream()
                        .map(com.spaceconquest.engine.ship.IndependentShip::asFleetProxy))
                .filter(fleet -> ownerEntityId.equals(fleet.ownerEntityId()))
                .flatMap(fleet -> fleet.ships().stream())
                .anyMatch(ship -> shipId.equals(ship.id())
                        && ownerEntityId.equals(ship.ownerEntityId())
                        && state.shipDesigns().stream().anyMatch(design ->
                        design.id().equals(ship.designId())
                                && com.spaceconquest.engine.ship.ShipCapabilities.cargo(design)));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;

        String routeId = "route_" + UUID.randomUUID().toString().substring(0, 8);
        String routeName = name != null && !name.isEmpty() ? name : "Automated " + materialId + " Route";

        TradeRoute newRoute = new TradeRoute(
                routeId, routeName, ownerEntityId, originEntityId, destinationEntityId,
                materialId, transferAmountPerTurnKg, minSourceThresholdKg,
                maxDestinationCapacityKg > 0 ? maxDestinationCapacityKg : 50000.0,
                assignedFreighterIds != null ? assignedFreighterIds : List.of(),
                0.0, true
        ).withRoaming(roaming);

        List<TradeRoute> updated = new ArrayList<>(state.tradeRoutes());
        updated.add(newRoute);

        return state.toBuilder()
                .tradeRoutes(updated)
                .build();
    }
}
