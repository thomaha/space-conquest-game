package com.spaceconquest.engine.economy;

/** Hub trading cash and demand-backed credit debt used to bridge verified market demand. */
public record MarketAccount(String hubId, double unsettledSalesCredits, double demandBackedCreditDebtCredits) {
    public MarketAccount {
        if (hubId == null || hubId.isBlank() || !Double.isFinite(unsettledSalesCredits)
                || unsettledSalesCredits < 0.0 || !Double.isFinite(demandBackedCreditDebtCredits)
                || demandBackedCreditDebtCredits < 0.0) {
            throw new IllegalArgumentException("Market account requires a hub and nonnegative finite balances");
        }
    }

    public MarketAccount(String hubId, double unsettledSalesCredits) {
        this(hubId, unsettledSalesCredits, 0.0);
    }

    /** Buyer receipts repay supplier debt before becoming spendable hub cash. */
    public MarketAccount receive(double credits) {
        double received = Math.max(0.0, credits);
        double repayment = Math.min(demandBackedCreditDebtCredits, received);
        return new MarketAccount(hubId, unsettledSalesCredits + received - repayment,
                demandBackedCreditDebtCredits - repayment);
    }

    /** Pays from cash already held by the hub and leaves any unpaid amount untouched. */
    public MarketAccount spendCash(double credits) {
        double spent = Math.min(unsettledSalesCredits, Math.max(0.0, credits));
        return new MarketAccount(hubId, unsettledSalesCredits - spent, demandBackedCreditDebtCredits);
    }

    /** Records supplier financing for a delivery that is backed by certified market demand. */
    public MarketAccount borrowForDemand(double credits) {
        return new MarketAccount(hubId, unsettledSalesCredits,
                demandBackedCreditDebtCredits + Math.max(0.0, credits));
    }

    /** Applies receipts or cash-paid expenses without discarding the outstanding supplier debt. */
    public MarketAccount adjustCash(double delta) {
        return delta >= 0.0 ? receive(delta) : spendCash(-delta);
    }
}
