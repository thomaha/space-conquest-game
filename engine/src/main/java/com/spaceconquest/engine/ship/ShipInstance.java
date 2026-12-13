package com.spaceconquest.engine.ship;

import java.util.Map;

/**
 * Physical instantiated starship operating in a fleet.
 *
 * @param id                  unique ship instance identifier
 * @param designId            referenced ShipDesign blueprint ID
 * @param ownerEntityId       empire or corporate owner identifier
 * @param currentHullHealth   current structural hull points
 * @param currentShieldHealth current shield energy points
 * @param currentFuelKg       current onboard propulsion fuel in kilograms
 * @param storedCargoKg       physical cargo mass by material ID; assay/origin lots are metadata for this mass
 * @param passengerCount      number of passengers or troops currently embarked
 * @param passengerRaceId     species identifier of embarked passengers
 * @param transitMode         passenger life support mode (CONSCIOUS or CRYOGENIC_STASIS)
 */
public record ShipInstance(
        String id,
        String designId,
        String ownerEntityId,
        double currentHullHealth,
        double currentShieldHealth,
        double currentFuelKg,
        Map<String, Double> storedCargoKg,
        int passengerCount,
        String passengerRaceId,
        String transitMode,
        ShipPowerState powerState,
        ShipSupplyState supplyState,
        ShipModuleDamage moduleDamage,
        com.spaceconquest.engine.industry.OreInventory oreInventory
) {
    public static final String MODE_CONSCIOUS = "CONSCIOUS";
    public static final String MODE_CRYOGENIC_STASIS = "CRYOGENIC_STASIS";

    public ShipInstance {
        currentFuelKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(currentFuelKg);
        storedCargoKg = com.spaceconquest.engine.PhysicalUnitRounding.kilograms(storedCargoKg);
        if (transitMode == null) transitMode = MODE_CONSCIOUS;
        if (passengerRaceId == null) passengerRaceId = "";
        if (supplyState == null) supplyState = ShipSupplyState.empty();
        if (moduleDamage == null) moduleDamage = ShipModuleDamage.empty();
        oreInventory = oreInventory == null ? com.spaceconquest.engine.industry.OreInventory.empty() : oreInventory.aligned(storedCargoKg);
    }

    public ShipInstance(String id, String designId, String ownerEntityId, double currentHullHealth,
                        double currentShieldHealth, double currentFuelKg, Map<String, Double> storedCargoKg,
                        int passengerCount, String passengerRaceId, String transitMode, ShipPowerState powerState,
                        ShipSupplyState supplyState, ShipModuleDamage moduleDamage) {
        this(id, designId, ownerEntityId, currentHullHealth, currentShieldHealth, currentFuelKg, storedCargoKg,
                passengerCount, passengerRaceId, transitMode, powerState, supplyState, moduleDamage, null);
    }

    public ShipInstance withOreInventory(com.spaceconquest.engine.industry.OreInventory inventory) {
        return new ShipInstance(id, designId, ownerEntityId, currentHullHealth, currentShieldHealth,
                currentFuelKg, storedCargoKg, passengerCount, passengerRaceId, transitMode, powerState,
                supplyState, moduleDamage, inventory);
    }

    public ShipInstance withCargo(Map<String, Double> cargo) {
        Map<String, Double> updated = cargo == null ? Map.of() : Map.copyOf(cargo);
        return new ShipInstance(id, designId, ownerEntityId, currentHullHealth, currentShieldHealth,
                currentFuelKg, updated, passengerCount, passengerRaceId, transitMode, powerState,
                supplyState, moduleDamage, oreInventory.adjusted(storedCargoKg, updated));
    }

    public ShipInstance withHullHealth(double hullHealth) {
        return new ShipInstance(id, designId, ownerEntityId, Math.max(0.0, hullHealth), currentShieldHealth,
                currentFuelKg, storedCargoKg, passengerCount, passengerRaceId, transitMode, powerState,
                supplyState, moduleDamage, oreInventory);
    }

    public ShipInstance(String id, String designId, String ownerEntityId, double currentHullHealth,
                        double currentShieldHealth, double currentFuelKg, Map<String, Double> storedCargoKg,
                        int passengerCount, String passengerRaceId, String transitMode, ShipPowerState powerState,
                        ShipSupplyState supplyState) {
        this(id, designId, ownerEntityId, currentHullHealth, currentShieldHealth, currentFuelKg, storedCargoKg,
                passengerCount, passengerRaceId, transitMode, powerState, supplyState, ShipModuleDamage.empty());
    }

    public ShipInstance(String id, String designId, String ownerEntityId, double currentHullHealth,
                        double currentShieldHealth, double currentFuelKg, Map<String, Double> storedCargoKg,
                        int passengerCount, String passengerRaceId, String transitMode, ShipPowerState powerState) {
        this(id, designId, ownerEntityId, currentHullHealth, currentShieldHealth, currentFuelKg, storedCargoKg,
                passengerCount, passengerRaceId, transitMode, powerState, ShipSupplyState.empty());
    }

    public ShipInstance(String id, String designId, String ownerEntityId, double currentHullHealth,
                        double currentShieldHealth, double currentFuelKg, Map<String, Double> storedCargoKg,
                        int passengerCount, String passengerRaceId, String transitMode) {
        this(id, designId, ownerEntityId, currentHullHealth, currentShieldHealth, currentFuelKg,
                storedCargoKg, passengerCount, passengerRaceId, transitMode, null);
    }

    public ShipInstance withPowerState(ShipPowerState power) {
        return new ShipInstance(id, designId, ownerEntityId, currentHullHealth, currentShieldHealth,
                currentFuelKg, storedCargoKg, passengerCount, passengerRaceId, transitMode, power, supplyState, moduleDamage, oreInventory);
    }

    public ShipInstance withSupplyState(ShipSupplyState supply) {
        return new ShipInstance(id, designId, ownerEntityId, currentHullHealth, currentShieldHealth,
                currentFuelKg, storedCargoKg, passengerCount, passengerRaceId, transitMode, powerState, supply, moduleDamage, oreInventory);
    }

    public ShipInstance withModuleDamage(ShipModuleDamage damage) {
        return new ShipInstance(id, designId, ownerEntityId, currentHullHealth, currentShieldHealth,
                currentFuelKg, storedCargoKg, passengerCount, passengerRaceId, transitMode, powerState, supplyState, damage, oreInventory);
    }

    public double supplyFuelMassKg() { return supplyState.massKg(); }

    /** Gas inside the pressurized cabin, separate from stored cargo and unpressurized supply inventory. */
    public double cabinAtmosphereMassKg() { return supplyState.cabinAtmosphere().massKg(); }

    public double generatorFuelMassKg() { return powerState == null ? 0 : powerState.fuelMassKg(); }

    public ShipInstance(
            String id,
            String designId,
            String ownerEntityId,
            double currentHullHealth,
            double currentShieldHealth,
            double currentFuelKg,
            Map<String, Double> storedCargoKg
    ) {
        this(id, designId, ownerEntityId, currentHullHealth, currentShieldHealth, currentFuelKg, storedCargoKg, 0, "", MODE_CONSCIOUS);
    }
}
