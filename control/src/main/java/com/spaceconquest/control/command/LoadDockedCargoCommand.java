package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.ship.*;
import java.util.*;

/** Paid transfer of goods already at the ship's docked orbital hub. */
public record LoadDockedCargoCommand(String shipId, String stationId, String materialId, double quantityKg)
        implements InvestmentOrderCommand {
    private Fleet fleet(GameState state) { return ShipMiningProcessor.fleet(state, shipId); }
    @Override public boolean validate(GameState state) {
        if (state == null || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        if (com.spaceconquest.engine.ship.ShipRefitPlan.reserved(state, shipId)) return false;
        if (shipId == null || stationId == null || materialId == null || !Double.isFinite(quantityKg) || quantityKg <= 0) return false;
        String station = stationEntity(state);
        var fleet = fleet(state);
        if (fleet == null || station == null || fleet.hasInterstellarOrder() || fleet.location().inTransit()
                || !fleet.location().stationaryAt(FleetLocation.Site.docked(station))
                || state.orbitalStations().stream().noneMatch(item -> station.equals(item.id())
                && fleet.currentSystemId().equals(item.systemId()) && item.isOperational()
                && StationDockingCapacity.hasDockingService(item))
                || !StationDockingCapacity.shipHasStationBerth(state, fleet, shipId, station)) return false;
        var ship = fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElseThrow(); var design = FleetSupplySimulation.design(state, ship);
        if (!fleet.ownerEntityId().equals(ship.ownerEntityId()) || design == null || !ship.ownerEntityId().equals(design.ownerEntityId())
                || ShipPayloadCapacity.remainingKg(design, ship) + 1e-6 < quantityKg) return false;
        return purchase(state, ship.ownerEntityId()).covers(Map.of(materialId, quantityKg));
    }
    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var fleet = fleet(state); var ship = fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElseThrow();
        var paid = purchase(state, ship.ownerEntityId()).state();
        var cargo = new HashMap<>(ship.storedCargoKg()); cargo.merge(materialId, quantityKg, Double::sum);
        var loaded = new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(), ship.currentShieldHealth(), ship.currentFuelKg(), cargo,
                ship.passengerCount(), ship.passengerRaceId(), ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage()).withOreInventory(ship.oreInventory().plus(com.spaceconquest.engine.industry.OreTransfers.fromBody(state, stationEntity(state), Map.of(materialId, quantityKg))));
        return FleetReturnTravel.replace(paid, fleet.withShips(fleet.ships().stream().map(item -> shipId.equals(item.id()) ? loaded : item).toList()));
    }

    private String stationEntity(GameState state) {
        var exactHub = state.commercialHubs().stream().filter(hub -> stationId.equals(hub.id()))
                .findFirst().orElse(null);
        return exactHub == null ? stationId : exactHub.entityId();
    }

    private ConstructionMaterials.Purchase purchase(GameState state, String ownerId) {
        var hub = state.commercialHubs().stream().filter(item -> stationId.equals(item.id()))
                .findFirst().orElse(null);
        return hub == null ? ConstructionMaterials.buyUpTo(state, stationId, ownerId,
                Map.of(materialId, quantityKg))
                : ConstructionMaterials.buyUpToAtHub(state, hub.id(), ownerId,
                Map.of(materialId, quantityKg), Double.POSITIVE_INFINITY, null);
    }

    @Override public boolean belongsTo(GameState state, String ownerType, String ownerId) {
        return InvestmentOrderPurchaseQuote.belongsToShip(state, shipId, ownerType, ownerId);
    }
}
