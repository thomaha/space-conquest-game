package com.spaceconquest.engine.economy;

/** A saved creditor-aware debt contract with daily simple-interest accrual. */
public record DebtInstrument(
        String id,
        String borrowerType,
        String borrowerId,
        String creditorType,
        String creditorId,
        String purpose,
        double principalCredits,
        double annualInterestRate,
        double accruedInterestCredits,
        long originatedTurn,
        long interestAccruedThroughTurn
) {
    private static final double DAYS_PER_YEAR = 365.25;

    public DebtInstrument {
        if (blank(id) || blank(borrowerType) || blank(borrowerId) || blank(creditorType)
                || blank(creditorId) || blank(purpose)) {
            throw new IllegalArgumentException("Debt requires an id, borrower, creditor and purpose");
        }
        if (borrowerType.equals(creditorType) && borrowerId.equals(creditorId))
            throw new IllegalArgumentException("A debt party cannot owe itself");
        if (!finiteNonnegative(principalCredits) || !Double.isFinite(annualInterestRate)
                || annualInterestRate <= 0.0 || !finiteNonnegative(accruedInterestCredits)
                || originatedTurn < 0 || interestAccruedThroughTurn < originatedTurn) {
            throw new IllegalArgumentException("Invalid debt amount, rate or turn");
        }
    }

    public DebtInstrument accrueThrough(long turn) {
        if (turn < interestAccruedThroughTurn) throw new IllegalArgumentException("Debt cannot accrue backwards");
        long days = turn - interestAccruedThroughTurn;
        if (days == 0) return this;
        if (principalCredits == 0.0) {
            return new DebtInstrument(id, borrowerType, borrowerId, creditorType, creditorId, purpose,
                    0.0, annualInterestRate, accruedInterestCredits, originatedTurn, turn);
        }
        double interest = principalCredits * annualInterestRate * days / DAYS_PER_YEAR;
        return new DebtInstrument(id, borrowerType, borrowerId, creditorType, creditorId, purpose,
                principalCredits, annualInterestRate, accruedInterestCredits + interest,
                originatedTurn, turn);
    }

    /** Adds a compatible advance after settling interest on the existing principal through this turn. */
    public DebtInstrument increasePrincipal(double additionalCredits, long turn) {
        if (!Double.isFinite(additionalCredits) || additionalCredits <= 0.0)
            throw new IllegalArgumentException("Additional loan principal must be positive and finite");
        DebtInstrument accrued = accrueThrough(turn);
        return new DebtInstrument(id, borrowerType, borrowerId, creditorType, creditorId, purpose,
                accrued.principalCredits + additionalCredits, annualInterestRate,
                accrued.accruedInterestCredits, originatedTurn, turn);
    }

    /** Applies payment to accrued interest first, then reduces principal. */
    public Repayment repay(double offeredCredits) {
        if (!finiteNonnegative(offeredCredits)) throw new IllegalArgumentException("Repayment must be nonnegative");
        double interestPaid = Math.min(accruedInterestCredits, offeredCredits);
        double principalPaid = Math.min(principalCredits, offeredCredits - interestPaid);
        DebtInstrument remaining = new DebtInstrument(id, borrowerType, borrowerId, creditorType, creditorId,
                purpose, principalCredits - principalPaid, annualInterestRate,
                accruedInterestCredits - interestPaid, originatedTurn, interestAccruedThroughTurn);
        return new Repayment(remaining, interestPaid, principalPaid);
    }

    public double totalDueCredits() { return principalCredits + accruedInterestCredits; }

    public record Repayment(DebtInstrument remaining, double interestPaidCredits, double principalPaidCredits) {}

    private static boolean finiteNonnegative(double amount) {
        return Double.isFinite(amount) && amount >= 0.0;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
