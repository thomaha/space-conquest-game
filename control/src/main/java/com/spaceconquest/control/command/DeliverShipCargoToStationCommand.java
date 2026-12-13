package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.macrostructure.OrbitalStation;
import com.spaceconquest.engine.ship.StationDockingCapacity;
import com.spaceconquest.engine.ship.Fleet;
import com.spaceconquest.engine.ship.FleetLocation;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.ShipCargoAvailability;
import com.spaceconquest.engine.ship.ShipInstance;

import java.util.HashMap;

/** Delivers all carried materials from a docked ship into its orbital station's cargo storage. */
public record DeliverShipCargoToStationCommand(String shipId, String stationId) implements GameCommand {
    @Override public boolean validate(GameState state) {
        Transfer transfer = transfer(state);
        return transfer != null && !transferableCargo(state, transfer).isEmpty();
    }

    @Override public GameState apply(GameState state) {
        Transfer transfer = transfer(state);
        if (transfer == null || !validate(state)) return state;
        var cargoTransfer = transferableCargo(state, transfer);
        var stationCargo = new HashMap<>(transfer.station().storedCargoKg());
        cargoTransfer.forEach((id, kg) -> stationCargo.merge(id, kg, Double::sum));
        OrbitalStation updatedStation = transfer.station().withCargoAndOre(stationCargo,
                transferredOre(transfer.ship(), cargoTransfer));
        var shipCargo = new HashMap<>(transfer.ship().storedCargoKg());
        cargoTransfer.forEach((id, kg) -> {
            double remaining = shipCargo.get(id) - kg;
            if (remaining <= 1e-6) shipCargo.remove(id); else shipCargo.put(id, remaining);
        });
        ShipInstance emptiedShip = transfer.ship().withCargo(shipCargo);
        GameState loaded = state.toBuilder().orbitalStations(state.orbitalStations().stream()
                .map(item -> item.id().equals(stationId) ? updatedStation : item).toList()).build();
        if (transfer.fleet() != null) {
            Fleet updatedFleet = transfer.fleet().withShips(transfer.fleet().ships().stream()
                    .map(item -> item.id().equals(shipId) ? emptiedShip : item).toList());
            return loaded.withFleets(loaded.fleets().stream()
                    .map(item -> item.id().equals(updatedFleet.id()) ? updatedFleet : item).toList());
        }
        IndependentShip updatedShip = transfer.independent().withShip(emptiedShip);
        return loaded.withIndependentShips(loaded.independentShips().stream()
                .map(item -> item.id().equals(shipId) ? updatedShip : item).toList());
    }

    private Transfer transfer(GameState state) {
        if (state == null || shipId == null || stationId == null) return null;
        Fleet fleet = state.fleets().stream().filter(item -> item.ships().stream()
                .anyMatch(ship -> ship.id().equals(shipId))).findFirst().orElse(null);
        IndependentShip independent = fleet == null ? state.independentShips().stream()
                .filter(item -> item.id().equals(shipId)).findFirst().orElse(null) : null;
        if (fleet == null && independent == null) return null;
        Fleet context = fleet == null ? independent.asFleetProxy() : fleet;
        OrbitalStation station = state.orbitalStations().stream()
                .filter(item -> item.id().equals(stationId)).findFirst().orElse(null);
        ShipInstance ship = fleet == null ? independent.ship() : fleet.ships().stream()
                .filter(item -> item.id().equals(shipId)).findFirst().orElse(null);
        if (station == null || ship == null || !station.isOperational()
                || !StationDockingCapacity.hasDockingService(station) || station.cargoCapacityKg() <= 0
                || !ship.ownerEntityId().equals(station.ownerEntityId())
                || !station.systemId().equals(context.currentSystemId()) || context.hasInterstellarOrder()
                || !context.location().stationaryAt(FleetLocation.Site.docked(station.id()))
                || !StationDockingCapacity.shipHasStationBerth(state, context, shipId, station.id())) return null;
        return new Transfer(fleet, independent, station, ship);
    }

    private java.util.Map<String, Double> transferableCargo(GameState state, Transfer transfer) {
        var cargoTransfer = new HashMap<String, Double>();
        double remainingCapacity = transfer.station().remainingCargoCapacityKg();
        var available = ShipCargoAvailability.ownerCargoKg(state, transfer.ship());
        for (var item : available.entrySet().stream().sorted(java.util.Map.Entry.comparingByKey()).toList()) {
            if (remainingCapacity <= 1e-6) break;
            double quantity = Math.min(item.getValue(), remainingCapacity);
            if (quantity > 1e-6) cargoTransfer.put(item.getKey(), quantity);
            remainingCapacity -= quantity;
        }
        return java.util.Map.copyOf(cargoTransfer);
    }

    private OreInventory transferredOre(ShipInstance ship, java.util.Map<String, Double> cargoTransfer) {
        OreInventory transferred = OreInventory.empty();
        for (var entry : cargoTransfer.entrySet()) {
            double assayedKg = ship.oreInventory().massKg(entry.getKey());
            if (assayedKg <= 1e-9) continue;
            double bulkKg = ship.storedCargoKg().getOrDefault(entry.getKey(), 0.0);
            transferred = transferred.plus(ship.oreInventory().take(entry.getKey(), entry.getValue(), bulkKg));
        }
        return transferred;
    }

    private record Transfer(Fleet fleet, IndependentShip independent, OrbitalStation station, ShipInstance ship) {}
}
