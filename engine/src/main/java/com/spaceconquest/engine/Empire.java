package com.spaceconquest.engine;

import java.util.List;
import java.util.Map;

/**
 * Represents a sovereign empire government.
 *
 * @param id                         unique identifier
 * @param name                       display name of the empire
 * @param raceId                     primary race identifier
 * @param societyStructure           ideological alignment ("Individualist", "Collectivist", "Hive Mind")
 * @param treasuryCredits            liquid public treasury credits
 * @param corporateTaxRate           active tax rate applied to positive realized corporate profit
 * @param controlledSystemIds        list of controlled solar system identifiers
 * @param ministries                 cabinet ministry portfolio assignments
 * @param systemGovernorAssignments  mapping of solar system ID to assigned governor ID
 * @param unlockedTechIds            list of unlocked technology IDs
 * @param activeShipDesignIds        list of active spaceship design IDs
 * @param corporateInterestExpenseDeductibility fraction of accrued corporate interest expense deductible for profit tax
 */
public record Empire(
        String id,
        String name,
        String raceId,
        String societyStructure,
        double treasuryCredits,
        double corporateTaxRate,
        List<String> controlledSystemIds,
        List<MinistryAssignment> ministries,
        Map<String, String> systemGovernorAssignments,
        List<String> unlockedTechIds,
        List<String> activeShipDesignIds,
        double corporateInterestExpenseDeductibility
) {
    public Empire {
        if (!Double.isFinite(corporateInterestExpenseDeductibility)
                || corporateInterestExpenseDeductibility < 0.0 || corporateInterestExpenseDeductibility > 1.0)
            throw new IllegalArgumentException("Corporate interest expense deductibility must be between 0 and 1");
        controlledSystemIds = controlledSystemIds == null ? List.of() : List.copyOf(controlledSystemIds);
        ministries = ministries == null ? List.of() : List.copyOf(ministries);
        systemGovernorAssignments = systemGovernorAssignments == null
                ? Map.of() : Map.copyOf(systemGovernorAssignments);
        unlockedTechIds = unlockedTechIds == null ? List.of() : List.copyOf(unlockedTechIds);
        activeShipDesignIds = activeShipDesignIds == null ? List.of() : List.copyOf(activeShipDesignIds);
    }

    public Empire(String id, String name, String raceId, String societyStructure,
                  double treasuryCredits, double corporateTaxRate, List<String> controlledSystemIds,
                  List<MinistryAssignment> ministries, Map<String, String> systemGovernorAssignments,
                  List<String> unlockedTechIds, List<String> activeShipDesignIds) {
        this(id, name, raceId, societyStructure, treasuryCredits, corporateTaxRate, controlledSystemIds, ministries,
                systemGovernorAssignments, unlockedTechIds, activeShipDesignIds, 1.0);
    }

    public Empire withUnlockedTechIds(List<String> technologies) {
        return new Empire(id, name, raceId, societyStructure, treasuryCredits, corporateTaxRate,
                controlledSystemIds, ministries, systemGovernorAssignments, technologies, activeShipDesignIds,
                corporateInterestExpenseDeductibility);
    }

    public Empire withCorporateTaxRate(double rate) {
        if (!Double.isFinite(rate) || rate < 0 || rate > 0.50)
            throw new IllegalArgumentException("Corporate tax rate must be between 0 and 0.5");
        return new Empire(id, name, raceId, societyStructure, treasuryCredits, rate, controlledSystemIds,
                ministries, systemGovernorAssignments, unlockedTechIds, activeShipDesignIds,
                corporateInterestExpenseDeductibility);
    }
}
