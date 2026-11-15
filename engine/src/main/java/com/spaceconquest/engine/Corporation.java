package com.spaceconquest.engine;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.util.List;

/**
 * Represents an autonomous private corporation operating in the galaxy.
 *
 * @param id                     unique identifier
 * @param name                   display name
 * @param empireId               home empire identifier
 * @param headquartersEntityId   celestial body or station where headquarters is located
 * @param marketOrientation      market specialization ("EXTRACTION", "METALLURGY", "AGRICULTURE", "TRANSPORT", "CONSUMER")
 * @param liquidCapitalReserves  liquid capital available for investments and transactions
 * @param ownedFacilityIds       list of owned industrial or commercial facility IDs
 * @param ownedShipIds           list of owned cargo haulers and mining ships
 * @param claimedVeinIds         list of claimed geological veins
 */
public record Corporation(
        String id,
        String name,
        String empireId,
        String headquartersEntityId,
        String marketOrientation,
        double liquidCapitalReserves,
        List<String> ownedFacilityIds,
        List<String> ownedShipIds,
        List<String> claimedVeinIds
) {
    public Corporation {
        ownedFacilityIds = ownedFacilityIds == null ? List.of() : List.copyOf(ownedFacilityIds);
        ownedShipIds = ownedShipIds == null ? List.of() : List.copyOf(ownedShipIds);
        claimedVeinIds = claimedVeinIds == null ? List.of() : List.copyOf(claimedVeinIds);
    }

    /** Independent corporations are sovereign actors rather than subsidiaries of an empire. */
    @JsonIgnore
    public boolean isIndependentNation() {
        return empireId == null || empireId.isBlank();
    }
}
