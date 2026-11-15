package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.ship.CargoDeterioration;
import com.spaceconquest.engine.ship.CargoPreservationState;
import com.spaceconquest.engine.DataModelLoader;

import java.util.HashMap;
import java.util.Map;
import java.io.IOException;

/** Applies cryogenic storage exposure and captures vapor as gas in station fuel storage. */
public final class OrbitalFuelDeterioration {
    private static final double HOURS_PER_DAY = 24.0;
    private static final Map<String, String> VAPOR_PRODUCTS = loadVaporProducts();

    private OrbitalFuelDeterioration() {}

    public static java.util.Set<String> vaporProductMaterialIds() {
        return java.util.Set.copyOf(VAPOR_PRODUCTS.values());
    }

    private static Map<String, String> loadVaporProducts() {
        try {
            return DataModelLoader.loadMaterials().stream()
                    .filter(material -> material.vaporProductMaterialId() != null
                            && !material.vaporProductMaterialId().isBlank()
                            && CargoDeterioration.rule(material.id()) != null)
                    .collect(java.util.stream.Collectors.toUnmodifiableMap(
                            com.spaceconquest.engine.Material::id,
                            com.spaceconquest.engine.Material::vaporProductMaterialId));
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load cryogenic material vapor products", exception);
        }
    }

    public static OrbitalStation advanceDay(OrbitalStation station) {
        if (station == null) return null;
        Map<String, Double> fuel = new HashMap<>(station.storedFuelKg());
        Map<String, Double> exposure = new HashMap<>();
        Map<String, Double> vaporized = new HashMap<>();
        double cryogenicMass = VAPOR_PRODUCTS.keySet().stream()
                .mapToDouble(id -> fuel.getOrDefault(id, 0.0)).sum();
        if (cryogenicMass <= 0) return station.withFuelPreservation(fuel, CargoPreservationState.empty());

        boolean refrigerationPowered = station.isOperational()
                && station.currentPowerGenerationKw() + 1e-6 >= station.currentPowerDemandKw();
        double cooledCapacity = refrigerationPowered ? station.modules().stream()
                .filter(StationModule::isOnline)
                .mapToDouble(StationModule::fuelStorageCapacityKg).sum() : 0;
        double unconditionedFraction = Math.clamp((cryogenicMass - cooledCapacity) / cryogenicMass, 0, 1);
        for (String liquidId : VAPOR_PRODUCTS.keySet()) {
            double mass = fuel.getOrDefault(liquidId, 0.0);
            if (mass <= 0) continue;
            CargoDeterioration.Rule rule = CargoDeterioration.rule(liquidId);
            if (rule == null) continue;
            double previous = station.fuelPreservation().exposureHours().getOrDefault(liquidId, 0.0);
            double next = previous + HOURS_PER_DAY * unconditionedFraction;
            double exposed = Math.max(0, next - rule.graceHours()) - Math.max(0, previous - rule.graceHours());
            double loss = mass * -Math.expm1(Math.log1p(-rule.dailyLossFraction()) * exposed / HOURS_PER_DAY);
            exposure.put(liquidId, next);
            if (loss <= 0) continue;
            double recovered = Math.min(mass, loss);
            fuel.put(liquidId, mass - recovered);
            fuel.merge(VAPOR_PRODUCTS.get(liquidId), recovered, Double::sum);
            vaporized.put(liquidId, recovered);
        }
        return station.withFuelPreservation(fuel, new CargoPreservationState(exposure, vaporized));
    }
}
