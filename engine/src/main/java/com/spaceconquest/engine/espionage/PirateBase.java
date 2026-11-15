package com.spaceconquest.engine.espionage;

import java.util.List;

/**
 * Autonomous hidden pirate stronghold in deep space or an asteroid belt.
 *
 * @param id                   unique base identifier
 * @param syndicateId          controlling shadow syndicate identifier
 * @param systemId             solar system location identifier
 * @param celestialLocationId  asteroid belt or rogue node identifier
 * @param illicitCapitalStored liquid credit pool accumulated from piracy and extortion
 * @param pirateShipCount      active rogue combat and raiding ships
 * @param isHidden             true if undetected by imperial scanners
 */
public record PirateBase(
        String id,
        String syndicateId,
        String systemId,
        String celestialLocationId,
        double illicitCapitalStored,
        int pirateShipCount,
        boolean isHidden,
        String sponsorCorporationId,
        List<String> targetEmpireIds,
        double dailyExtortionLimitCredits
) {
    public PirateBase(String id, String syndicateId, String systemId, String celestialLocationId,
                      double illicitCapitalStored, int pirateShipCount, boolean isHidden) {
        this(id, syndicateId, systemId, celestialLocationId, illicitCapitalStored, pirateShipCount, isHidden,
                null, List.of(), 0.0);
    }

    public static PirateBase forIndependentCorporation(String id, String corporationId, String systemId,
                                                         String celestialLocationId, double illicitCapitalStored,
                                                         int pirateShipCount, boolean isHidden,
                                                         List<String> targetEmpireIds) {
        return new PirateBase(id, corporationId, systemId, celestialLocationId, illicitCapitalStored,
                pirateShipCount, isHidden, corporationId, targetEmpireIds, 0.0);
    }

    public static PirateBase forIndependentCorporation(String id, String corporationId, String systemId,
                                                         String celestialLocationId, double illicitCapitalStored,
                                                         int pirateShipCount, boolean isHidden,
                                                         List<String> targetEmpireIds,
                                                         double dailyExtortionLimitCredits) {
        return new PirateBase(id, corporationId, systemId, celestialLocationId, illicitCapitalStored,
                pirateShipCount, isHidden, corporationId, targetEmpireIds, dailyExtortionLimitCredits);
    }

    public PirateBase {
        targetEmpireIds = targetEmpireIds == null ? List.of() : targetEmpireIds.stream()
                .filter(target -> target != null && !target.isBlank()).distinct().sorted().toList();
        if (!Double.isFinite(dailyExtortionLimitCredits) || dailyExtortionLimitCredits < 0.0)
            throw new IllegalArgumentException("Invalid daily piracy limit");
    }
}
