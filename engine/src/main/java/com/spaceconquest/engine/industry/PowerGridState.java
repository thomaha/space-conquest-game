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
        boolean combatIndustrySuspended
) {
    public PowerGridState {
        if (!Double.isFinite(lastCombatBatteryDrawKwh) || lastCombatBatteryDrawKwh < 0)
            throw new IllegalArgumentException("Invalid combat battery draw");
    }

    public PowerGridState(String entityId, double totalGenerationKw, double totalDemandKw,
                          double netBalanceKw, double batteryCapacityKwh, double currentStoredKwh,
                          boolean isDeficitBrownoutActive, double lastCombatBatteryDrawKwh) {
        this(entityId, totalGenerationKw, totalDemandKw, netBalanceKw, batteryCapacityKwh,
                currentStoredKwh, isDeficitBrownoutActive, lastCombatBatteryDrawKwh, false);
    }

    public PowerGridState(String entityId, double totalGenerationKw, double totalDemandKw,
                          double netBalanceKw, double batteryCapacityKwh, double currentStoredKwh,
                          boolean isDeficitBrownoutActive) {
        this(entityId, totalGenerationKw, totalDemandKw, netBalanceKw, batteryCapacityKwh,
                currentStoredKwh, isDeficitBrownoutActive, 0);
    }

    public PowerGridState withLastCombatBatteryDrawKwh(double value) {
        return new PowerGridState(entityId, totalGenerationKw, totalDemandKw, netBalanceKw,
                batteryCapacityKwh, currentStoredKwh, isDeficitBrownoutActive, value, combatIndustrySuspended);
    }
}
