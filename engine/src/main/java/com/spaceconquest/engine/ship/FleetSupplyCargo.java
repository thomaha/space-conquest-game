package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.PhysicalUnitRounding;
import com.spaceconquest.engine.industry.OreInventory;
import java.util.HashMap;

/** Moves already-owned cargo between fleet members without market settlement. */
final class FleetSupplyCargo {
    record Transfer(ShipInstance supplier, ShipInstance receiver) {}
    private FleetSupplyCargo() {}

    static Transfer transfer(GameState state, ShipInstance supplier, ShipInstance receiver, ShipDesign design,
                             String materialId, double kg) {
        kg = PhysicalUnitRounding.kilograms(kg);
        if (kg <= 0) return null;
        if (supplier == null || receiver == null || design == null || !supplier.ownerEntityId().equals(receiver.ownerEntityId())
                || !Double.isFinite(kg) || kg <= 0
                || ShipCargoAvailability.ownerCargoKg(state, supplier, materialId) + 1e-8 < kg
                || supplier.storedCargoKg().getOrDefault(materialId, 0.0) + 1e-8 < kg
                || ShipPayloadCapacity.remainingKg(design, receiver) + 1e-8 < kg) return null;
        var source = new HashMap<>(supplier.storedCargoKg());
        double remaining = source.get(materialId) - kg;
        if (remaining <= 1e-8) source.remove(materialId); else source.put(materialId, remaining);
        var target = new HashMap<>(receiver.storedCargoKg());
        target.merge(materialId, kg, Double::sum);
        OreInventory moved = tracked(supplier.oreInventory(), materialId, kg,
                supplier.storedCargoKg().getOrDefault(materialId, 0.0));
        OreInventory sourceOre = supplier.oreInventory().remove(materialId, kg,
                supplier.storedCargoKg().getOrDefault(materialId, 0.0)).aligned(source);
        OreInventory targetOre = receiver.oreInventory().plus(moved).aligned(target);
        return new Transfer(copy(supplier, source, sourceOre), copy(receiver, target, targetOre));
    }

    private static OreInventory tracked(OreInventory inventory, String id, double movedKg, double bulkKg) {
        double trackedKg = inventory.massKg(id);
        if (trackedKg <= 0 || bulkKg <= 0) return OreInventory.empty();
        double ratio = Math.min(1, movedKg / bulkKg);
        return new OreInventory(inventory.lots().stream().filter(lot -> lot.materialId().equals(id))
                .map(lot -> new com.spaceconquest.engine.industry.OreLot(lot.materialId(), lot.originId(),
                        lot.massKg() * ratio, lot.assay())).filter(lot -> lot.massKg() > 0).toList());
    }
    private static ShipInstance copy(ShipInstance ship, java.util.Map<String, Double> cargo, OreInventory ore) {
        return new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(), ship.currentShieldHealth(),
                ship.currentFuelKg(), cargo, ship.passengerCount(), ship.passengerRaceId(), ship.transitMode(), ship.powerState(),
                ship.supplyState(), ship.moduleDamage()).withOreInventory(ore);
    }
}
