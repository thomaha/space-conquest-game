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
        var service = BusinessServices.settle(state); state = service.state();
        state = PrivateFacilityProfitDistribution.settle(state);
        var earnings = new HashMap<String, Double>();
        for (String owner : state.businessLedger().accounts().keySet()) earnings.put(owner, BusinessEarnings.result(state, owner));
        var tax = new CorporateProfitTaxProcessor().process(state);
        var financialLedger = state.financialDebtLedger().recordCorporateTaxSettlement(tax.accounts(),
                tax.collectedByBody(), state.turn());
        state = state.toBuilder().corporations(tax.corporations()).corporateTaxAccounts(tax.accounts())
                .financialDebtLedger(financialLedger).build();
        var books = new HashMap<>(state.businessLedger().accounts());
        for (String owner : new TreeSet<>(books.keySet())) {
            var current = state;
            var facilities = state.industrialFacilities().stream().filter(f -> f.ownerEntityId().equals(owner)
                    && !IndustrialFacility.HIVE_GRID.equals(f.ownershipType())).toList();
            var ids = facilities.stream().map(IndustrialFacility::id).collect(java.util.stream.Collectors.toSet());
            double result = earnings.getOrDefault(owner, 0.0);
            double paidTax = tax.accounts().stream().filter(a -> a.corporationId().equals(owner)).mapToDouble(CorporateTaxAccount::paidTaxCredits).sum();
            double value = BusinessAssets.ownerValue(state, owner);
            double fundingTarget = Math.min(value, books.get(owner).replacementFundingTargetCredits() + value / SupplyPricingPolicy.current().capitalRecoveryDays());
            double target = Math.max(0, fundingTarget - books.get(owner).replacementReserveCredits());
            boolean indebted = current.businessLedger().unpaidExpenses().keySet().stream().anyMatch(key -> key.startsWith(BusinessServices.ownerPrefix(owner)));
            double reserve = indebted ? 0 : Math.min(target, Math.max(0, result - paidTax));
            boolean privateOwner = state.corporations().stream().anyMatch(c -> c.id().equals(owner));
            if (privateOwner) {
                reserve = Math.min(reserve, Math.max(0, EconomicOwnership.cash(state, owner)));
                state = BusinessCash.change(state, owner, -reserve);
                var ledger = state.financialDebtLedger().recordReplacementReserveFunding(owner,
                        "CORPORATION", owner, "CASH", reserve, state.turn());
                state = state.toBuilder().financialDebtLedger(ledger).build();
            } else {
                double remaining = reserve;
                var accounts = new ArrayList<IndustryAccount>();
                var contributions = new HashMap<String, Double>();
                for (var account : state.industryAccounts()) {
                    double contribution = ids.contains(account.facilityId()) ? Math.min(remaining,
                            Math.min(Math.max(0, account.operatingCashCredits()), Math.max(0, account.realizedResultCredits()))) : 0;
                    accounts.add(account.withOperatingCash(account.operatingCashCredits() - contribution)); remaining -= contribution;
                    if (contribution > 0) contributions.put(account.facilityId(), contribution);
                }
                double treasuryPart = Math.min(remaining, Math.max(0, EconomicOwnership.cash(state, owner)));
                // Treasury cash funds only the owner's actual profitable carrier activity.
                double shippingProfit = Math.max(0, state.tradeRoutes().stream().filter(r -> r.ownerEntityId().equals(owner))
                        .mapToDouble(r -> r.dailyOperatingResultCredits()).sum() - books.get(owner).externalServicesPaidToday());
                treasuryPart = Math.min(treasuryPart, shippingProfit);
                state = BusinessCash.change(state.toBuilder().industryAccounts(accounts).build(), owner, -treasuryPart);
                reserve = reserve - remaining + treasuryPart;
                var ledger = state.financialDebtLedger();
                for (var contribution : contributions.entrySet())
                    ledger = ledger.recordReplacementReserveFunding(owner, "INDUSTRY_ACCOUNT",
                            contribution.getKey(), "OPERATING_CASH", contribution.getValue(), state.turn());
                ledger = ledger.recordReplacementReserveFunding(owner, "EMPIRE", owner,
                        "CASH", treasuryPart, state.turn());
                state = state.toBuilder().financialDebtLedger(ledger).build();
            }
            books.put(owner, books.get(owner).close(result, paidTax, service.paidByOwner().getOrDefault(owner, 0.0), reserve,
                    state.shipyardLedger().cumulativeProfit().getOrDefault(owner, 0.0), fundingTarget));
        }
        state = PublicOperatingCapital.prepare(state.toBuilder().businessLedger(new BusinessLedger(books, state.businessLedger().unpaidExpenses(),
                state.businessLedger().serviceClearingCredits(), state.businessLedger().contracts(), state.turn(),
                state.businessLedger().operatingDecisions(), state.businessLedger().constructionTeams(),
                state.businessLedger().serviceSectorsByBody(),
                state.businessLedger().unpaidPublicProfitTaxByFacility(),
                state.businessLedger().publicProfitTaxOwnerByFacility(),
                state.businessLedger().publicProfitTaxBodyByFacility(),
                state.businessLedger().unpaidExpenseCreditors())).build());
        var publicProfits = PublicFacilityProfitDistribution.settle(state);
        var collected = new HashMap<>(tax.collectedByBody());
        publicProfits.taxCollectedByBody().forEach((body, amount) -> collected.merge(body, amount, Double::sum));
        var marketProfits = MarketHubProfitDistributionProcessor.settle(publicProfits.state());
        marketProfits.taxCollectedByBody().forEach((body, amount) -> collected.merge(body, amount, Double::sum));
        var systemProceeds = new HashMap<>(publicProfits.systemProceedsByBody());
        marketProfits.systemProceedsByBody().forEach((body, amount) -> systemProceeds.merge(body, amount, Double::sum));
        GameState settled = releaseUnusedTransportReserves(marketProfits.state());
        return new Result(settled, Map.copyOf(collected), Map.copyOf(systemProceeds));
    }

    private static GameState releaseUnusedTransportReserves(GameState state) {
        var business = state.businessLedger();
        for (var account : business.serviceSectorsByBody().values())
            business = business.withServiceSectorAccount(account.bodyId(), account.releaseUnusedTransportReserve());
        return business == state.businessLedger() ? state : state.toBuilder().businessLedger(business).build();
    }
}
