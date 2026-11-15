package com.spaceconquest.engine;

import com.spaceconquest.engine.ship.*;
import java.util.HashMap;
import java.util.Map;

/** Shared fuel-reserve planning and transfer for queued commands and automatic miner servicing. */
public final class AsteroidMiningBaseFueling {
    public record Plan(double propellantKg, String reactorFuelId, double reactorFuelKg,
                       Map<String, Double> reserveMaterials) {
        public Plan { reserveMaterials = Map.copyOf(reserveMaterials); }
    }

    private AsteroidMiningBaseFueling() {}

    public static Plan plan(GameState state, String baseId, String shipId, double maximumPropellantKg) {
        if (state == null || baseId == null || shipId == null || !Double.isFinite(maximumPropellantKg)
                || maximumPropellantKg <= 0 || ShipRefitPlan.reserved(state, shipId)) return null;
        var base = state.asteroidMiningBases().stream().filter(item -> baseId.equals(item.id())).findFirst().orElse(null);
        var fleet = ShipMiningProcessor.fleet(state, shipId);
        var ship = fleet == null ? null : fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        var design = ship == null ? null : FleetSupplySimulation.design(state, ship);
        if (!atBase(fleet, base) || ship == null || design == null || !base.ownerEntityId().equals(ship.ownerEntityId())) return null;
        var drive = PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive == null || !Double.isFinite(ship.currentFuelKg()) || ship.currentFuelKg() < 0
                || ship.currentFuelKg() >= design.fuelCapacityKg() - 1e-6) return null;
        double refillKg = Math.min(maximumPropellantKg, design.fuelCapacityKg() - ship.currentFuelKg());
        refillKg = limitByPropellantStock(base, drive, refillKg);
        var reactor = bestReactorFeed(base, ship, design, drive, refillKg);
        if (!PropulsionCatalog.reactorFuels(drive.moduleId(), design).isEmpty() && reactor == null) return null;
        double reactorKg = reactor == null ? 0 : Math.max(0,
                (ship.currentFuelKg() + refillKg) * reactor.kgPerPropellantKg()
                        - ship.storedCargoKg().getOrDefault(reactor.materialId(), 0.0));
        double cargoMass = cargoMass(ship);
        if (refillKg <= 1e-6 || cargoMass + reactorKg > design.maxCargoMassKg() + 1e-6) return null;
        return reservePlan(base, drive, reactor, refillKg, reactorKg);
    }

    public static GameState refuel(GameState state, String baseId, String shipId, double maximumPropellantKg) {
        var plan = plan(state, baseId, shipId, maximumPropellantKg);
        if (plan == null) return state;
        var base = state.asteroidMiningBases().stream().filter(item -> baseId.equals(item.id())).findFirst().orElseThrow();
        var fleet = ShipMiningProcessor.fleet(state, shipId);
        var ship = fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElseThrow();
        var cargo = new HashMap<>(ship.storedCargoKg());
        if (plan.reactorFuelKg() > 1e-9) cargo.merge(plan.reactorFuelId(), plan.reactorFuelKg(), Double::sum);
        var updatedShip = new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(),
                ship.currentShieldHealth(), ship.currentFuelKg() + plan.propellantKg(), cargo, ship.passengerCount(),
                ship.passengerRaceId(), ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage())
                .withOreInventory(ship.oreInventory().adjusted(ship.storedCargoKg(), cargo));
        var bases = state.asteroidMiningBases().stream().map(item -> item.id().equals(base.id())
                ? item.removeFuel(plan.reserveMaterials()) : item).toList();
        return FleetReturnTravel.replace(state.toBuilder().asteroidMiningBases(bases).build(), fleet.withShips(
                fleet.ships().stream().map(item -> shipId.equals(item.id()) ? updatedShip : item).toList()));
    }

    private static boolean atBase(Fleet fleet, AsteroidMiningBase base) {
        return fleet != null && base != null && !fleet.hasInterstellarOrder()
                && base.systemId().equals(fleet.currentSystemId())
                && fleet.location().stationaryAt(FleetLocation.Site.deepSpace(base.beltId()));
    }

    private static double limitByPropellantStock(AsteroidMiningBase base, PropulsionCatalog.Drive drive, double quantity) {
        double result = quantity;
        for (var requirement : drive.propellantMaterials(1).entrySet())
            result = Math.min(result, base.fuelKg(requirement.getKey()) / requirement.getValue());
        return result;
    }

    private static PropulsionCatalog.ReactorFuel bestReactorFeed(AsteroidMiningBase base,
            ShipInstance ship, ShipDesign design, PropulsionCatalog.Drive drive, double refillKg) {
        double cargoRoom = Math.max(0, design.maxCargoMassKg() - cargoMass(ship));
        return PropulsionCatalog.reactorFuels(drive.moduleId(), design).stream()
                .filter(item -> reactorReserveCovers(base, ship, item, refillKg))
                .filter(item -> reactorCargoFits(base, ship, item, refillKg, cargoRoom))
                .max(java.util.Comparator.comparingDouble(PropulsionCatalog.ReactorFuel::exhaustMultiplier)).orElse(null);
    }

    private static boolean reactorReserveCovers(AsteroidMiningBase base, ShipInstance ship,
                                                  PropulsionCatalog.ReactorFuel reactor, double refillKg) {
        double needed = Math.max(0, (ship.currentFuelKg() + refillKg) * reactor.kgPerPropellantKg()
                - ship.storedCargoKg().getOrDefault(reactor.materialId(), 0.0));
        return base.fuelKg(reactor.materialId()) + 1e-6 >= needed;
    }

    private static boolean reactorCargoFits(AsteroidMiningBase base, ShipInstance ship,
            PropulsionCatalog.ReactorFuel reactor, double refillKg, double cargoRoom) {
        double needed = Math.max(0, (ship.currentFuelKg() + refillKg) * reactor.kgPerPropellantKg()
                - ship.storedCargoKg().getOrDefault(reactor.materialId(), 0.0));
        return needed <= cargoRoom + 1e-6;
    }

    private static double cargoMass(ShipInstance ship) {
        return ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + ship.passengerCount() * 80.0;
    }

    private static Plan reservePlan(AsteroidMiningBase base, PropulsionCatalog.Drive drive,
            PropulsionCatalog.ReactorFuel reactor, double refillKg, double reactorKg) {
        var required = new HashMap<>(drive.propellantMaterials(refillKg));
        if (reactorKg > 1e-9) required.merge(reactor.materialId(), reactorKg, Double::sum);
        if (required.entrySet().stream().anyMatch(entry -> base.fuelKg(entry.getKey()) + 1e-6 < entry.getValue())) return null;
        return new Plan(refillKg, reactor == null ? null : reactor.materialId(), reactorKg, required);
    }
}
