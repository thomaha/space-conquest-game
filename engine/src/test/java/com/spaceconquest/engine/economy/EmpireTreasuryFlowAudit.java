package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.GameState;

import java.util.Map;
import java.util.TreeMap;

/** Reports journaled sources and uses of empire treasury cash in a bounded economy audit. */
final class EmpireTreasuryFlowAudit {
    private record Flow(double debits, double credits) {
        private Flow add(FinancialPosting posting) {
            return new Flow(debits + posting.debitCredits(), credits + posting.creditCredits());
        }
    }

    private EmpireTreasuryFlowAudit() {}

    static String render(GameState state) {
        Map<String, Flow> byEventAndClass = new TreeMap<>();
        for (FinancialPostingBatch batch : state.financialDebtLedger().journal()) {
            for (FinancialPosting posting : batch.postings()) {
                if (!"EMPIRE".equals(posting.accountType()) || !"CASH".equals(posting.accountClass())) continue;
                String key = batch.eventType() + " | " + posting.accountId();
                byEventAndClass.merge(key, new Flow(0, 0).add(posting), (left, right) ->
                        new Flow(left.debits() + right.debits(), left.credits() + right.credits()));
            }
        }
        StringBuilder report = new StringBuilder("\n## Journaled empire treasury cash flows\n\n")
                .append("Posted cash movements during the audited run, grouped by event and receiving or paying empire. ")
                .append("This excludes cash changes that have no financial journal posting.\n\n")
                .append("| Event and empire | Debits | Credits | Net credits |\n")
                .append("| --- | ---: | ---: | ---: |\n");
        byEventAndClass.forEach((key, flow) -> report.append(String.format(java.util.Locale.ROOT,
                "| %s | %.2f | %.2f | %.2f |%n", key, flow.debits(), flow.credits(),
                flow.credits() - flow.debits())));
        return report.toString();
    }
}
