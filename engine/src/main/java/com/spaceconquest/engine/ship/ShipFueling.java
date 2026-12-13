package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.logistics.LaunchService;
import com.spaceconquest.engine.market.MarketPurchaseQueue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Purchases drive-specific propellant from a local hub and fills a ship tank. */
public final class ShipFueling {
    private ShipFueling() {}

    public static boolean canRefuel(GameState state, String shipId, String bodyId,
                                    double quantityKg) {
        return refuel(state, shipId, bodyId, quantityKg, null) != state;
    }

    public static boolean canRefuel(GameState state, String shipId, String bodyId,
                                    double quantityKg, String reactorFuelId) {
        return refuel(state, shipId, bodyId, quantityKg, reactorFuelId) != state;
    }

    public static GameState refuel(GameState state, String shipId, String bodyId,
                                   double quantityKg) {
        return refuel(state, shipId, bodyId, quantityKg, null);
    }

    public static GameState refuel(GameState state, String shipId, String bodyId,
                                   double quantityKg, String reactorFuelId) {
        return refuel(state, shipId, bodyId, quantityKg, reactorFuelId, null);
    }

    public static GameState refuel(GameState state, String shipId, String bodyId,
                                   double quantityKg, String reactorFuelId,
                                   MarketPurchaseQueue sharedPurchases) {
        if (ShipRefitPlan.reserved(state, shipId)) return state;
        if (state == null || shipId == null || bodyId == null
                || !Double.isFinite(quantityKg) || quantityKg <= 0.0) return state;
        var selectedHub = state.commercialHubs().stream()
                .filter(hub -> bodyId.equals(hub.id())).findFirst().orElse(null);
        String marketHubId = selectedHub == null ? null : selectedHub.id();
        String locationBodyId = selectedHub == null ? bodyId : selectedHub.entityId();
        Fleet fleet = ShipMiningProcessor.fleet(state, shipId);
        String sourceSystemId = ConstructionMaterials.systemForBody(state, locationBodyId);
        if (sourceSystemId == null) sourceSystemId = state.orbitalStations().stream()
                .filter(station -> locationBodyId.equals(station.id()))
                .map(station -> station.systemId()).findFirst().orElse(null);
        if (sourceSystemId == null) sourceSystemId = state.solarSystems().stream()
                .filter(system -> system.asteroidBelts().stream().anyMatch(belt -> locationBodyId.equals(belt.id())))
                .map(com.spaceconquest.engine.SolarSystem::id).findFirst().orElse(null);
        if (fleet == null || fleet.hasInterstellarOrder() || fleet.location().underway()
                || !fleet.currentSystemId().equals(sourceSystemId))
            return state;
        ShipInstance ship = fleet.ships().stream().filter(item -> shipId.equals(item.id()))
                .findFirst().orElse(null);
        ShipDesign design = ship == null ? null : state.shipDesigns().stream()
                .filter(item -> ship.designId().equals(item.id())).findFirst().orElse(null);
        PropulsionCatalog.Drive drive = design == null ? null
                : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (ship == null || design == null || drive == null
                || !fleet.ownerEntityId().equals(ship.ownerEntityId())
                || !Double.isFinite(ship.currentFuelKg()) || ship.currentFuelKg() < 0.0
                || ship.currentFuelKg() + quantityKg > design.fuelCapacityKg() + 0.000001)
            return state;
        PropulsionCatalog.ReactorFuel reactorFuel = reactorFuelId == null
                ? PropulsionCatalog.preferredReactorFuel(state, drive, ship, design)
                : PropulsionCatalog.reactorFuel(drive.moduleId(), reactorFuelId, design);
        if (reactorFuelId != null && reactorFuel == null) return state;
        double reactorKg = reactorFuel == null ? 0.0 : Math.max(0.0,
                (ship.currentFuelKg() + quantityKg) * reactorFuel.kgPerPropellantKg()
                        - ShipCargoAvailability.ownerCargoKg(state, ship, reactorFuel.materialId()));
        if (reactorKg > ShipPayloadCapacity.remainingKg(design, ship) + 0.000001) return state;
        boolean surface = fleet.location().stationaryAt(FleetLocation.Site.surface(locationBodyId));
        boolean stationHub = StationDockingCapacity.shipAtHangarStation(state, locationBodyId, ship.id())
                || StationServiceOrderProcessor.hasServiceBerth(state, ship.id(), StationServiceOrder.ServiceType.MARKET_REFUEL);
        boolean deepSpaceHub = fleet.location().stationaryAt(FleetLocation.Site.deepSpace(locationBodyId))
                && state.commercialHubs().stream().anyMatch(hub -> locationBodyId.equals(hub.entityId()));
        boolean docked = fleet.location().current().kind() == FleetLocation.Kind.DOCKED;
        if (docked && !stationHub) return state;
        boolean orbit = fleet.location().stationaryAt(FleetLocation.Site.orbit(locationBodyId));
        if (!surface && !orbit && !stationHub && !deepSpaceHub) return state;
        Map<String, Double> request = new HashMap<>();
        request.putAll(drive.propellantMaterials(quantityKg));
        if (reactorKg > 0.0) request.merge(reactorFuel.materialId(), reactorKg, Double::sum);
        ConstructionMaterials.Purchase purchase = marketHubId == null
                ? sharedPurchases == null
                    ? ConstructionMaterials.buyUpTo(state, locationBodyId, ship.ownerEntityId(), request)
                    : ConstructionMaterials.buyComplete(state, locationBodyId, ship.ownerEntityId(), request, sharedPurchases)
                : sharedPurchases == null
                    ? ConstructionMaterials.buyUpToAtHub(state, marketHubId, ship.ownerEntityId(), request,
                            Double.POSITIVE_INFINITY, null)
                    : ConstructionMaterials.buyCompleteAtHub(state, marketHubId, ship.ownerEntityId(), request,
                            sharedPurchases);
        if (!purchase.covers(request)) return state;
        GameState paid = purchase.state();
        if (orbit && !stationHub) {
            LaunchService.Plan launch = LaunchService.choose(paid, locationBodyId,
                    ship.ownerEntityId(), quantityKg + reactorKg, false, false, 0.0);
            if (launch == null) return state;
            GameState beforeLaunch = paid;
            paid = LaunchService.settle(paid, ship.ownerEntityId(), launch, sharedPurchases);
            if (paid == beforeLaunch) return state;
        }
        List<ShipInstance> ships = new ArrayList<>(fleet.ships());
        Map<String, Double> cargo = new HashMap<>(ship.storedCargoKg());
        if (reactorKg > 0.0) cargo.merge(reactorFuel.materialId(), reactorKg, Double::sum);
        ships.set(ships.indexOf(ship), new ShipInstance(ship.id(), ship.designId(),
                ship.ownerEntityId(), ship.currentHullHealth(), ship.currentShieldHealth(),
                ship.currentFuelKg() + quantityKg, Map.copyOf(cargo),
                ship.passengerCount(), ship.passengerRaceId(), ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage()).withOreInventory(ship.oreInventory().adjusted(ship.storedCargoKg(), Map.copyOf(cargo))));
        return FleetReturnTravel.replace(paid, fleet.withShips(ships));
    }

    public static GameState refuelUpTo(GameState state, String shipId, String hubBodyId,
                                       double maximumQuantityKg) {
        return refuelUpTo(state, shipId, hubBodyId, maximumQuantityKg, null);
    }

    public static GameState refuelUpTo(GameState state, String shipId, String hubBodyId,
                                       double maximumQuantityKg, MarketPurchaseQueue sharedPurchases) {
        return refuelUpTo(state, shipId, hubBodyId, maximumQuantityKg, null, sharedPurchases);
    }

    public static GameState refuelUpTo(GameState state, String shipId, String hubBodyId,
            double maximumQuantityKg, String reactorFuelId, MarketPurchaseQueue sharedPurchases) {
        Fleet fleet = ShipMiningProcessor.fleet(state, shipId);
        ShipInstance ship = fleet == null ? null : fleet.ships().stream()
                .filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        ShipDesign design = ship == null ? null : FleetSupplySimulation.design(state, ship);
        if (design == null || !Double.isFinite(maximumQuantityKg) || maximumQuantityKg <= 0) return state;
        double low = 0, high = Math.min(maximumQuantityKg, design.fuelCapacityKg() - ship.currentFuelKg());
        for (int attempt = 0; attempt < 32 && high - low > 1e-6; attempt++) {
            double middle = (low + high) / 2;
            if (canRefuel(state, shipId, hubBodyId, middle, reactorFuelId)) low = middle;
            else high = middle;
        }
        return low <= 1e-6 ? state : refuel(state, shipId, hubBodyId, low, reactorFuelId, sharedPurchases);
    }
}
