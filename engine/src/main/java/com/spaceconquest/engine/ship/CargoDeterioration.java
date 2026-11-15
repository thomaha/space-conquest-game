package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Material;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Provisional cargo preservation rules. Dedicated electrical and propulsion tanks are independent. */
public final class CargoDeterioration {
    public record Rule(double graceHours, double dailyLossFraction) {}
    private static final Map<String, Material> MATERIAL_RULES = loadMaterialRules();

    private CargoDeterioration() {}
    public static Rule rule(String materialId) {
        Material material = MATERIAL_RULES.get(materialId);
        return material == null ? null : new Rule(material.cargoDeteriorationGraceHours(),
                material.cargoDeteriorationDailyLossFraction());
    }
    public static double loadFactor(String materialId) {
        Material material = MATERIAL_RULES.get(materialId);
        if (material == null) return 0;
        return material.cargoStorageLoadFactor() == null ? 1 : material.cargoStorageLoadFactor();
    }

    private static Map<String, Material> loadMaterialRules() {
        try {
            return DataModelLoader.loadMaterials().stream()
                    .filter(material -> material.cargoDeteriorationGraceHours() != null)
                    .collect(java.util.stream.Collectors.toUnmodifiableMap(Material::id, material -> material));
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load cargo preservation data", exception);
        }
    }

    /** Applies one day's final accounting, after any stopped-flight replay, never during a preview. */
    public static ShipInstance advanceDay(ShipInstance ship, ShipDesign design) {
        if (ship.powerState() == null || design.powerProfile() == null) return ship;
        var power = ship.powerState();
        double cargoKw = ShipPowerProcessor.cargoKw(design.powerProfile(), ship, design);
        double hours = cargoKw <= 0 ? 0 : Math.clamp(power.unmetCargoKwh() / cargoKw, 0, 24);
        var cargo = new HashMap<>(ship.storedCargoKg());
        Map<String, Double> exposure = new HashMap<>(), losses = new HashMap<>();
        cargo.forEach((id, mass) -> {
            Rule rule = rule(id);
            if (rule == null || !Double.isFinite(mass) || mass <= 0) return;
            double previous = power.cargoPreservation().exposureHours().getOrDefault(id, 0.0);
            double next = previous + hours;
            double exposed = Math.max(0, next - rule.graceHours()) - Math.max(0, previous - rule.graceHours());
            double loss = mass * -Math.expm1(Math.log1p(-rule.dailyLossFraction()) * exposed / 24);
            if (loss > 0) losses.put(id, Math.min(mass, loss));
            exposure.put(id, next);
        });
        losses.forEach((id, loss) -> cargo.put(id, Math.max(0, cargo.get(id) - loss)));
        var preserved = power.withCargoPreservation(new CargoPreservationState(exposure, losses));
        return SupplyDeterioration.advanceDay(new ShipInstance(ship.id(), ship.designId(), ship.ownerEntityId(), ship.currentHullHealth(),
                ship.currentShieldHealth(), ship.currentFuelKg(), cargo, ship.passengerCount(), ship.passengerRaceId(),
                ship.transitMode(), preserved, ship.supplyState(), ship.moduleDamage()).withOreInventory(ship.oreInventory().adjusted(ship.storedCargoKg(), cargo)), design);
    }
}
