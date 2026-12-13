package com.spaceconquest.engine.industry;

/**
 * Dynamic per-turn electrical power grid balance sheet.
 *
 * @param entityId                 planet, moon or station identifier
 * @param totalGenerationKw        total power generated in kilowatts
 * @param totalDemandKw            total power consumed in kilowatts
 * @param netBalanceKw             net electrical balance (generation - demand)
 * @param batteryCapacityKwh       aggregate energy storage capacity
 * @param currentStoredKwh         currently stored electrical energy buffer
 * @param isDeficitBrownoutActive  true if load-shedding and brownouts are active
 * @param lastCombatBatteryDrawKwh battery energy used for combat since the last encounter reset
 * @param combatIndustrySuspended industry remains offline until station combat ends
 * @param combatPowerDispatchActive combat timing owns battery updates for this station grid
 * @param electricityTariffCreditsPerKwh latest locally quoted electricity tariff
 */
public record PowerGridState(
        String entityId,
        double totalGenerationKw,
        double totalDemandKw,
        double netBalanceKw,
        double batteryCapacityKwh,
        double currentStoredKwh,
        boolean isDeficitBrownoutActive,
        double lastCombatBatteryDrawKwh,
        boolean combatIndustrySuspended,
        boolean combatPowerDispatchActive,
        double electricityTariffCreditsPerKwh
) {
    public PowerGridState {
        totalGenerationKw = com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(totalGenerationKw);
        totalDemandKw = com.spaceconquest.engine.PhysicalUnitRounding.kilowatts(totalDemandKw);
        batteryCapacityKwh = com.spaceconquest.engine.PhysicalUnitRounding.kilowattHours(batteryCapacityKwh);
        currentStoredKwh = com.spaceconquest.engine.PhysicalUnitRounding.kilowattHours(currentStoredKwh);
        lastCombatBatteryDrawKwh = com.spaceconquest.engine.PhysicalUnitRounding.kilowattHours(lastCombatBatteryDrawKwh);
        netBalanceKw = totalGenerationKw - totalDemandKw;
        if (!Double.isFinite(lastCombatBatteryDrawKwh) || lastCombatBatteryDrawKwh < 0
                || !Double.isFinite(electricityTariffCreditsPerKwh) || electricityTariffCreditsPerKwh < 0)
            throw new IllegalArgumentException("Invalid power grid state");
    }

    public PowerGridState(String entityId, double totalGenerationKw, double totalDemandKw,
                          double netBalanceKw, double batteryCapacityKwh, double currentStoredKwh,
                          boolean isDeficitBrownoutActive, double lastCombatBatteryDrawKwh,
                          boolean combatIndustrySuspended, boolean combatPowerDispatchActive) {
        this(entityId, totalGenerationKw, totalDemandKw, netBalanceKw, batteryCapacityKwh,
                currentStoredKwh, isDeficitBrownoutActive, lastCombatBatteryDrawKwh,
                combatIndustrySuspended, combatPowerDispatchActive, 0.0);
    }

    public PowerGridState(String entityId, double totalGenerationKw, double totalDemandKw,
                          double netBalanceKw, double batteryCapacityKwh, double currentStoredKwh,
                          boolean isDeficitBrownoutActive, double lastCombatBatteryDrawKwh) {
        this(entityId, totalGenerationKw, totalDemandKw, netBalanceKw, batteryCapacityKwh,
                currentStoredKwh, isDeficitBrownoutActive, lastCombatBatteryDrawKwh, false, false);
    }

    public PowerGridState(String entityId, double totalGenerationKw, double totalDemandKw,
                          double netBalanceKw, double batteryCapacityKwh, double currentStoredKwh,
                          boolean isDeficitBrownoutActive, double lastCombatBatteryDrawKwh,
                          boolean combatIndustrySuspended) {
        this(entityId, totalGenerationKw, totalDemandKw, netBalanceKw, batteryCapacityKwh,
                currentStoredKwh, isDeficitBrownoutActive, lastCombatBatteryDrawKwh,
                combatIndustrySuspended, false);
    }

    public PowerGridState(String entityId, double totalGenerationKw, double totalDemandKw,
                          double netBalanceKw, double batteryCapacityKwh, double currentStoredKwh,
                          boolean isDeficitBrownoutActive) {
        this(entityId, totalGenerationKw, totalDemandKw, netBalanceKw, batteryCapacityKwh,
                currentStoredKwh, isDeficitBrownoutActive, 0);
    }

    public PowerGridState withLastCombatBatteryDrawKwh(double value) {
        return new PowerGridState(entityId, totalGenerationKw, totalDemandKw, netBalanceKw,
                batteryCapacityKwh, currentStoredKwh, isDeficitBrownoutActive, value,
                combatIndustrySuspended, combatPowerDispatchActive, electricityTariffCreditsPerKwh);
    }

    public PowerGridState withElectricityTariffCreditsPerKwh(double value) {
        return new PowerGridState(entityId, totalGenerationKw, totalDemandKw, netBalanceKw,
                batteryCapacityKwh, currentStoredKwh, isDeficitBrownoutActive, lastCombatBatteryDrawKwh,
                combatIndustrySuspended, combatPowerDispatchActive, value);
    }
}
