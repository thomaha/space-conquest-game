package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;
import com.spaceconquest.engine.logistics.LaunchService;
import com.spaceconquest.engine.market.MarketPurchaseQueue;
import java.util.HashMap;
import java.util.Map;

/** Atomic paid electrical fuel purchases. Does not borrow freight or main-drive reserves. */
public final class ShipPowerResupply {
    private ShipPowerResupply() {}

    public static GameState buy(GameState state, String shipId, String bodyId, String fuelId, double kg) {
        return buy(state, shipId, bodyId, fuelId, kg, null);
    }

    public static GameState buy(GameState state, String shipId, String bodyId, String fuelId, double kg,
                                MarketPurchaseQueue sharedPurchases) {
        if (ShipRefitPlan.reserved(state, shipId)) return state;
        if (state == null || shipId == null || bodyId == null || fuelId == null || !Double.isFinite(kg) || kg <= 0)
            return state;
        var selectedHub = state.commercialHubs().stream()
                .filter(hub -> bodyId.equals(hub.id())).findFirst().orElse(null);
        String hubId = selectedHub == null ? null : selectedHub.id();
        String locationBodyId = selectedHub == null ? bodyId : selectedHub.entityId();
        Fleet fleet = ShipMiningProcessor.fleet(state, shipId);
        if (fleet == null || fleet.hasInterstellarOrder() || fleet.location().underway()) return state;
        ShipInstance ship = fleet.ships().stream().filter(item -> item.id().equals(shipId)).findFirst().orElseThrow();
        ShipDesign design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
        if (design == null || design.powerProfile() == null || !ship.ownerEntityId().equals(fleet.ownerEntityId())) return state;
        ShipPowerProfile profile = design.powerProfile();
        ShipPowerProfile.Fuel fuel = profile.fuels().get(fuelId);
        if (fuel == null) return state;
        ShipPowerState power = ShipPowerProcessor.reserves(ship);
        boolean reactor = fuel.oxidizerId() == null;
        if (reactor ? profile.fissionKw() <= 0 : profile.chemicalKw() <= 0) return state;
        String selected = reactor ? power.reactorFuel() : power.chemicalMixture();
        Map<String, Double> stored = new HashMap<>(power.generatorMaterialsKg());
        // Changing feed requires an empty compartment, including leftover oxidizer.
        double occupied = compartmentMass(profile, power, reactor);
        if (!fuelId.equals(selected) && occupied > .000001) return state;
        if (occupied + kg > (reactor ? profile.reactorTankKg() : profile.generatorTankKg()) + .000001) return state;
        String sourceSystem = ConstructionMaterials.systemForBody(state, locationBodyId);
        if (sourceSystem == null) sourceSystem = state.orbitalStations().stream().filter(station -> station.id().equals(locationBodyId))
                .map(station -> station.systemId()).findFirst().orElse(null);
        if (!fleet.currentSystemId().equals(sourceSystem)) return state;
        boolean surface = fleet.location().stationaryAt(FleetLocation.Site.surface(locationBodyId));
        boolean dock = fleet.location().stationaryAt(FleetLocation.Site.docked(locationBodyId));
        boolean orbit = fleet.location().stationaryAt(FleetLocation.Site.orbit(locationBodyId))
                || state.orbitalStations().stream().anyMatch(station -> locationBodyId.equals(station.planetOrbitId())
                && fleet.location().stationaryAt(FleetLocation.Site.docked(station.id())));
        if (!surface && !dock && !orbit) return state;
        var request = fuel.materials(kg);
        var purchase = hubId == null
                ? sharedPurchases == null
                    ? ConstructionMaterials.buyUpTo(state, locationBodyId, ship.ownerEntityId(), request)
                    : ConstructionMaterials.buyComplete(state, locationBodyId, ship.ownerEntityId(), request, sharedPurchases)
                : sharedPurchases == null
                    ? ConstructionMaterials.buyUpToAtHub(state, hubId, ship.ownerEntityId(), request,
                            Double.POSITIVE_INFINITY, null)
                    : ConstructionMaterials.buyCompleteAtHub(state, hubId, ship.ownerEntityId(), request,
                            sharedPurchases);
        if (!purchase.covers(request)) return state;
        GameState paid = purchase.state();
        if (orbit) {
            var launch = LaunchService.choose(paid, locationBodyId, ship.ownerEntityId(), kg, false, false, 0);
            if (launch == null) return state;
            GameState beforeLaunch = paid;
            paid = LaunchService.settle(paid, ship.ownerEntityId(), launch, sharedPurchases);
            if (paid == beforeLaunch) return state;
        }
        request.forEach((material, amount) -> stored.merge(material, amount, Double::sum));
        var next = new ShipPowerState(stored, reactor ? power.chemicalMixture() : fuelId,
                reactor ? fuelId : power.reactorFuel(), power.batteryChargeKwh(), power.arraysDeployed(),
                power.arrayCondition(), power.orientationFraction(), power.unmetEssentialHours(),
                power.unmetDriveKwh(), power.unmetCargoKwh(), power.lastUnmetEssentialKwh(), power.chargedInputKwhToday(),
                power.cargoPreservation(), power.rescueStatus(), power.shedServices());
        return replace(paid, ship.withPowerState(next));
    }

    private static double compartmentMass(ShipPowerProfile profile, ShipPowerState state, boolean reactor) {
        return state.generatorMaterialsKg().entrySet().stream().filter(entry -> profile.fuels().values().stream()
                .filter(fuel -> (fuel.oxidizerId() == null) == reactor)
                .anyMatch(fuel -> entry.getKey().equals(fuel.materialId()) || entry.getKey().equals(fuel.oxidizerId())))
                .mapToDouble(Map.Entry::getValue).sum();
    }

    public static GameState replace(GameState state, ShipInstance updated) {
        var fleet = ShipMiningProcessor.fleet(state, updated.id());
        if (fleet == null) return state;
        return FleetReturnTravel.replace(state, fleet.withShips(fleet.ships().stream()
                .map(ship -> ship.id().equals(updated.id()) ? updated : ship).toList()));
    }

    /** Route automation pays for a conservative maneuver and arrival reserve before leaving its local hub. */
    public static GameState prepareLocal(GameState state, Fleet fleet, FleetLocation.Site destination) {
        GameState current = state;
        String source = fleet.location().current().entityId();
        // Purchased fuel adds mass and can extend a low-thrust maneuver. Recheck bounded paid previews.
        for (int pass = 0; pass < 4; pass++) {
            Fleet updated = current.fleets().stream().filter(item -> item.id().equals(fleet.id())).findFirst().orElse(null);
            if (updated == null) return current;
            var plan = LocalTravel.plan(current, updated, destination);
            double days = plan == null ? FleetLocation.travelDays(updated.location().current(), destination) : plan.days();
            double burnHours = plan != null && plan.physical() != null
                    ? (plan.physical().trajectory().accelerationSeconds() + plan.physical().trajectory().brakingSeconds()) / 3600
                    : Math.ceil(days) * 24;
            GameState supplied = prepareLocalFuel(current, updated, source, Math.ceil(days) * 24, burnHours);
            if (supplied == current) return current;
            current = supplied;
        }
        return current;
    }

    private static GameState prepareLocalFuel(GameState state, Fleet fleet, String source, double hours, double burnHours) {
        GameState current = state;
        for (ShipInstance ship : fleet.ships()) {
            ShipDesign design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId())).findFirst().orElse(null);
            if (design == null || design.powerProfile() == null) continue;
            var profile = design.powerProfile();
            var power = ShipPowerProcessor.reserves(ship);
            String feed = profile.chemicalKw() > 0 ? power.chemicalMixture() : power.reactorFuel();
            var fuel = profile.fuels().get(feed);
            if (profile.chemicalKw() + profile.fissionKw() <= 0 || fuel == null) continue;
            double energy = (profile.essentialKw(ship, design) + ShipPowerProcessor.cargoKw(profile, ship, design))
                    * hours + profile.driveKw() * burnHours + (profile.essentialKw(ship, design)
                    + ShipPowerProcessor.cargoKw(profile, ship, design)) * ShipPowerProcessor.ARRIVAL_RESERVE_HOURS;
            double needed = energy / fuel.kwhPerKg() * 1.05 - compartmentMass(profile, power, fuel.oxidizerId() == null);
            double capacity = fuel.oxidizerId() == null ? profile.reactorTankKg() : profile.generatorTankKg();
            needed = Math.min(needed, capacity - compartmentMass(profile, power, fuel.oxidizerId() == null));
            if (needed > .000001) current = buy(current, ship.id(), source, feed, needed);
        }
        return current;
    }
}
