package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import java.util.HashMap;

/** Transfers owner-supplied fuel from a mining station's physical tank to a docked miner. */
public final class MiningStationFueling {
    private MiningStationFueling() {}

    public static boolean hasCompatibleFuel(GameState state, OrbitalStation station, ShipInstance ship) {
        if (!eligible(state, station, ship)) return false;
        var design = FleetSupplySimulation.design(state, ship);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive == null || drive.propellantMaterials(1).entrySet().stream()
                .anyMatch(item -> station.storedFuelKg().getOrDefault(item.getKey(), 0.0) <= 1e-6)) return false;
        return PropulsionCatalog.reactorFuels(drive.moduleId(), design).isEmpty()
                || PropulsionCatalog.reactorFuels(drive.moduleId(), design).stream()
                .anyMatch(item -> station.storedFuelKg().getOrDefault(item.materialId(), 0.0)
                        + ShipCargoAvailability.ownerCargoKg(state, ship, item.materialId()) > 1e-6);
    }

    public static GameState refuel(GameState state, String stationId, String shipId, double maximumPropellantKg) {
        return refuel(state, stationId, shipId, maximumPropellantKg, null);
    }

    public static GameState refuel(GameState state, String stationId, String shipId, double maximumPropellantKg,
                                   String reactorFuelId) {
        if (state == null || stationId == null || shipId == null || !Double.isFinite(maximumPropellantKg)
                || maximumPropellantKg <= 0) return state;
        var station = state.orbitalStations().stream().filter(item -> stationId.equals(item.id())).findFirst().orElse(null);
        var fleet = ShipMiningProcessor.fleet(state, shipId);
        var ship = fleet == null ? null : fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
        if (!eligible(state, station, ship) || fleet.location().inTransit()
                || !fleet.location().stationaryAt(FleetLocation.Site.docked(stationId))) return state;
        var design = FleetSupplySimulation.design(state, ship);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive == null || ship.currentFuelKg() >= design.fuelCapacityKg() - 1e-6) return state;
        double refill = Math.min(maximumPropellantKg, design.fuelCapacityKg() - ship.currentFuelKg());
        for (var requirement : drive.propellantMaterials(1).entrySet())
            refill = Math.min(refill, station.storedFuelKg().getOrDefault(requirement.getKey(), 0.0) / requirement.getValue());
        double requestedRefill = refill;
        var reactorOptions = PropulsionCatalog.reactorFuels(drive.moduleId(), design).stream();
        var reactor = reactorFuelId == null
                ? reactorOptions.filter(item -> reactorRefillLimit(state, station, ship, item) + 1e-6 >= requestedRefill)
                        .max(java.util.Comparator.comparingDouble(PropulsionCatalog.ReactorFuel::exhaustMultiplier)).orElse(null)
                : reactorOptions.filter(item -> reactorFuelId.equals(item.materialId())).findFirst().orElse(null);
        if (!PropulsionCatalog.reactorFuels(drive.moduleId(), design).isEmpty()) {
            if (reactor == null) return state;
            refill = Math.min(refill, reactorRefillLimit(state, station, ship, reactor));
        }
        double reactorKg = reactor == null ? 0 : Math.max(0,
                (ship.currentFuelKg() + refill) * reactor.kgPerPropellantKg()
                        - ShipCargoAvailability.ownerCargoKg(state, ship, reactor.materialId()));
        if (refill <= 1e-6 || reactorKg > ShipPayloadCapacity.remainingKg(design, ship) + 1e-6) return state;
        var consumed = new HashMap<>(drive.propellantMaterials(refill));
        if (reactorKg > 1e-9) consumed.merge(reactor.materialId(), reactorKg, Double::sum);
        if (consumed.entrySet().stream().anyMatch(item -> station.storedFuelKg().getOrDefault(item.getKey(), 0.0)
                + 1e-6 < item.getValue())) return state;
        var cargo = new HashMap<>(ship.storedCargoKg());
        if (reactorKg > 1e-9) cargo.merge(reactor.materialId(), reactorKg, Double::sum);
        var updatedShip = new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(),
                ship.currentShieldHealth(), ship.currentFuelKg() + refill, cargo, ship.passengerCount(),
                ship.passengerRaceId(), ship.transitMode(), ship.powerState(), ship.supplyState(), ship.moduleDamage())
                .withOreInventory(ship.oreInventory().adjusted(ship.storedCargoKg(), cargo));
        var updatedStation = station.removeFuel(consumed);
        var stations = state.orbitalStations().stream().map(item -> stationId.equals(item.id()) ? updatedStation : item).toList();
        return FleetReturnTravel.replace(state.toBuilder().orbitalStations(stations).build(), fleet.withShips(fleet.ships()
                .stream().map(item -> shipId.equals(item.id()) ? updatedShip : item).toList()));
    }

    private static double reactorRefillLimit(GameState state, OrbitalStation station, ShipInstance ship,
                                             PropulsionCatalog.ReactorFuel reactor) {
        double available = station.storedFuelKg().getOrDefault(reactor.materialId(), 0.0)
                + ShipCargoAvailability.ownerCargoKg(state, ship, reactor.materialId());
        return Math.max(0, available / reactor.kgPerPropellantKg() - ship.currentFuelKg());
    }

    private static boolean eligible(GameState state, OrbitalStation station, ShipInstance ship) {
        if (station == null || ship == null || !StationDockingCapacity.hasDockingService(station)
                || !station.ownerEntityId().equals(ship.ownerEntityId()) || station.fuelStorageCapacityKg() <= 0
                || !StationServiceOrderProcessor.hasServiceBerth(state, ship.id(),
                        StationServiceOrder.ServiceType.STATION_FUEL)) return false;
        return FleetSupplySimulation.design(state, ship) != null;
    }
}
