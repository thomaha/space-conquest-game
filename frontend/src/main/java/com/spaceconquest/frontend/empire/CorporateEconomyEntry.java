package com.spaceconquest.frontend.empire;

public record CorporateEconomyEntry(
        String corporationId,
        String corporationName,
        String hqEntityId,
        String headquartersName,
        String marketOrientation,
        double liquidCapital,
        int ownedFacilitiesCount,
        Double profitTaxPaid
) {}
