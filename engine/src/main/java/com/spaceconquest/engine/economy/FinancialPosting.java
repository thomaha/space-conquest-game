package com.spaceconquest.engine.economy;

/** One debit or credit posting to a named financial account. */
public record FinancialPosting(String accountType, String accountId, String accountClass,
                               double debitCredits, double creditCredits) {
    public FinancialPosting {
        if (blank(accountType) || blank(accountId) || blank(accountClass)
                || !nonnegative(debitCredits) || !nonnegative(creditCredits)
                || (debitCredits == 0.0) == (creditCredits == 0.0)) {
            throw new IllegalArgumentException("Posting requires one positive debit or credit to a named account");
        }
    }

    public static FinancialPosting debit(String type, String id, String accountClass, double amount) {
        return new FinancialPosting(type, id, accountClass, amount, 0.0);
    }

    public static FinancialPosting credit(String type, String id, String accountClass, double amount) {
        return new FinancialPosting(type, id, accountClass, 0.0, amount);
    }

    private static boolean nonnegative(double amount) {
        return Double.isFinite(amount) && amount >= 0.0;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
