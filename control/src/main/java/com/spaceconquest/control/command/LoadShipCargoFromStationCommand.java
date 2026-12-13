package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipPayloadCapacity;
import com.spaceconquest.engine.ship.StationDockingCapacity;

import java.util.HashMap;
import java.util.Map;

/** Loads a selected station cargo material into an owned ship that is docked there. */
public record LoadShipCargoFromStationCommand(String shipId, String stationId,
                                              String materialId, double quantityKg) implements GameCommand {
    private record Transfer(Fleet fleet, IndependentShip independent, OrbitalStation station,
                            ShipInstance ship) {}

    @Override public boolean validate(GameState state) {
        Transfer transfer = transfer(state);
        return transfer != null && com.spaceconquest.engine.galaxy.CommandLinkCoverage
                .canReceiveStationOrders(state, transfer.station());
    }

    @Override public GameState apply(GameState state) {
        if (!validate(state)) return state;
        Transfer transfer = transfer(state);
        Map<String, Double> cargo = new HashMap<>(transfer.ship().storedCargoKg());
        cargo.merge(materialId, quantityKg, Double::sum);
        OrbitalStation updatedStation = transfer.station().removeCargo(materialId, quantityKg);
        ShipInstance updatedShip = transfer.ship().withCargo(cargo);
        if (transfer.station().storedOreInventory().massKg(materialId) > 1e-9) {
            double bulkKg = transfer.station().storedCargoKg().getOrDefault(materialId, 0.0);
            OreInventory incoming = transfer.station().storedOreInventory().take(materialId, quantityKg, bulkKg);
            updatedShip = updatedShip.withOreInventory(updatedShip.oreInventory().plus(incoming).aligned(cargo));
        }
        ShipInstance loadedShip = updatedShip;
        GameState loaded = state.toBuilder().orbitalStations(state.orbitalStations().stream()
                .map(item -> item.id().equals(stationId) ? updatedStation : item).toList()).build();
        if (transfer.fleet() != null) {
            Fleet updatedFleet = transfer.fleet().withShips(transfer.fleet().ships().stream()
                    .map(item -> item.id().equals(shipId) ? loadedShip : item).toList());
            return loaded.withFleets(loaded.fleets().stream()
                    .map(item -> item.id().equals(updatedFleet.id()) ? updatedFleet : item).toList());
        }
        IndependentShip updatedIndependent = transfer.independent().withShip(loadedShip);
        return loaded.withIndependentShips(loaded.independentShips().stream()
                .map(item -> item.id().equals(shipId) ? updatedIndependent : item).toList());
    }

    private Transfer transfer(GameState state) {
        if (state == null || shipId == null || stationId == null || materialId == null || materialId.isBlank()
                || !Double.isFinite(quantityKg) || quantityKg <= 0) return null;
        Fleet fleet = state.fleets().stream().filter(item -> item.ships().stream()
                .anyMatch(ship -> ship.id().equals(shipId))).findFirst().orElse(null);
        IndependentShip independent = fleet == null ? state.independentShips().stream()
                .filter(item -> item.id().equals(shipId)).findFirst().orElse(null) : null;
        ShipInstance ship = fleet != null ? fleet.ships().stream().filter(item -> item.id().equals(shipId))
                .findFirst().orElse(null) : independent == null ? null : independent.ship();
        Fleet context = fleet != null ? fleet : independent == null ? null : independent.asFleetProxy();
        OrbitalStation station = state.orbitalStations().stream()
                .filter(item -> item.id().equals(stationId)).findFirst().orElse(null);
        if (ship == null || context == null || station == null || !station.isOperational()
                || !StationDockingCapacity.hasDockingService(station)
                || station.cargoCapacityKg() <= 0 || !station.ownerEntityId().equals(ship.ownerEntityId())
                || !station.systemId().equals(context.currentSystemId()) || context.hasInterstellarOrder()
                || !context.location().stationaryAt(FleetLocation.Site.docked(station.id()))
                || !StationDockingCapacity.shipHasStationBerth(state, context, shipId, station.id())) return null;
        var design = state.shipDesigns().stream().filter(item -> item.id().equals(ship.designId()))
                .findFirst().orElse(null);
        if (design == null || !Double.isFinite(design.maxCargoMassKg()) || design.maxCargoMassKg() < 0
                || ship.storedCargoKg().values().stream().anyMatch(value -> !Double.isFinite(value) || value < 0)) return null;
        double available = station.storedCargoKg().getOrDefault(materialId, 0.0);
        if (!Double.isFinite(available) || available < quantityKg
                || ShipPayloadCapacity.remainingKg(design, ship) + 1e-6 < quantityKg) return null;
        return new Transfer(fleet, independent, station, ship);
    }
}
