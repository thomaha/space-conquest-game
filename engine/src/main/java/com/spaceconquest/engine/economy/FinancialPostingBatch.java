package com.spaceconquest.engine.economy;

import java.util.List;

/** Balanced, saved double-entry postings for one financial event. */
public record FinancialPostingBatch(String id, long turn, String eventType, String referenceId,
                                    List<FinancialPosting> postings) {
    public FinancialPostingBatch {
        if (blank(id) || turn < 0 || blank(eventType) || blank(referenceId))
            throw new IllegalArgumentException("Financial posting batch requires identifiers and a valid turn");
        postings = postings == null ? List.of() : List.copyOf(postings);
        if (postings.size() < 2 || postings.stream().anyMatch(java.util.Objects::isNull))
            throw new IllegalArgumentException("A financial posting batch requires at least two postings");
        double debits = postings.stream().mapToDouble(FinancialPosting::debitCredits).sum();
        double credits = postings.stream().mapToDouble(FinancialPosting::creditCredits).sum();
        if (!Double.isFinite(debits) || Math.abs(debits - credits) > Math.max(0.0001, debits * 1e-10))
            throw new IllegalArgumentException("Financial posting batch is not balanced");
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
