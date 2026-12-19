package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.SupplyPricingPolicy;
import java.util.*;

/** Tick-owned service payment, ordinary tax assessment and after-tax replacement funding, in that order. */
public final class BusinessSettlement {
    public record Result(GameState state, Map<String, Double> collectedByBody,
                         Map<String, Double> systemProceedsByBody) {}
    private BusinessSettlement() {}
    public static Result closeDay(GameState state) {
        if (state.businessLedger().lastClosedTurn() >= state.turn()) return new Result(state, Map.of(), Map.of());
        long closeStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        var service = BusinessServices.settle(state); state = service.state();
        state = PrivateFacilityProfitDistribution.settle(state);
        var owners = new TreeSet<>(state.businessLedger().accounts().keySet());
        var earnings = BusinessEarnings.resultsByOwner(state, owners);
        var tax = new CorporateProfitTaxProcessor().process(state, earnings);
        var financialLedger = state.financialDebtLedger().recordCorporateTaxSettlement(tax.accounts(),
                tax.collectedByBody(), state.turn());
        state = state.toBuilder().corporations(tax.corporations()).corporateTaxAccounts(tax.accounts())
                .financialDebtLedger(financialLedger).build();
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "business_close_service_and_tax", tax.accounts().size(), closeStart);
        long indexStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        var books = new HashMap<>(state.businessLedger().accounts());
        var ownersByFacility = new HashMap<String, String>();
        var accountsByOwner = new HashMap<String, List<IndustryAccount>>();
        var routesByOwner = new HashMap<String, Double>();
        var corporations = new HashSet<String>();
        var facilitiesByOwner = new HashMap<String, List<IndustrialFacility>>();
        for (var corporation : state.corporations()) corporations.add(corporation.id());
        for (var facility : state.industrialFacilities()) {
            if (IndustrialFacility.HIVE_GRID.equals(facility.ownershipType())) continue;
            ownersByFacility.put(facility.id(), facility.ownerEntityId());
            facilitiesByOwner.computeIfAbsent(facility.ownerEntityId(), ignored -> new ArrayList<>()).add(facility);
        }
        for (var account : state.industryAccounts()) {
            String owner = ownersByFacility.get(account.facilityId());
            if (owner != null) accountsByOwner.computeIfAbsent(owner, ignored -> new ArrayList<>()).add(account);
        }
        for (var route : state.tradeRoutes()) routesByOwner.merge(route.ownerEntityId(),
                route.dailyOperatingResultCredits(), Double::sum);
        var paidTaxes = new HashMap<String, Double>();
        for (var account : tax.accounts()) paidTaxes.merge(account.corporationId(), account.paidTaxCredits(), Double::sum);
        var assets = BusinessAssets.ownerValues(state, owners);
        var indebtedOwners = indebtedOwners(state);
        var updatedAccounts = new HashMap<String, IndustryAccount>();
        var ownerCashChanges = new HashMap<String, Double>();
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "business_close_index_and_asset_values", owners.size(), indexStart);
        long ownerSettlementStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        for (String owner : owners) {
            double result = earnings.resultCredits().getOrDefault(owner, 0.0);
            double paidTax = paidTaxes.getOrDefault(owner, 0.0);
            double value = assets.getOrDefault(owner, 0.0);
            double fundingTarget = Math.min(value, books.get(owner).replacementFundingTargetCredits() + value / SupplyPricingPolicy.current().capitalRecoveryDays());
            double target = Math.max(0, fundingTarget - books.get(owner).replacementReserveCredits());
            double reserve = indebtedOwners.contains(owner) ? 0 : Math.min(target, Math.max(0, result - paidTax));
            boolean privateOwner = corporations.contains(owner);
            if (privateOwner) {
                reserve = Math.min(reserve, Math.max(0, EconomicOwnership.cash(state, owner)));
                ownerCashChanges.merge(owner, -reserve, Double::sum);
                financialLedger = financialLedger.recordReplacementReserveFunding(owner,
                        "CORPORATION", owner, "CASH", reserve, state.turn());
            } else {
                double remaining = reserve;
                var contributions = new HashMap<String, Double>();
                for (var account : accountsByOwner.getOrDefault(owner, List.of())) {
                    double contribution = Math.min(remaining, Math.min(Math.max(0, account.operatingCashCredits()),
                            Math.max(0, account.realizedResultCredits())));
                    if (contribution > 0) updatedAccounts.put(account.facilityId(),
                            account.withOperatingCash(account.operatingCashCredits() - contribution));
                    remaining -= contribution;
                    if (contribution > 0) contributions.put(account.facilityId(), contribution);
                }
                double treasuryPart = Math.min(remaining, Math.max(0, EconomicOwnership.cash(state, owner)));
                // Treasury cash funds only the owner's actual profitable carrier activity.
                double shippingProfit = Math.max(0, routesByOwner.getOrDefault(owner, 0.0)
                        - books.get(owner).externalServicesPaidToday());
                treasuryPart = Math.min(treasuryPart, shippingProfit);
                ownerCashChanges.merge(owner, -treasuryPart, Double::sum);
                reserve = reserve - remaining + treasuryPart;
                for (var contribution : contributions.entrySet())
                    financialLedger = financialLedger.recordReplacementReserveFunding(owner, "INDUSTRY_ACCOUNT",
                            contribution.getKey(), "OPERATING_CASH", contribution.getValue(), state.turn());
                financialLedger = financialLedger.recordReplacementReserveFunding(owner, "EMPIRE", owner,
                        "CASH", treasuryPart, state.turn());
            }
            books.put(owner, books.get(owner).close(result, paidTax, service.paidByOwner().getOrDefault(owner, 0.0), reserve,
                    state.shipyardLedger().cumulativeProfit().getOrDefault(owner, 0.0), fundingTarget));
        }
        List<IndustryAccount> updatedIndustryAccounts = updatedAccounts.isEmpty() ? state.industryAccounts()
                : state.industryAccounts().stream().map(account -> updatedAccounts.getOrDefault(account.facilityId(), account)).toList();
        state = BusinessCash.changeAll(state, ownerCashChanges);
        state = PublicOperatingCapital.prepare(state.toBuilder().industryAccounts(updatedIndustryAccounts)
                .financialDebtLedger(financialLedger).businessLedger(new BusinessLedger(books, state.businessLedger().unpaidExpenses(),
                state.businessLedger().serviceClearingCredits(), state.businessLedger().contracts(), state.turn(),
                state.businessLedger().operatingDecisions(), state.businessLedger().constructionTeams(),
                state.businessLedger().serviceDeliveryByBody(),
                state.businessLedger().unpaidPublicProfitTaxByFacility(),
                state.businessLedger().publicProfitTaxOwnerByFacility(),
                state.businessLedger().publicProfitTaxBodyByFacility(),
                state.businessLedger().unpaidExpenseCreditors())).build());
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "business_close_owner_settlement", owners.size(), ownerSettlementStart);
        long distributionStart = com.spaceconquest.engine.market.MarketPerformanceDiagnostics.start();
        var publicProfits = PublicFacilityProfitDistribution.settle(state);
        var collected = new HashMap<>(tax.collectedByBody());
        publicProfits.taxCollectedByBody().forEach((body, amount) -> collected.merge(body, amount, Double::sum));
        var marketProfits = MarketHubProfitDistributionProcessor.settle(publicProfits.state());
        com.spaceconquest.engine.market.MarketPerformanceDiagnostics.finish(
                "business_close_profit_distribution", owners.size(), distributionStart);
        marketProfits.taxCollectedByBody().forEach((body, amount) -> collected.merge(body, amount, Double::sum));
        var systemProceeds = new HashMap<>(publicProfits.systemProceedsByBody());
        marketProfits.systemProceedsByBody().forEach((body, amount) -> systemProceeds.merge(body, amount, Double::sum));
        GameState settled = marketProfits.state();
        return new Result(settled, Map.copyOf(collected), Map.copyOf(systemProceeds));
    }

    private static Set<String> indebtedOwners(GameState state) {
        var owners = new HashSet<String>();
        for (String bill : state.businessLedger().unpaidExpenses().keySet()) {
            int delimiter = bill.indexOf(':');
            if (delimiter <= 0) continue;
            try {
                int length = Integer.parseInt(bill.substring(0, delimiter));
                int end = delimiter + 1 + length;
                if (length > 0 && end < bill.length() && bill.charAt(end) == ':')
                    owners.add(bill.substring(delimiter + 1, end));
            } catch (NumberFormatException ignored) {
                // Invalid legacy keys do not identify a current owner's service invoice.
            }
        }
        return owners;
    }
}
