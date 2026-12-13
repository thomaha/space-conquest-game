package com.spaceconquest.engine.economy;

/** Identifies the account owed an unpaid corporate operating invoice. */
public record BusinessCreditor(String accountType, String accountId) {
    public BusinessCreditor {
        if (accountType == null || accountType.isBlank() || accountId == null || accountId.isBlank())
            throw new IllegalArgumentException("A business creditor requires an account type and id");
    }
}
