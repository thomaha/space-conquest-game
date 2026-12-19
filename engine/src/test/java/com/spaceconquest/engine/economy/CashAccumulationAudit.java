package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Compares opening and closing liquid balances by holder to make accumulation visible in the audit. */
final class CashAccumulationAudit {
    private CashAccumulationAudit() {}

    static String render(GameState opening, GameState closing, String bodyId) {
        var openingBalances = balances(opening, bodyId);
        var closingBalances = balances(closing, bodyId);
        var categories = new java.util.TreeSet<String>();
        categories.addAll(openingBalances.keySet());
        categories.addAll(closingBalances.keySet());
        var report = new StringBuilder("\n## Cash accumulation over the audit window\n\n")
                .append("Positive changes show where liquid credits accumulated; negative changes show drawdown. Household, market and facility balances are for the selected body; corporation, empire and replacement reserves are organization-wide. Market and municipal liabilities are reported separately and are not netted into cash holdings.\n\n")
                .append("| Cash holder | Opening credits | Closing credits | Change |\n")
                .append("| --- | ---: | ---: | ---: |\n");
        categories.stream().sorted((left, right) -> Double.compare(
                        closingBalances.getOrDefault(right, 0.0) - openingBalances.getOrDefault(right, 0.0),
                        closingBalances.getOrDefault(left, 0.0) - openingBalances.getOrDefault(left, 0.0)))
                .forEach(category -> appendRow(report, category, openingBalances, closingBalances));
        appendDividendSettlements(report, opening, closing);
        return report.toString();
    }

    private static void appendDividendSettlements(StringBuilder report, GameState opening, GameState closing) {
        Map<Long, Double> paymentsByTurn = new TreeMap<>();
        closing.financialDebtLedger().journal().stream()
                .filter(batch -> "HOUSEHOLD_DIVIDEND".equals(batch.eventType()))
                .filter(batch -> batch.turn() > opening.turn() && batch.turn() <= closing.turn())
                .forEach(batch -> paymentsByTurn.merge(batch.turn(), batch.postings().stream()
                        .filter(posting -> "HOUSEHOLD_COHORT".equals(posting.accountType())
                                && "DIVIDEND_INCOME".equals(posting.accountClass()))
                        .mapToDouble(FinancialPosting::creditCredits).sum(), Double::sum));
        report.append("\n## Household dividend settlements\n\n")
                .append("Cash dividends credited to household cohorts in the saved financial journal.\n\n")
                .append("| Day | Dividend credits paid |\n| ---: | ---: |\n");
        paymentsByTurn.forEach((turn, credits) -> report.append(String.format(Locale.ROOT,
                "| %d | %.2f |%n", turn, credits)));
        if (paymentsByTurn.isEmpty()) report.append("No dividend payment was recorded during this audit window.\n");
    }

    private static void appendRow(StringBuilder report, String category, Map<String, Double> opening,
                                  Map<String, Double> closing) {
        double start = opening.getOrDefault(category, 0.0);
        double end = closing.getOrDefault(category, 0.0);
        report.append(String.format(Locale.ROOT, "| %s | %.2f | %.2f | %+.2f |%n", category, start, end, end - start));
    }

    private static Map<String, Double> balances(GameState state, String bodyId) {
        var balances = new LinkedHashMap<String, Double>();
        String hubId = state.commercialHubs().stream().filter(hub -> bodyId.equals(hub.entityId()))
                .map(CommercialHub::id).findFirst().orElse("");
        balances.put("Household savings", state.householdAccounts().stream()
                .filter(account -> bodyId.equals(account.bodyId())).mapToDouble(HouseholdAccount::savingsCredits).sum());
        balances.put("Local market account", state.marketAccounts().stream()
                .filter(account -> hubId.equals(account.hubId())).mapToDouble(MarketAccount::unsettledSalesCredits).sum());
        var localFacilities = state.industrialFacilities().stream().filter(facility -> bodyId.equals(facility.planetId()))
                .collect(java.util.stream.Collectors.toMap(IndustrialFacility::id, facility -> facility));
        double publicFacilityCash = 0;
        double privateFacilityCash = 0;
        for (IndustryAccount account : state.industryAccounts()) {
            var facility = localFacilities.get(account.facilityId());
            if (facility == null) continue;
            if (IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) publicFacilityCash += account.operatingCashCredits();
            else privateFacilityCash += account.operatingCashCredits();
        }
        balances.put("Public facility operating cash", publicFacilityCash);
        balances.put("Private facility operating cash", privateFacilityCash);
        balances.put("Municipal reserves", state.planetaryBalanceSheets().stream()
                .filter(sheet -> bodyId.equals(sheet.planetId())).mapToDouble(PlanetaryBalanceSheet::uncollectedLocalCredits).sum());
        balances.put("Corporation reserves", state.corporations().stream().mapToDouble(Corporation::liquidCapitalReserves).sum());
        String systemId = state.solarSystems().stream().filter(system -> system.planets().stream()
                        .anyMatch(planet -> bodyId.equals(planet.id())))
                .map(com.spaceconquest.engine.SolarSystem::id).findFirst().orElse("");
        balances.put("Empire treasuries", state.empires().stream().filter(empire -> empire.controlledSystemIds().contains(systemId))
                .mapToDouble(Empire::treasuryCredits).sum());
        balances.put("Business replacement reserves", state.businessLedger().accounts().values().stream()
                .mapToDouble(BusinessAccount::replacementReserveCredits).sum());
        balances.put("Market demand-backed debt", state.marketAccounts().stream()
                .filter(account -> hubId.equals(account.hubId())).mapToDouble(MarketAccount::demandBackedCreditDebtCredits).sum());
        balances.put("Municipal debt", state.planetaryBalanceSheets().stream().filter(sheet -> bodyId.equals(sheet.planetId()))
                .mapToDouble(PlanetaryBalanceSheet::outstandingDebtCredits).sum());
        return new TreeMap<>(balances);
    }
}
