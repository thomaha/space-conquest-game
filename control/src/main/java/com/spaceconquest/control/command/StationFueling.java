package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.macrostructure.StationModule;
import com.spaceconquest.engine.ship.*;
import java.util.*;

/** Shared validation and transfer calculations for station-held propellant. */
final class StationFueling {
    record Transfer(Fleet fleet, ShipInstance ship, ShipDesign design,
                    PropulsionCatalog.Drive drive, Map<String, Double> materials, String reactorFuelId,
                    double reactorCargoKg) {}

    private StationFueling() {}

    static OrbitalStation station(GameState state, String stationId) {
        return state.orbitalStations().stream().filter(item -> stationId.equals(item.id())).findFirst().orElse(null);
    }

    static Fleet fleet(GameState state, String shipId) {
        var fleet = state.fleets().stream().filter(item -> item.ships().stream()
                .anyMatch(ship -> shipId.equals(ship.id())))
                .findFirst().orElse(null);
        if (fleet != null) return fleet;
        return state.independentShips().stream().filter(item -> shipId.equals(item.id()))
                .map(IndependentShip::asFleetProxy).findFirst().orElse(null);
    }

    static ShipInstance ship(Fleet fleet, String shipId) {
        return fleet == null ? null : fleet.ships().stream().filter(ship -> shipId.equals(ship.id())).findFirst().orElse(null);
    }

    static boolean docksideFuelService(OrbitalStation station) {
        return station != null && station.isOperational() && station.fuelStorageCapacityKg() > 0
                && station.modules().stream().anyMatch(module -> module.isOnline()
                && StationModule.TYPE_CIVILIAN_HANGAR.equalsIgnoreCase(module.type()));
    }

    static Set<String> knownFuelIds() {
        var ids = new HashSet<String>();
        for (String driveId : PropulsionCatalog.availableMainDriveIds()) {
            var drive = PropulsionCatalog.drive(driveId);
            if (drive != null) {
                ids.addAll(drive.propellantMaterials(1).keySet());
                PropulsionCatalog.reactorFuels(driveId).forEach(fuel -> ids.add(fuel.materialId()));
            }
        }
        return Set.copyOf(ids);
    }

    static Transfer refuel(GameState state, String ownerId, String shipId, String stationId,
                           double quantityKg, String reactorFuelId) {
        if (state == null || ownerId == null || shipId == null || !Double.isFinite(quantityKg) || quantityKg <= 0) return null;
        var station = station(state, stationId);
        var fleet = fleet(state, shipId);
        var ship = ship(fleet, shipId);
        var design = ship == null ? null : state.shipDesigns().stream()
                .filter(item -> ship.designId().equals(item.id())).findFirst().orElse(null);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (!docksideFuelService(station) || !ownerId.equals(station.ownerEntityId())
                || fleet == null || fleet.hasInterstellarOrder() || !station.systemId().equals(fleet.currentSystemId())
                || !fleet.location().stationaryAt(FleetLocation.Site.docked(station.id()))
                || ship == null || !ownerId.equals(ship.ownerEntityId()) || design == null || drive == null
                || !Double.isFinite(ship.currentFuelKg()) || ship.currentFuelKg() < 0
                || ship.currentFuelKg() + quantityKg > design.fuelCapacityKg() + 1e-6) return null;
        var reactor = reactorFuelId == null ? PropulsionCatalog.preferredReactorFuel(drive, ship, design)
                : PropulsionCatalog.reactorFuel(drive.moduleId(), reactorFuelId, design);
        if (reactorFuelId != null && reactor == null) return null;
        var requested = new HashMap<>(drive.propellantMaterials(quantityKg));
        double reactorCargoKg = 0;
        if (reactor != null) {
            reactorCargoKg = Math.max(0, (ship.currentFuelKg() + quantityKg) * reactor.kgPerPropellantKg()
                    - ship.storedCargoKg().getOrDefault(reactor.materialId(), 0.0));
            if (reactorCargoKg > 0) requested.merge(reactor.materialId(), reactorCargoKg, Double::sum);
        }
        if (ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum() + reactorCargoKg
                > design.maxCargoMassKg() + 1e-6) return null;
        if (requested.entrySet().stream().anyMatch(entry -> station.storedFuelKg()
                .getOrDefault(entry.getKey(), 0.0) + 1e-6 < entry.getValue())) return null;
        return new Transfer(fleet, ship, design, drive, Map.copyOf(requested),
                reactor == null ? null : reactor.materialId(), reactorCargoKg);
    }

    static GameState replaceShip(GameState state, Fleet fleet, ShipInstance updated) {
        var changed = fleet.withShips(fleet.ships().stream()
                .map(ship -> ship.id().equals(updated.id()) ? updated : ship).toList());
        return FleetReturnTravel.replace(state, changed);
    }
}
