package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustrialFacility;
import java.util.*;

/** Direct household and business subscriptions cover private utility operating deficits. */
final class PrivateUtilitySubscriptionSettlement {
    record Result(GameState state, Map<String, IndustryAccount> industryAccounts,
                  Map<String, Double> industryPaymentsByOwner,
                  List<FinancialDebtLedger.CashTransfer> transfers) {}
    private record PayerOwner(String bodyId, String ownerId) {}
    private record TransferKey(String bodyId, String payerType, String payerId, String providerId) {}
    private record HouseholdPayments(List<HouseholdAccount> accounts, Map<String, Double> byBody) {}
    private record IndustryPayments(Map<PayerOwner, Double> byBodyAndOwner, Map<String, Double> byOwner) {}
    private PrivateUtilitySubscriptionSettlement() {}

    static Result settle(GameState state, Map<String, IndustryAccount> accounts,
                         Map<String, Double> requiredCreditsByProvider) {
        var policy = PrivateUtilitySubscriptionPolicy.load();
        var providers = privateProviders(state, policy, requiredCreditsByProvider);
        if (providers.isEmpty()) return empty(state, accounts);
        Map<String, Double> needByBody = needsByBody(providers, requiredCreditsByProvider);
        HouseholdPayments households = collectHouseholds(state, needByBody, policy.householdPayerShare());
        GameState chargedState = state.toBuilder().householdAccounts(households.accounts()).build();
        IndustryPayments industries = collectIndustries(chargedState, accounts, policy, needByBody,
                1.0 - policy.householdPayerShare());
        var transfersByPair = new HashMap<TransferKey, Double>();
        var receiptsByFacility = distributeReceipts(providers, requiredCreditsByProvider, households.byBody(),
                industries.byBodyAndOwner(), transfersByPair, chargedState);
        var ownerChanges = new HashMap<String, Double>();
        var nextAccounts = new HashMap<>(accounts);
        for (var entry : receiptsByFacility.entrySet()) {
            if (entry.getValue() <= 0) continue;
            var facility = providers.get(entry.getKey());
            var account = nextAccounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            nextAccounts.put(facility.id(), account.withServiceSubscriptionRevenue(entry.getValue()));
            ownerChanges.merge(facility.ownerEntityId(), entry.getValue(), Double::sum);
        }
        industries.byOwner().forEach((owner, amount) -> ownerChanges.merge(owner, -amount, Double::sum));
        GameState updated = BusinessCash.changeAll(chargedState, ownerChanges);
        List<FinancialDebtLedger.CashTransfer> transfers = transferJournal(chargedState, transfersByPair);
        return new Result(updated, Map.copyOf(nextAccounts), industries.byOwner(), transfers);
    }

    private static Map<String, IndustrialFacility> privateProviders(GameState state,
            PrivateUtilitySubscriptionPolicy policy, Map<String, Double> required) {
        var result = new TreeMap<String, IndustrialFacility>();
        for (var facility : state.industrialFacilities()) {
            if (IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())
                    && policy.isProvider(facility.applicationId())
                    && required.getOrDefault(facility.id(), 0.0) > 0) result.put(facility.id(), facility);
        }
        return result;
    }

    private static Map<String, Double> needsByBody(Map<String, IndustrialFacility> providers,
                                                    Map<String, Double> required) {
        var result = new HashMap<String, Double>();
        providers.values().forEach(facility -> result.merge(facility.planetId(),
                required.getOrDefault(facility.id(), 0.0), Double::sum));
        return result;
    }

    private static HouseholdPayments collectHouseholds(GameState state, Map<String, Double> needByBody,
                                                         double payerShare) {
        var population = new HashMap<String, Long>();
        for (var account : state.householdAccounts()) if (account.headcount() > 0)
            population.merge(account.bodyId(), account.headcount(), Long::sum);
        var collected = new HashMap<String, Double>();
        var updated = new ArrayList<HouseholdAccount>(state.householdAccounts().size());
        for (var account : state.householdAccounts()) {
            long residents = population.getOrDefault(account.bodyId(), 0L);
            double due = residents <= 0 ? 0 : needByBody.getOrDefault(account.bodyId(), 0.0)
                    * payerShare * account.headcount() / residents;
            double paid = Math.min(Math.max(0, account.savingsCredits()), due);
            updated.add(account.withAdditionalServiceSpendingCredits(paid));
            if (paid > 0) collected.merge(account.bodyId(), paid, Double::sum);
        }
        return new HouseholdPayments(List.copyOf(updated), Map.copyOf(collected));
    }

    private static IndustryPayments collectIndustries(GameState state, Map<String, IndustryAccount> accounts,
            PrivateUtilitySubscriptionPolicy policy, Map<String, Double> needByBody, double payerShare) {
        var providerIds = new HashSet<String>();
        state.industrialFacilities().stream().filter(f -> policy.isProvider(f.applicationId()))
                .forEach(f -> providerIds.add(f.id()));
        var workersByBody = new HashMap<String, Long>();
        for (var facility : state.industrialFacilities()) {
            if (providerIds.contains(facility.id()) || !privateFacility(facility)) continue;
            var account = accounts.get(facility.id());
            if (account != null && account.paidWorkers() > 0)
                workersByBody.merge(facility.planetId(), (long) account.paidWorkers(), Long::sum);
        }
        var ownerCash = new HashMap<String, Double>();
        state.corporations().forEach(c -> ownerCash.put(c.id(), c.liquidCapitalReserves()));
        var byBodyAndOwner = new HashMap<PayerOwner, Double>();
        var byOwner = new HashMap<String, Double>();
        for (var facility : state.industrialFacilities().stream()
                .sorted(Comparator.comparing(IndustrialFacility::id)).toList()) {
            if (providerIds.contains(facility.id()) || !privateFacility(facility)) continue;
            var account = accounts.get(facility.id());
            long bodyWorkers = workersByBody.getOrDefault(facility.planetId(), 0L);
            if (account == null || account.paidWorkers() <= 0 || bodyWorkers <= 0) continue;
            double due = needByBody.getOrDefault(facility.planetId(), 0.0) * payerShare
                    * account.paidWorkers() / bodyWorkers;
            double cash = ownerCash.getOrDefault(facility.ownerEntityId(), 0.0);
            double paid = Math.min(due, cash);
            if (paid <= 0) continue;
            ownerCash.put(facility.ownerEntityId(), cash - paid);
            byBodyAndOwner.merge(new PayerOwner(facility.planetId(), facility.ownerEntityId()), paid, Double::sum);
            byOwner.merge(facility.ownerEntityId(), paid, Double::sum);
        }
        return new IndustryPayments(Map.copyOf(byBodyAndOwner), Map.copyOf(byOwner));
    }

    private static Map<String, Double> distributeReceipts(Map<String, IndustrialFacility> providers,
            Map<String, Double> required, Map<String, Double> householdCollected,
            Map<PayerOwner, Double> industryCollected, Map<TransferKey, Double> transfers, GameState state) {
        var result = new HashMap<String, Double>();
        Map<String, Map<String, Double>> byBody = new HashMap<>();
        providers.values().forEach(f -> byBody.computeIfAbsent(f.planetId(), ignored -> new HashMap<>())
                .put(f.id(), required.getOrDefault(f.id(), 0.0)));
        for (var bodyEntry : byBody.entrySet()) {
            String body = bodyEntry.getKey();
            Map<String, Double> providerNeeds = bodyEntry.getValue();
            double totalNeed = providerNeeds.values().stream().mapToDouble(Double::doubleValue).sum();
            addReceipts(body, "HOUSEHOLD_GROUP", body, householdCollected.getOrDefault(body, 0.0),
                    providerNeeds, totalNeed, providers, transfers, result);
            for (var entry : industryCollected.entrySet()) if (body.equals(entry.getKey().bodyId()))
                addReceipts(body, ownerType(state, entry.getKey().ownerId()), entry.getKey().ownerId(),
                        entry.getValue(), providerNeeds, totalNeed, providers, transfers, result);
        }
        return Map.copyOf(result);
    }

    private static void addReceipts(String body, String payerType, String payerId, double amount,
            Map<String, Double> providerNeeds, double totalNeed, Map<String, IndustrialFacility> providers,
            Map<TransferKey, Double> transfers, Map<String, Double> receipts) {
        if (amount <= 0 || totalNeed <= 0) return;
        providerNeeds.forEach((id, need) -> {
            double payment = amount * need / totalNeed;
            if (payment <= 0) return;
            receipts.merge(id, payment, Double::sum);
            transfers.merge(new TransferKey(body, payerType, payerId, providers.get(id).ownerEntityId()),
                    payment, Double::sum);
        });
    }

    private static List<FinancialDebtLedger.CashTransfer> transferJournal(GameState state,
            Map<TransferKey, Double> transfers) {
        return transfers.entrySet().stream().map(entry -> new FinancialDebtLedger.CashTransfer(
                entry.getKey().payerType(), entry.getKey().payerId(),
                "HOUSEHOLD_GROUP".equals(entry.getKey().payerType()) ? "SAVINGS" : "CASH",
                ownerType(state, entry.getKey().providerId()), entry.getKey().providerId(), "CASH",
                entry.getValue(), state.turn(), "PRIVATE_UTILITY_SUBSCRIPTION", entry.getKey().bodyId())).toList();
    }

    private static boolean privateFacility(IndustrialFacility facility) {
        return IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType());
    }

    private static String ownerType(GameState state, String ownerId) {
        return state.corporations().stream().anyMatch(c -> c.id().equals(ownerId)) ? "CORPORATION" : "EMPIRE";
    }

    private static Result empty(GameState state, Map<String, IndustryAccount> accounts) {
        return new Result(state, Map.copyOf(accounts), Map.of(), List.of());
    }
}
