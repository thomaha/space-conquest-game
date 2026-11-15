package com.spaceconquest.frontend.empire;

public record ColonyEconomyEntry(
        String bodyId,
        String bodyName,
        String systemId,
        String systemName,
        boolean isMoon,
        long population,
        double grossOutputCredits,
        double taxCollectedCredits,
        double localGovernanceCostCredits,
        double netContributionCredits,
        double outstandingDebtCredits,
        boolean hasBalanceSheet
) {}
