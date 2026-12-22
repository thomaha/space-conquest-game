package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.market.MarketPurchaseQueue;

import java.util.HashMap;

/** Test-only view of the cash reserve available to one purchase account. */
public final class IndustryOperatingReserveAudit {
    public record Snapshot(String purchaseAccountId, double balance, double protectedCash,
                           double minimumCash, double availableForInputs) { }

    private IndustryOperatingReserveAudit() { }

    public static Snapshot inspect(GameState state, IndustrialFacility facility) {
        var workers = new HashMap<String, Integer>();
        state.industryAccounts().forEach(account -> workers.put(account.facilityId(), account.paidWorkers()));
        String accountId = MarketPurchaseQueue.purchaseAccountId(facility);
        double protectedCash = IndustryOperatingCashReserve.byPurchaseAccount(state, workers)
                .getOrDefault(accountId, 0.0);
        double minimumCash = IndustryOperatingCashReserve.minimumCashByPurchaseAccount(state, workers)
                .getOrDefault(accountId, 0.0);
        double balance = switch (facility.ownershipType()) {
            case IndustrialFacility.PRIVATE_CORPORATE -> state.corporations().stream()
                    .filter(corporation -> corporation.id().equals(facility.ownerEntityId()))
                    .mapToDouble(com.spaceconquest.engine.Corporation::liquidCapitalReserves).findFirst().orElse(0.0);
            case IndustrialFacility.PUBLIC_STATE -> state.industryAccounts().stream()
                    .filter(account -> account.facilityId().equals(facility.id()))
                    .mapToDouble(IndustryAccount::operatingCashCredits).findFirst().orElse(0.0);
            default -> Double.MAX_VALUE;
        };
        return new Snapshot(accountId, balance, protectedCash, minimumCash,
                Math.max(0.0, balance - Math.min(balance, protectedCash)));
    }
}
