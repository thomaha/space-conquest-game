package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.*;
import java.util.stream.Collectors;

/** Shared realized business result after current-period financing costs and receipts. */
public final class BusinessEarnings {
    private BusinessEarnings() {}
    public static double result(GameState state, String owner) {
        var ids = state.industrialFacilities().stream().filter(f -> f.ownerEntityId().equals(owner)
                && !IndustrialFacility.HIVE_GRID.equals(f.ownershipType())).map(IndustrialFacility::id).collect(Collectors.toSet());
        double result = state.industryAccounts().stream().filter(a -> ids.contains(a.facilityId()))
                .mapToDouble(IndustryAccount::realizedResultCredits).sum();
        result += state.tradeRoutes().stream().filter(r -> owner.equals(r.ownerEntityId())).mapToDouble(r -> r.dailyOperatingResultCredits()).sum();
        result += state.launchActivities().stream().filter(a -> owner.equals(a.providerOwnerId())
                && !ids.contains(a.providerId())
                && state.spaceElevators().stream().anyMatch(e -> e.id().equals(a.providerId())))
                .mapToDouble(a -> a.feeCredits() - a.powerCostCredits()).sum();
        double marker = state.corporateTaxAccounts().stream().filter(a -> a.corporationId().equals(owner))
                .mapToDouble(CorporateTaxAccount::settledShipyardProfitCredits).findFirst()
                .orElse(state.businessLedger().account(owner).settledShipyardProfitCredits());
        result += state.shipyardLedger().cumulativeProfit().getOrDefault(owner, 0.0) - marker;
        double miningMarker = state.corporateTaxAccounts().stream().filter(a -> a.corporationId().equals(owner))
                .mapToDouble(CorporateTaxAccount::settledMiningProfitCredits).findFirst().orElse(0.0);
        result += cumulativeMiningProfit(state, owner) - miningMarker;
        String ownerType = state.corporations().stream().anyMatch(corporation -> owner.equals(corporation.id()))
                ? "CORPORATION" : "EMPIRE";
        result -= currentPeriodInterest(state, ownerType, owner, "INTEREST_EXPENSE", true);
        result += currentPeriodInterest(state, ownerType, owner, "INTEREST_INCOME", false);
        return result - state.businessLedger().account(owner).externalServicesPaidToday();
    }

    public static double currentInterestExpense(GameState state, String ownerId) {
        return currentPeriodInterest(state, ownerType(state, ownerId), ownerId, "INTEREST_EXPENSE", true);
    }

    static double cumulativeMiningProfit(GameState state, String ownerId) {
        return state.shipMiningState().economics().values().stream()
                .filter(totals -> ownerId.equals(totals.ownerId()))
                .flatMap(totals -> totals.byMaterial().values().stream())
                .mapToDouble(resource -> resource.revenueWithCostQuoteCredits()
                        - resource.estimatedMinerFuelCostCredits()).sum();
    }

    private static String ownerType(GameState state, String ownerId) {
        return state.corporations().stream().anyMatch(corporation -> ownerId.equals(corporation.id()))
                ? "CORPORATION" : "EMPIRE";
    }

    private static double currentPeriodInterest(GameState state, String ownerType, String ownerId,
                                                String accountClass, boolean expense) {
        return state.financialDebtLedger().journal().stream()
                .filter(batch -> batch.turn() == state.turn())
                .flatMap(batch -> batch.postings().stream())
                .filter(posting -> ownerType.equals(posting.accountType())
                        && ownerId.equals(posting.accountId()) && accountClass.equals(posting.accountClass()))
                .mapToDouble(posting -> expense ? posting.debitCredits() : posting.creditCredits()).sum();
    }
}
