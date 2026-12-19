package com.spaceconquest.frontend.empire;

import com.spaceconquest.engine.economy.ServiceDeliveryRecord;

import java.util.Collection;
import java.util.Set;

/** Snapshot projection showing how many active service bodies have settled data. */
public record ServiceSettlementCoverage(int settledBodies, int activeBodies) {
    public ServiceSettlementCoverage {
        if (settledBodies < 0 || activeBodies < 0 || settledBodies > activeBodies)
            throw new IllegalArgumentException("Invalid service settlement coverage");
    }

    public static ServiceSettlementCoverage from(Set<String> activeBodyIds,
                                                   Collection<ServiceDeliveryRecord> accounts) {
        int settled = (int) accounts.stream()
                .filter(account -> activeBodyIds.contains(account.bodyId()))
                .filter(account -> account.lastSettledTurn() >= 0)
                .map(ServiceDeliveryRecord::bodyId).distinct().count();
        return new ServiceSettlementCoverage(settled, activeBodyIds.size());
    }

    public boolean complete() { return settledBodies == activeBodies; }
}
