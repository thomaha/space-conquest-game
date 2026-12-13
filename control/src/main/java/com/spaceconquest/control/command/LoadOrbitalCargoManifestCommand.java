package com.spaceconquest.control.command;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreTransfers;
import com.spaceconquest.engine.logistics.LaunchService;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.FleetReturnTravel;
import com.spaceconquest.engine.ship.ShipCapabilities;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipMiningProcessor;
import com.spaceconquest.engine.ship.ShipPayloadCapacity;
import com.spaceconquest.engine.ship.ShipRefitPlan;

import java.util.HashMap;
import java.util.Map;

/** Purchases a mixed surface cargo manifest and pays for one launch carrying the combined payload. */
public record LoadOrbitalCargoManifestCommand(String shipId, String sourceId,
        Map<String, Double> requestedKg, LaunchService.Mode requiredMode,
        String requiredProviderId) implements InvestmentOrderCommand {
    public LoadOrbitalCargoManifestCommand(String shipId, String sourceId, Map<String, Double> requestedKg) {
        this(shipId, sourceId, requestedKg, null, null);
    }

    public LoadOrbitalCargoManifestCommand {
        requestedKg = requestedKg == null ? Map.of() : Map.copyOf(requestedKg);
    }

    @Override public boolean validate(GameState state) {
        if (state == null || blank(shipId) || blank(sourceId) || requestedKg.isEmpty()
                || ShipRefitPlan.reserved(state, shipId)
                || !com.spaceconquest.engine.galaxy.CommandLinkCoverage.shipCanReceiveOrders(state, shipId)) return false;
        var transfer = transfer(state);
        if (transfer == null) return false;
        double requestedMass = requestedKg.values().stream().mapToDouble(Double::doubleValue).sum();
        if (!validManifest() || requestedMass <= 0.0
                || requestedMass > ShipPayloadCapacity.remainingKg(transfer.design(), transfer.ship()) + 1e-6)
            return false;
        var purchase = purchase(state, transfer.ship().ownerEntityId(), transfer.bodyId());
        if (!purchase.covers(requestedKg)
                || purchase.totalKg() > ShipPayloadCapacity.remainingKg(transfer.design(), transfer.ship()) + 1e-6)
            return false;
        return LaunchService.choose(purchase.state(), transfer.bodyId(), transfer.ship().ownerEntityId(),
                purchase.totalKg(), false, false, 0.0, requiredMode, requiredProviderId) != null;
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var transfer = transfer(state);
        var purchase = purchase(state, transfer.ship().ownerEntityId(), transfer.bodyId());
        var launch = LaunchService.choose(purchase.state(), transfer.bodyId(), transfer.ship().ownerEntityId(),
                purchase.totalKg(), false, false, 0.0, requiredMode, requiredProviderId);
        GameState paid = LaunchService.settle(purchase.state(), transfer.ship().ownerEntityId(), launch);
        var cargo = new HashMap<>(transfer.ship().storedCargoKg());
        purchase.acquiredSourcesKg().forEach((material, kg) -> cargo.merge(material, kg, Double::sum));
        OreInventory incoming = incomingOre(state, transfer, purchase.acquiredSourcesKg());
        ShipInstance loaded = transfer.ship().withCargo(cargo)
                .withOreInventory(transfer.ship().oreInventory().plus(incoming).aligned(cargo));
        return FleetReturnTravel.replace(paid, transfer.fleet().withShips(transfer.fleet().ships().stream()
                .map(ship -> shipId.equals(ship.id()) ? loaded : ship).toList()));
    }

    private boolean validManifest() {
        return requestedKg.entrySet().stream().allMatch(entry -> entry.getKey() != null
                && !entry.getKey().isBlank() && entry.getValue() != null
                && Double.isFinite(entry.getValue()) && entry.getValue() > 0.0);
    }

    private Transfer transfer(GameState state) {
        Fleet fleet = ShipMiningProcessor.fleet(state, shipId);
        ShipInstance ship = fleet == null ? null : fleet.ships().stream()
                .filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        if (ship == null || fleet.hasInterstellarOrder() || fleet.location().inTransit()
                || !aboveSource(state, fleet, shipId) || !fleet.ownerEntityId().equals(ship.ownerEntityId())) return null;
        ShipDesign design = state.shipDesigns().stream()
                .filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
        if (design == null || !ShipCapabilities.cargo(design)
                || !fleet.currentSystemId().equals(ConstructionMaterials.systemForBody(state, bodyId(state))))
            return null;
        return new Transfer(fleet, ship, design, bodyId(state), selectedHub(state));
    }

    private boolean aboveSource(GameState state, Fleet fleet, String shipId) {
        String body = bodyId(state);
        if (body == null) return false;
        if (!fleet.location().inTransit() && fleet.location().current().kind() == FleetLocation.Kind.ORBIT
                && body.equals(fleet.location().current().entityId())) return true;
        return com.spaceconquest.engine.ship.StationDockingCapacity
                .shipHasStationBerth(state, fleet, shipId, body);
    }

    private ConstructionMaterials.Purchase purchase(GameState state, String ownerId, String bodyId) {
        return selectedHub(state) == null
                ? ConstructionMaterials.buyUpTo(state, bodyId, ownerId, requestedKg,
                ShipPayloadCapacity.remainingKg(transfer(state).design(), transfer(state).ship()), null)
                : ConstructionMaterials.buyUpToAtHub(state, sourceId, ownerId, requestedKg,
                ShipPayloadCapacity.remainingKg(transfer(state).design(), transfer(state).ship()), null);
    }

    private OreInventory incomingOre(GameState state, Transfer transfer, Map<String, Double> sources) {
        CommercialHub hub = transfer.hub();
        return hub == null ? OreTransfers.fromBody(state, transfer.bodyId(), sources)
                : OreTransfers.fromHub(hub, sources);
    }

    private String bodyId(GameState state) {
        return state.commercialHubs().stream().filter(hub -> sourceId.equals(hub.id()))
                .map(CommercialHub::entityId).findFirst().orElse(sourceId);
    }

    private CommercialHub selectedHub(GameState state) {
        return state.commercialHubs().stream().filter(hub -> sourceId.equals(hub.id()))
                .findFirst().orElse(null);
    }

    private boolean blank(String value) { return value == null || value.isBlank(); }

    private record Transfer(Fleet fleet, ShipInstance ship, ShipDesign design, String bodyId,
                            CommercialHub hub) { }

    @Override public boolean belongsTo(GameState state, String ownerType, String ownerId) {
        return InvestmentOrderPurchaseQuote.belongsToShip(state, shipId, ownerType, ownerId);
    }
}
