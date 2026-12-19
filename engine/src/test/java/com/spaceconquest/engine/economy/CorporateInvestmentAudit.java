package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import java.util.*;

/** Reports actual corporate reinvestment alongside reserve growth in an opening-economy audit. */
final class CorporateInvestmentAudit {
    private CorporateInvestmentAudit() {}

    static String render(GameState opening, GameState closing, String bodyId) {
        var investments = investmentCreditsByCorporation(opening, closing, bodyId);
        var corporations = corporationsById(opening, closing);
        var report = new StringBuilder("\n## Corporate investment and facility formation\n\n")
                .append("Recorded payments to corporate capital investment during the window, corporate reserve change, and facilities present on the selected body. An investment payment records the outflow; a facility may still be under construction.\n\n")
                .append("| Corporation | Opening reserves | Closing reserves | Reserve change | Retained detailed investment payments on body | Owned facilities on body at close |\n")
                .append("| --- | ---: | ---: | ---: | ---: | ---: |\n");
        for (String id : corporations.keySet()) {
            Corporation start = opening.corporations().stream().filter(value -> id.equals(value.id())).findFirst().orElse(null);
            Corporation end = closing.corporations().stream().filter(value -> id.equals(value.id())).findFirst().orElse(null);
            double openingCash = start == null ? 0.0 : start.liquidCapitalReserves();
            double closingCash = end == null ? 0.0 : end.liquidCapitalReserves();
            long ownedFacilities = closing.industrialFacilities().stream().filter(facility -> bodyId.equals(facility.planetId())
                    && id.equals(facility.ownerEntityId())).count();
            report.append(String.format(Locale.ROOT, "| %s | %.2f | %.2f | %+.2f | %.2f | %d |%n",
                    id, openingCash, closingCash, closingCash - openingCash,
                    investments.getOrDefault(id, 0.0), ownedFacilities));
        }
        appendInvestmentTotals(report, investments);
        appendHistoricalInvestmentSummary(report, closing);
        appendFacilityChanges(report, opening, closing, bodyId);
        appendProjects(report, closing, bodyId);
        appendConstructionLabor(report, closing, bodyId);
        return report.toString();
    }

    private static Map<String, Corporation> corporationsById(GameState opening, GameState closing) {
        Map<String, Corporation> values = new TreeMap<>();
        opening.corporations().forEach(value -> values.put(value.id(), value));
        closing.corporations().forEach(value -> values.put(value.id(), value));
        return values;
    }

    private static Map<String, Double> investmentCreditsByCorporation(GameState opening, GameState closing,
                                                                       String bodyId) {
        Map<String, Double> totals = new TreeMap<>();
        for (var batch : closing.financialDebtLedger().journal()) {
            if (!"INVESTMENT_PAYMENT".equals(batch.eventType()) || batch.turn() <= opening.turn()
                    || batch.turn() > closing.turn() || !batch.referenceId().contains(":" + bodyId + ":")) continue;
            batch.postings().stream().filter(posting -> "CORPORATION".equals(posting.accountType())
                    && "CAPITALIZED_INVESTMENT".equals(posting.accountClass())).forEach(posting ->
                    totals.merge(posting.accountId(), posting.debitCredits(), Double::sum));
        }
        return totals;
    }

    private static void appendInvestmentTotals(StringBuilder report, Map<String, Double> investments) {
        double total = investments.values().stream().mapToDouble(Double::doubleValue).sum();
        report.append(String.format(Locale.ROOT, "\nDetailed corporate investment payments retained with body references: %.2f credits across %d corporations.%n",
                total, investments.size()));
    }

    private static void appendHistoricalInvestmentSummary(StringBuilder report, GameState closing) {
        Map<String, Double> compacted = new TreeMap<>();
        long rollups = closing.financialDebtLedger().journal().stream()
                .filter(batch -> "HISTORICAL_ROLLUP".equals(batch.eventType())).count();
        closing.financialDebtLedger().journal().stream()
                .filter(batch -> "HISTORICAL_ROLLUP".equals(batch.eventType()))
                .flatMap(batch -> batch.postings().stream())
                .filter(posting -> "CORPORATION".equals(posting.accountType())
                        && "CAPITALIZED_INVESTMENT".equals(posting.accountClass()))
                .forEach(posting -> compacted.merge(posting.accountId(), posting.debitCredits(), Double::sum));
        double total = compacted.values().stream().mapToDouble(Double::doubleValue).sum();
        report.append(String.format(Locale.ROOT,
                "Historical journal rollups: %d; retained journal batches: %d of %d sequence numbers. "
                        + "Capitalized investment debits recoverable from rollups: %.2f credits across %d corporations.\n",
                rollups, closing.financialDebtLedger().journal().size(),
                closing.financialDebtLedger().nextPostingSequence(), total, compacted.size()));
        compacted.forEach((id, credits) -> report.append(String.format(Locale.ROOT,
                "- Rollup capital investment: %s %.2f credits (body attribution no longer retained).%n", id, credits)));
    }

    private static void appendFacilityChanges(StringBuilder report, GameState opening, GameState closing,
                                              String bodyId) {
        Set<String> initialIds = opening.industrialFacilities().stream().filter(value -> bodyId.equals(value.planetId()))
                .map(IndustrialFacility::id).collect(java.util.stream.Collectors.toSet());
        var added = closing.industrialFacilities().stream().filter(value -> bodyId.equals(value.planetId())
                        && !initialIds.contains(value.id())
                        && !IndustrialFacility.PUBLIC_STATE.equals(value.ownershipType()))
                .map(value -> value.applicationId() + " (" + value.id() + ", owner " + value.ownerEntityId() + ")")
                .sorted().toList();
        report.append("\nNew private facilities present on the body at close: ")
                .append(added.isEmpty() ? "none" : String.join("; ", added)).append(".\n");
    }

    private static void appendProjects(StringBuilder report, GameState closing, String bodyId) {
        var facilityIds = closing.industrialFacilities().stream().filter(value -> bodyId.equals(value.planetId())
                        && !IndustrialFacility.PUBLIC_STATE.equals(value.ownershipType()))
                .map(IndustrialFacility::id).collect(java.util.stream.Collectors.toSet());
        var projects = closing.expansionProjects().stream().filter(value -> facilityIds.contains(value.facilityId()))
                .map(value -> describeProject(closing, value))
                .sorted().toList();
        report.append("Corporate/private construction projects still active at close: ")
                .append(projects.isEmpty() ? "none" : String.join("; ", projects)).append(".\n");
    }

    private static String describeProject(GameState state,
            com.spaceconquest.engine.industry.FacilityExpansionProject project) {
        var shortfalls = project.requiredMaterialsKg().entrySet().stream()
                .filter(entry -> entry.getValue() > project.consumedMaterialsKg().getOrDefault(entry.getKey(), 0.0))
                .map(entry -> entry.getKey() + "=" + String.format(Locale.ROOT, "%.0f kg",
                        entry.getValue() - project.consumedMaterialsKg().getOrDefault(entry.getKey(), 0.0)))
                .sorted().toList();
        var crew = com.spaceconquest.engine.industry.FactoryConstruction.status(state, project.facilityId());
        return project.facilityId() + " tier " + project.targetTier() + " "
                + String.format(Locale.ROOT, "%.1f%% work", project.getProgressPercentage())
                + " (" + String.format(Locale.ROOT, "%.0f/%.0f hours", project.accumulatedWorkHours(),
                project.requiredWorkHours()) + ", materials outstanding "
                + (shortfalls.isEmpty() ? "none" : String.join(", ", shortfalls))
                + "; construction team " + crew.kind() + " " + crew.paidWorkers() + "/" + crew.workers()
                + " paid, allocated " + String.format(Locale.ROOT, "%.0f hours", crew.allocatedWork())
                + (crew.blocker().isBlank() ? "" : ", blocker=" + crew.blocker()) + ")";
    }

    private static void appendConstructionLabor(StringBuilder report, GameState state, String bodyId) {
        var teams = state.businessLedger().constructionTeams().values().stream()
                .filter(team -> bodyId.equals(team.body())).toList();
        if (teams.isEmpty()) return;
        report.append("\nConstruction crew labor availability by profession:\n\n")
                .append("| Team | Owner cash | Payroll job | Operating decision | Profession | Team positions | Paid crew | Working-age cohort | Unemployed in profession | Current industrial jobs | Artisan workers |\n")
                .append("| --- | ---: | --- | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |\n");
        var payrollJobs = com.spaceconquest.engine.industry.FactoryConstruction.payrollJobs(state);
        for (var team : teams) {
            var accounts = state.householdAccounts().stream().filter(account -> bodyId.equals(account.bodyId())
                    && team.profession().equals(account.professionId())).toList();
            double ownerCash = state.corporations().stream().filter(value -> team.owner().equals(value.id()))
                    .mapToDouble(Corporation::liquidCapitalReserves).findFirst()
                    .orElseGet(() -> state.empires().stream().filter(value -> team.owner().equals(value.id()))
                            .mapToDouble(com.spaceconquest.engine.Empire::treasuryCredits).findFirst().orElse(0.0));
            boolean jobPresent = payrollJobs.stream().anyMatch(job -> team.id().equals(job.id()));
            var decision = state.businessLedger().operatingDecisions().get(team.id());
            String decisionText = decision == null ? "none" : decision.requestedWorkers() + ":" + decision.reason();
            report.append(String.format(Locale.ROOT, "| %s | %.2f | %s | %s | %s | %d | %d | %d | %d | %d | %d |%n",
                    team.id(), ownerCash, jobPresent, decisionText, team.profession(), team.workers(), team.paidWorkers(),
                    accounts.stream().mapToLong(account -> account.employment().workingAge()).sum(),
                    accounts.stream().mapToLong(account -> account.employment().unemployedWorkers()).sum(),
                    accounts.stream().mapToLong(account -> account.employment().industryWorkers()).sum(),
                    accounts.stream().mapToLong(account -> account.employment().artisanWorkers()).sum()));
        }
    }
}
