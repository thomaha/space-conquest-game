package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pays allocated corporate loan claims from cash in cases with no other estate property or claims. */
public final class CorporateLiquidationCashSettlement {
    private static final String CORPORATION = "CORPORATION";
    private static final String EMPIRE = "EMPIRE";
    private static final String CASH_PREFIX = "cash:";

    private CorporateLiquidationCashSettlement() {}

    public record Result(GameState state, boolean eligible, Map<String, Double> paidByCreditor,
                         double unpaidLoanCredits, List<String> blockers) {
        public Result {
            paidByCreditor = Map.copyOf(paidByCreditor);
            blockers = List.copyOf(blockers);
        }
    }

    /** Applies one deterministic pro-rata cash distribution and records payments through the debt processor. */
    public static Result settle(GameState state, String corporationId) {
        if (state == null || corporationId == null || corporationId.isBlank())
            return new Result(state, false, Map.of(), 0.0, List.of("invalid_request"));
        CorporateLiquidationPlanner.Plan plan = CorporateLiquidationPlanner.plan(state, corporationId);
        List<String> blockers = blockers(state, corporationId, plan);
        if (!blockers.isEmpty()) return new Result(state, false, Map.of(), loanDue(state, corporationId), blockers);

        Map<String, Double> remainingByCreditor = new LinkedHashMap<>(allocatedLoanPayments(plan));
        GameState current = state;
        for (var debt : state.financialDebtLedger().instruments().stream()
                .filter(item -> CORPORATION.equals(item.borrowerType())
                        && corporationId.equals(item.borrowerId()))
                .sorted(java.util.Comparator.comparing(DebtInstrument::id)).toList()) {
            String creditor = key(debt.creditorType(), debt.creditorId());
            double target = remainingByCreditor.getOrDefault(creditor, 0.0);
            if (target <= 1e-9) continue;
            DebtInstrument beforeDebt = current.financialDebtLedger().instruments().stream()
                    .filter(item -> item.id().equals(debt.id())).findFirst()
                    .orElse(null);
            if (beforeDebt == null) continue;
            current = new FinancialDebtProcessor().repay(current, debt.id(), CORPORATION,
                    corporationId, Math.min(target, beforeDebt.totalDueCredits()));
            DebtInstrument afterDebt = current.financialDebtLedger().instruments().stream()
                    .filter(item -> item.id().equals(debt.id())).findFirst().orElse(beforeDebt);
            double actuallyPaid = Math.max(0.0, beforeDebt.totalDueCredits() - afterDebt.totalDueCredits());
            remainingByCreditor.put(creditor, Math.max(0.0, target - actuallyPaid));
        }
        Map<String, Double> paid = paymentsMade(state, current, corporationId);
        double unpaid = loanDue(current, corporationId);
        return new Result(current, true, paid, unpaid, List.of());
    }

    private static double loanDue(GameState state, String corporationId) {
        if (state == null || corporationId == null) return 0.0;
        return state.financialDebtLedger().instruments().stream()
                .filter(item -> CORPORATION.equals(item.borrowerType())
                        && corporationId.equals(item.borrowerId()))
                .mapToDouble(DebtInstrument::totalDueCredits).sum();
    }

    private static List<String> blockers(GameState state, String corporationId,
                                          CorporateLiquidationPlanner.Plan plan) {
        java.util.ArrayList<String> reasons = new java.util.ArrayList<>();
        if (state == null || corporationId == null || corporationId.isBlank()) return List.of("invalid_request");
        if (state.corporations().stream().noneMatch(item -> corporationId.equals(item.id())))
            return List.of("corporation_missing");
        double cash = state.corporations().stream().filter(item -> corporationId.equals(item.id()))
                .mapToDouble(item -> Math.max(0.0, item.liquidCapitalReserves())).findFirst().orElse(0.0);
        if (cash <= 1e-9) reasons.add("no_cash_available_for_distribution");
        if (!plan.creditorClaimsComplete()) reasons.add("unresolved_claims");
        if (!plan.contractsToCancel().isEmpty()) reasons.add("open_supplier_contracts");
        if (!plan.unpricedAssetIds().isEmpty()) reasons.add("unpriced_assets");
        boolean candidate = CorporateBankruptcyAssessment.assess(state, corporationId)
                .map(CorporateBankruptcyAssessment.Assessment::bankruptcyCandidate).orElse(false);
        if (!candidate) reasons.add("not_bankruptcy_candidate");
        if (state.corporateTaxAccounts().stream().anyMatch(item -> corporationId.equals(item.corporationId())
                && item.unpaidTaxCredits() > 1e-9)) reasons.add("unpaid_tax_claims");
        if (hasUnpaidOperatingBills(state, corporationId)) reasons.add("unpaid_operating_claims");
        if (hasUnpaidPublicProfitTax(state, corporationId)) reasons.add("unpaid_public_profit_tax");
        if (state.businessLedger().account(corporationId).replacementReserveCredits() > 1e-9)
            reasons.add("replacement_reserve_not_cash");
        if (!allAssetsAreCash(plan)) reasons.add("noncash_estate_assets");
        if (!allClaimsAreLoans(state, corporationId)) reasons.add("nonloan_claims");
        return List.copyOf(reasons);
    }

    private static boolean hasUnpaidOperatingBills(GameState state, String corporationId) {
        String prefix = BusinessServices.ownerPrefix(corporationId);
        return state.businessLedger().unpaidExpenses().entrySet().stream()
                .anyMatch(entry -> entry.getKey().startsWith(prefix) && entry.getValue() > 1e-9);
    }

    private static boolean hasUnpaidPublicProfitTax(GameState state, String corporationId) {
        java.util.Set<String> facilityIds = state.industrialFacilities().stream()
                .filter(item -> corporationId.equals(item.ownerEntityId()))
                .map(com.spaceconquest.engine.industry.IndustrialFacility::id)
                .collect(java.util.stream.Collectors.toSet());
        return state.businessLedger().unpaidPublicProfitTaxByFacility().entrySet().stream()
                .anyMatch(entry -> facilityIds.contains(entry.getKey()) && entry.getValue() > 1e-9);
    }

    private static boolean allAssetsAreCash(CorporateLiquidationPlanner.Plan plan) {
        return plan.distribution().allocations().stream().allMatch(item -> item.assetId().startsWith(CASH_PREFIX))
                && plan.distribution().undistributedAssetIds().stream()
                .allMatch(item -> item.startsWith(CASH_PREFIX));
    }

    private static boolean allClaimsAreLoans(GameState state, String corporationId) {
        return state.financialDebtLedger().instruments().stream()
                .filter(item -> CORPORATION.equals(item.borrowerType())
                        && corporationId.equals(item.borrowerId()) && item.totalDueCredits() > 1e-9)
                .allMatch(item -> (EMPIRE.equals(item.creditorType()) || CORPORATION.equals(item.creditorType()))
                        && !corporationId.equals(item.creditorId()));
    }

    private static Map<String, Double> allocatedLoanPayments(CorporateLiquidationPlanner.Plan plan) {
        Map<String, Double> result = new LinkedHashMap<>();
        for (CorporateLiquidationAllocator.Allocation allocation : plan.distribution().allocations()) {
            if (allocation.assetId().startsWith(CASH_PREFIX) && allocation.claimCreditCredits() > 1e-9)
                result.merge(key(allocation.creditorType(), allocation.creditorId()),
                        allocation.claimCreditCredits(), Double::sum);
        }
        return result;
    }

    private static Map<String, Double> paymentsMade(GameState before, GameState after, String corporationId) {
        Map<String, Double> beforeDue = dueByCreditor(before, corporationId);
        Map<String, Double> afterDue = dueByCreditor(after, corporationId);
        Map<String, Double> paid = new LinkedHashMap<>();
        beforeDue.forEach((creditor, amount) -> {
            double reduction = Math.max(0.0, amount - afterDue.getOrDefault(creditor, 0.0));
            if (reduction > 1e-9) paid.put(creditor, reduction);
        });
        return Map.copyOf(paid);
    }

    private static Map<String, Double> dueByCreditor(GameState state, String corporationId) {
        Map<String, Double> result = new LinkedHashMap<>();
        state.financialDebtLedger().instruments().stream()
                .filter(item -> CORPORATION.equals(item.borrowerType())
                        && corporationId.equals(item.borrowerId()))
                .forEach(item -> result.merge(key(item.creditorType(), item.creditorId()),
                        item.totalDueCredits(), Double::sum));
        return result;
    }

    private static String key(String type, String id) { return type + ":" + id; }
}
