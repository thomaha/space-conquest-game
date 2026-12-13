package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;

import java.util.Optional;

/** On-demand distinction between negative net worth and inability to meet current bills. */
public final class CorporateBankruptcyAssessment {
    private static final double EPSILON_CREDITS = 1e-6;

    private CorporateBankruptcyAssessment() {}

    public record Assessment(String corporationId, double netWorthCredits, double cashCredits,
                             double replacementReserveCredits, double payableCashCredits,
                             double dueBillCredits, double cashShortfallCredits,
                             double securedCollateralLimitCredits, boolean insolvent,
                             boolean paymentDefault, boolean bankruptcyCandidate) {}

    public static Optional<Assessment> assess(GameState state, String corporationId) {
        if (state == null || corporationId == null || corporationId.isBlank()) return Optional.empty();
        Corporation corporation = state.corporations().stream()
                .filter(item -> corporationId.equals(item.id())).findFirst().orElse(null);
        if (corporation == null) return Optional.empty();

        CorporateValuation.Valuation valuation = CorporateValuation.value(state, corporation);
        double dueBills = unpaidOperatingInvoices(state, corporationId)
                + unpaidProfitTax(state, corporationId) + accruedLoanInterest(state, corporationId);
        double cash = Math.max(0.0, corporation.liquidCapitalReserves());
        double replacementReserve = Math.max(0.0, state.businessLedger().account(corporationId)
                .replacementReserveCredits());
        double payableCash = cash + replacementReserve;
        double shortfall = Math.max(0.0, dueBills - payableCash);
        boolean insolvent = valuation.netWorthCredits() < -EPSILON_CREDITS;
        boolean paymentDefault = dueBills > payableCash + EPSILON_CREDITS;
        return Optional.of(new Assessment(corporationId, valuation.netWorthCredits(), cash,
                replacementReserve, payableCash, dueBills, shortfall,
                Math.max(0.0, valuation.netWorthCredits()), insolvent,
                paymentDefault, insolvent && paymentDefault));
    }

    private static double unpaidOperatingInvoices(GameState state, String corporationId) {
        String prefix = BusinessServices.ownerPrefix(corporationId);
        return state.businessLedger().unpaidExpenses().entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(prefix))
                .mapToDouble(java.util.Map.Entry::getValue).sum();
    }

    private static double unpaidProfitTax(GameState state, String corporationId) {
        return state.corporateTaxAccounts().stream()
                .filter(account -> corporationId.equals(account.corporationId()))
                .mapToDouble(CorporateTaxAccount::unpaidTaxCredits).sum();
    }

    private static double accruedLoanInterest(GameState state, String corporationId) {
        return state.financialDebtLedger().instruments().stream()
                .filter(debt -> "CORPORATION".equals(debt.borrowerType())
                        && corporationId.equals(debt.borrowerId()))
                .mapToDouble(DebtInstrument::accruedInterestCredits).sum();
    }
}
