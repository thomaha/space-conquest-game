package com.spaceconquest.control.command;

import com.spaceconquest.engine.AsteroidMiningBase;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.OreInventory;
import com.spaceconquest.engine.industry.OreLot;
import com.spaceconquest.engine.ship.*;

import java.util.*;

final class AsteroidMiningBaseCargo {
    private AsteroidMiningBaseCargo() {}
    static AsteroidMiningBase base(GameState state, String id) {
        return state.asteroidMiningBases().stream().filter(item -> id.equals(item.id())).findFirst().orElse(null);
    }
    static Fleet fleet(GameState state, String shipId) { return ShipMiningProcessor.fleet(state, shipId); }
    static ShipInstance ship(Fleet fleet, String shipId) {
        return fleet == null ? null : fleet.ships().stream().filter(item -> shipId.equals(item.id())).findFirst().orElse(null);
    }
    static boolean atBase(Fleet fleet, AsteroidMiningBase base) {
        return fleet != null && base != null && !fleet.hasInterstellarOrder()
                && base.systemId().equals(fleet.currentSystemId())
                && fleet.location().stationaryAt(FleetLocation.Site.deepSpace(base.beltId()));
    }
    static double eligibleOreKg(GameState state, ShipInstance ship, String beltId, String materialId) {
        if (ship == null) return 0;
        var deposits = new HashSet<String>();
        state.geologicalDeposits().stream().filter(item -> beltId.equals(item.planetId()))
                .forEach(item -> deposits.add(item.id()));
        return ship.oreInventory().lots().stream().filter(lot -> materialId.equals(lot.materialId())
                && deposits.contains(lot.originId())).mapToDouble(OreLot::massKg).sum();
    }
    static OreInventory takeBeltOre(GameState state, ShipInstance ship, String beltId, String materialId, double kg) {
        var deposits = new HashSet<String>();
        state.geologicalDeposits().stream().filter(item -> beltId.equals(item.planetId()))
                .forEach(item -> deposits.add(item.id()));
        double eligible = eligibleOreKg(state, ship, beltId, materialId);
        double ratio = eligible <= 0 ? 0 : Math.min(1, kg / eligible);
        var moved = new ArrayList<OreLot>();
        for (var lot : ship.oreInventory().lots()) {
            if (materialId.equals(lot.materialId()) && deposits.contains(lot.originId())) {
                double movedKg = lot.massKg() * ratio;
                if (movedKg > 1e-9) moved.add(lot.scale(ratio));
            }
        }
        return new OreInventory(moved);
    }
    static OreInventory remaining(OreInventory source, OreInventory moved) {
        var remaining = new ArrayList<OreLot>(source.lots());
        for (OreLot removed : moved.lots()) {
            for (int i = 0; i < remaining.size(); i++) {
                OreLot lot = remaining.get(i);
                if (!lot.materialId().equals(removed.materialId()) || !lot.originId().equals(removed.originId())) continue;
                double mass = lot.massKg() - removed.massKg();
                if (mass <= 1e-9) remaining.remove(i);
                else remaining.set(i, new OreLot(lot.materialId(), lot.originId(), mass, lot.assay()));
                break;
            }
        }
        return new OreInventory(remaining);
    }
    static GameState replaceShip(GameState state, Fleet fleet, ShipInstance updated) {
        return FleetReturnTravel.replace(state, fleet.withShips(fleet.ships().stream()
                .map(item -> updated.id().equals(item.id()) ? updated : item).toList()));
    }
    static double cargoMass(ShipInstance ship) {
        return ship.storedCargoKg().values().stream().mapToDouble(Double::doubleValue).sum()
                + ship.passengerCount() * 80.0;
    }

    static Set<String> fuelMaterials(GameState state, ShipInstance ship) {
        var design = ship == null ? null : FleetSupplySimulation.design(state, ship);
        var drive = design == null ? null : PropulsionCatalog.mainDrive(design.equippedModuleIds());
        if (drive == null) return Set.of();
        var materials = new HashSet<>(drive.propellantMaterials(1).keySet());
        PropulsionCatalog.reactorFuels(drive.moduleId(), design).stream()
                .map(PropulsionCatalog.ReactorFuel::materialId).forEach(materials::add);
        return Set.copyOf(materials);
    }

    static double nonOreCargoKg(ShipInstance ship, String materialId) {
        return Math.max(0, ship.storedCargoKg().getOrDefault(materialId, 0.0)
                - ship.oreInventory().massKg(materialId));
    }
}
