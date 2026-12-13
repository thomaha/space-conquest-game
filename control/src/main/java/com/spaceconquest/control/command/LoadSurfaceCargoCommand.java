package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.ship.*;

import java.util.HashMap;
import java.util.Map;

/** Buys stock at the surface hub and loads it into a ship already on that body. */
public record LoadSurfaceCargoCommand(String shipId, String bodyId,
                                      String materialId, double quantityKg) implements InvestmentOrderCommand {
    @Override
    public boolean validate(GameState state) {
        if (com.spaceconquest.engine.ship.ShipRefitPlan.reserved(state, shipId)) return false;
        if (state == null || shipId == null || bodyId == null || materialId == null
                || !Double.isFinite(quantityKg) || quantityKg <= 0
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        String bodyId = sourceBody(state);
        Fleet fleet = ShipMiningProcessor.fleet(state, shipId);
        if (fleet == null || fleet.hasInterstellarOrder() || fleet.location().inTransit()
                || !fleet.location().isAt(FleetLocation.Site.surface(bodyId))
                || !fleet.currentSystemId().equals(ConstructionMaterials.systemForBody(state, bodyId)))
            return false;
        ShipInstance ship = fleet.ships().stream().filter(item -> shipId.equals(item.id()))
                .findFirst().orElseThrow();
        if (!fleet.ownerEntityId().equals(ship.ownerEntityId())) return false;
        ShipDesign design = state.shipDesigns().stream()
                .filter(item -> ship.designId().equals(item.id())).findFirst().orElse(null);
        if (design == null || ShipPayloadCapacity.remainingKg(design, ship) + 1e-6 < quantityKg) return false;
        return purchase(state, bodyId, ship.ownerEntityId(),
                Map.of(materialId, quantityKg)).covers(Map.of(materialId, quantityKg));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        Fleet fleet = ShipMiningProcessor.fleet(state, shipId);
        ShipInstance ship = fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElseThrow();
        String sourceBody = sourceBody(state);
        ConstructionMaterials.Purchase purchase = purchase(state,
                sourceBody, owner(state), Map.of(materialId, quantityKg));
        Map<String, Double> cargo = new HashMap<>(ship.storedCargoKg());
        cargo.merge(materialId, quantityKg, Double::sum);
        var loaded = new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(), ship.currentShieldHealth(),
                ship.currentFuelKg(), Map.copyOf(cargo), ship.passengerCount(), ship.passengerRaceId(), ship.transitMode(), ship.powerState(),
                ship.supplyState(), ship.moduleDamage()).withOreInventory(ship.oreInventory().plus(
                com.spaceconquest.engine.industry.OreTransfers.fromBody(state, sourceBody, Map.of(materialId, quantityKg))));
        return FleetReturnTravel.replace(purchase.state(), fleet.withShips(fleet.ships().stream()
                .map(item -> shipId.equals(item.id()) ? loaded : item).toList()));
    }

    private String owner(GameState state) {
        var fleet = ShipMiningProcessor.fleet(state, shipId);
        return fleet == null ? "" : fleet.ships().stream().filter(ship -> shipId.equals(ship.id()))
                .map(ShipInstance::ownerEntityId).findFirst().orElse("");
    }

    private String sourceBody(GameState state) {
        return state.commercialHubs().stream().filter(hub -> bodyId.equals(hub.id()))
                .map(com.spaceconquest.engine.CommercialHub::entityId).findFirst().orElse(bodyId);
    }

    private ConstructionMaterials.Purchase purchase(GameState state, String sourceBody,
            String ownerId, Map<String, Double> bill) {
        boolean hubId = state.commercialHubs().stream().anyMatch(hub -> bodyId.equals(hub.id()));
        return hubId ? ConstructionMaterials.buyUpToAtHub(state, bodyId, ownerId, bill,
                Double.POSITIVE_INFINITY, null)
                : ConstructionMaterials.buyUpTo(state, sourceBody, ownerId, bill);
    }

    @Override public boolean belongsTo(GameState state, String ownerType, String ownerId) {
        return InvestmentOrderPurchaseQuote.belongsToShip(state, shipId, ownerType, ownerId);
    }
}
