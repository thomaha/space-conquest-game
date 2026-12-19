package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.*;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Shared realized business result after current-period financing costs and receipts. */
public final class BusinessEarnings {
    public record OwnerResults(Map<String, Double> resultCredits,
                               Map<String, Double> interestExpenseCredits,
                               Map<String, Double> miningProfitCredits) {
        public OwnerResults {
            resultCredits = Map.copyOf(resultCredits);
            interestExpenseCredits = Map.copyOf(interestExpenseCredits);
            miningProfitCredits = Map.copyOf(miningProfitCredits);
        }
    }

    private BusinessEarnings() {}
    public static double result(GameState state, String owner) {
        return resultsByOwner(state, Set.of(owner)).resultCredits().getOrDefault(owner, 0.0);
    }

    public static OwnerResults resultsByOwner(GameState state, Collection<String> requestedOwners) {
        Set<String> owners = Set.copyOf(requestedOwners);
        var results = new HashMap<String, Double>();
        var interestExpenses = new HashMap<String, Double>();
        var mining = new HashMap<String, Double>();
        owners.forEach(owner -> results.put(owner, 0.0));
        var facilityOwner = new HashMap<String, String>();
        var facilityIdsByOwner = new HashMap<String, Set<String>>();
        for (var facility : state.industrialFacilities()) {
            String owner = facility.ownerEntityId();
            if (!owners.contains(owner) || IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) continue;
            facilityOwner.put(facility.id(), owner);
            facilityIdsByOwner.computeIfAbsent(owner, ignored -> new HashSet<>()).add(facility.id());
        }
        for (var account : state.industryAccounts()) {
            String owner = facilityOwner.get(account.facilityId());
            if (owner != null) results.merge(owner, account.realizedResultCredits(), Double::sum);
        }
        for (var route : state.tradeRoutes()) if (owners.contains(route.ownerEntityId()))
            results.merge(route.ownerEntityId(), route.dailyOperatingResultCredits(), Double::sum);
        var elevatorIds = new HashSet<String>();
        state.spaceElevators().forEach(elevator -> elevatorIds.add(elevator.id()));
        for (var activity : state.launchActivities()) {
            String owner = activity.providerOwnerId();
            if (owners.contains(owner) && !facilityIdsByOwner.getOrDefault(owner, Set.of())
                    .contains(activity.providerId()) && elevatorIds.contains(activity.providerId()))
                results.merge(owner, activity.feeCredits() - activity.powerCostCredits(), Double::sum);
        }
        var taxAccounts = new HashMap<String, CorporateTaxAccount>();
        for (var account : state.corporateTaxAccounts()) taxAccounts.putIfAbsent(account.corporationId(), account);
        for (String owner : owners) {
            var taxAccount = taxAccounts.get(owner);
            double yardMarker = taxAccount == null ? state.businessLedger().account(owner).settledShipyardProfitCredits()
                    : taxAccount.settledShipyardProfitCredits();
            results.merge(owner, state.shipyardLedger().cumulativeProfit().getOrDefault(owner, 0.0)
                    - yardMarker, Double::sum);
            if (taxAccount != null)
                results.merge(owner, -taxAccount.settledMiningProfitCredits(), Double::sum);
        }
        for (var economy : state.shipMiningState().economics().values()) {
            String owner = economy.ownerId();
            if (!owners.contains(owner)) continue;
            double profit = economy.byMaterial().values().stream().mapToDouble(resource ->
                    resource.revenueWithCostQuoteCredits() - resource.estimatedMinerFuelCostCredits()).sum();
            mining.merge(owner, profit, Double::sum);
        }
        mining.forEach((owner, profit) -> results.merge(owner, profit, Double::sum));
        Set<String> corporations = new HashSet<>();
        state.corporations().forEach(corporation -> corporations.add(corporation.id()));
        for (var batch : state.financialDebtLedger().journal()) {
            if (batch.turn() != state.turn()) continue;
            for (var posting : batch.postings()) {
                String owner = posting.accountId();
                if (!owners.contains(owner)) continue;
                String ownerType = corporations.contains(owner) ? "CORPORATION" : "EMPIRE";
                if (!ownerType.equals(posting.accountType())) continue;
                if ("INTEREST_EXPENSE".equals(posting.accountClass())) {
                    interestExpenses.merge(owner, posting.debitCredits(), Double::sum);
                    results.merge(owner, -posting.debitCredits(), Double::sum);
                } else if ("INTEREST_INCOME".equals(posting.accountClass()))
                    results.merge(owner, posting.creditCredits(), Double::sum);
            }
        }
        for (String owner : owners) results.merge(owner,
                -state.businessLedger().account(owner).externalServicesPaidToday(), Double::sum);
        return new OwnerResults(results, interestExpenses, mining);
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
