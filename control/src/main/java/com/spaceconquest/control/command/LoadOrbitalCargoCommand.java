package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.logistics.LaunchService;
import com.spaceconquest.engine.ship.*;

import java.util.HashMap;
import java.util.Map;

/** Purchases local surface stock and lifts it into an owned orbital transport. */
public record LoadOrbitalCargoCommand(String shipId, String sourceBodyId,
                                      String materialId, double quantityKg,
                                      LaunchService.Mode requiredMode,
                                      String requiredProviderId) implements InvestmentOrderCommand {
    public LoadOrbitalCargoCommand(String shipId, String sourceBodyId,
                                   String materialId, double quantityKg) {
        this(shipId, sourceBodyId, materialId, quantityKg, null, null);
    }

    public LoadOrbitalCargoCommand(String shipId, String sourceBodyId,
                                   String materialId, double quantityKg,
                                   LaunchService.Mode requiredMode) {
        this(shipId, sourceBodyId, materialId, quantityKg, requiredMode, null);
    }
    @Override
    public boolean validate(GameState state) {
        if (com.spaceconquest.engine.ship.ShipRefitPlan.reserved(state, shipId)) return false;
        if (state == null || shipId == null || sourceBodyId == null || materialId == null
                || !Double.isFinite(quantityKg) || quantityKg <= 0.0
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        String bodyId = sourceBody(state);
        Fleet fleet = fleet(state);
        ShipInstance ship = ship(fleet);
        if (ship == null || fleet.hasInterstellarOrder() || fleet.location().inTransit()
                || !aboveSource(state, fleet, shipId)
                || !fleet.ownerEntityId().equals(ship.ownerEntityId())
                || !cargoEligible(state, ship)
                || !fleet.currentSystemId().equals(ConstructionMaterials.systemForBody(state,
                bodyId)) || ConstructionMaterials.bodyForSystem(state,
                fleet.currentSystemId(), bodyId) == null) return false;
        ShipDesign design = state.shipDesigns().stream()
                .filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
        if (design == null || ShipPayloadCapacity.remainingKg(design, ship) + 1e-6 < quantityKg) return false;
        ConstructionMaterials.Purchase purchase = purchase(state, bodyId, ship.ownerEntityId());
        if (!purchase.covers(Map.of(materialId, quantityKg))) return false;
        return LaunchService.choose(purchase.state(), bodyId,
                ship.ownerEntityId(), quantityKg, false, false, 0.0,
                requiredMode, requiredProviderId) != null;
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        Fleet fleet = fleet(state);
        ShipInstance ship = ship(fleet);
        String bodyId = sourceBody(state);
        ConstructionMaterials.Purchase purchase = purchase(state, bodyId, ship.ownerEntityId());
        LaunchService.Plan launch = LaunchService.choose(purchase.state(), bodyId,
                ship.ownerEntityId(), quantityKg, false, false, 0.0,
                requiredMode, requiredProviderId);
        GameState paid = LaunchService.settle(purchase.state(), ship.ownerEntityId(), launch);
        Map<String, Double> cargo = new HashMap<>(ship.storedCargoKg());
        cargo.merge(materialId, quantityKg, Double::sum);
        var loaded = new ShipInstance(ship.id(), ship.designId(),
                ship.ownerEntityId(), ship.currentHullHealth(), ship.currentShieldHealth(),
                ship.currentFuelKg(), Map.copyOf(cargo), ship.passengerCount(),
                ship.passengerRaceId(), ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage())
                .withOreInventory(ship.oreInventory().plus(com.spaceconquest.engine.industry.OreTransfers.fromBody(
                state, bodyId, Map.of(materialId, quantityKg))));
        return FleetReturnTravel.replace(paid, fleet.withShips(fleet.ships().stream()
                .map(item -> shipId.equals(item.id()) ? loaded : item).toList()));
    }

    private Fleet fleet(GameState state) {
        return ShipMiningProcessor.fleet(state, shipId);
    }

    private boolean cargoEligible(GameState state, ShipInstance ship) {
        if (ConstructionMaterials.isOrbitalTransport(state, ship)) return true;
        return state.shipDesigns().stream().filter(design -> design.id().equals(ship.designId()))
                .anyMatch(design -> design.equippedModuleIds().stream()
                        .map(id -> com.spaceconquest.engine.ship.CombatModuleCatalog.module(design, id))
                        .filter(java.util.Objects::nonNull).anyMatch(module -> materialId.equals(module.ammunitionId())));
    }

    private ShipInstance ship(Fleet fleet) {
        return fleet == null ? null : fleet.ships().stream()
                .filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
    }

    private boolean aboveSource(GameState state, Fleet fleet, String shipId) {
        String bodyId = sourceBody(state);
        if (!fleet.location().inTransit() && fleet.location().current().kind() == FleetLocation.Kind.ORBIT
                && bodyId.equals(fleet.location().current().entityId())) return true;
        return com.spaceconquest.engine.ship.StationDockingCapacity
                .shipHasStationBerth(state, fleet, shipId, bodyId);
    }

    private String sourceBody(GameState state) {
        return state.commercialHubs().stream().filter(hub -> sourceBodyId.equals(hub.id()))
                .map(com.spaceconquest.engine.CommercialHub::entityId).findFirst().orElse(sourceBodyId);
    }

    private ConstructionMaterials.Purchase purchase(GameState state, String bodyId, String ownerId) {
        Map<String, Double> bill = Map.of(materialId, quantityKg);
        boolean hubId = state.commercialHubs().stream().anyMatch(hub -> sourceBodyId.equals(hub.id()));
        return hubId ? ConstructionMaterials.buyUpToAtHub(state, sourceBodyId, ownerId, bill,
                Double.POSITIVE_INFINITY, null)
                : ConstructionMaterials.buyUpTo(state, bodyId, ownerId, bill);
    }

    @Override public boolean belongsTo(GameState state, String ownerType, String ownerId) {
        return InvestmentOrderPurchaseQuote.belongsToShip(state, shipId, ownerType, ownerId);
    }

}
