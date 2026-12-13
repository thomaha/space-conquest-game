package com.spaceconquest.engine.ship;

import com.spaceconquest.engine.PhysicalUnitRounding;
import java.util.Map;

/** Application-defined ship-module profile used by propulsion applications without a full module template. */
public record ShipDriveModuleCapability(String name, String slotSize, int slotCost, double dryMassKg,
                                        double powerDrawKw, double powerOutputKw, double thrustOutputN,
                                        int complexityLevel, Map<String, Double> materialCostsKg,
                                        Map<String, Double> operationalStats) {
    public ShipDriveModuleCapability {
        dryMassKg = PhysicalUnitRounding.kilograms(dryMassKg);
        powerDrawKw = PhysicalUnitRounding.kilowatts(powerDrawKw);
        powerOutputKw = PhysicalUnitRounding.kilowatts(powerOutputKw);
        if (name == null || name.isBlank() || slotSize == null || slotSize.isBlank() || slotCost <= 0
                || !positive(dryMassKg) || !nonNegative(powerDrawKw) || !nonNegative(powerOutputKw)
                || !nonNegative(thrustOutputN) || complexityLevel <= 0)
            throw new IllegalArgumentException("Invalid propulsion module capability: " + name);
        materialCostsKg = PhysicalUnitRounding.kilograms(materialCostsKg);
        operationalStats = operationalStats == null ? Map.of() : Map.copyOf(operationalStats);
        if (materialCostsKg.values().stream().anyMatch(value -> !positive(value))
                || operationalStats.values().stream().anyMatch(value -> value == null || !Double.isFinite(value)))
            throw new IllegalArgumentException("Invalid propulsion module data: " + name);
    }

    private static boolean positive(double value) {
        return Double.isFinite(value) && value > 0;
    }

    private static boolean nonNegative(double value) {
        return Double.isFinite(value) && value >= 0;
    }
}
