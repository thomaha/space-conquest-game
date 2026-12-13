package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.industry.ConstructionTeam;
import com.spaceconquest.engine.market.SupplyContract;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Immutable cash accounts, service bills and procurement retained in snapshots and saves. */
public record BusinessLedger(Map<String, BusinessAccount> accounts, Map<String, Double> unpaidExpenses,
                             double serviceClearingCredits, List<SupplyContract> contracts, long lastClosedTurn,
                             Map<String, BusinessOperatingPlan.Decision> operatingDecisions,
                             Map<String, ConstructionTeam> constructionTeams,
                             Map<String, ServiceSectorAccount> serviceSectorsByBody,
                             Map<String, Double> unpaidPublicProfitTaxByFacility,
                             Map<String, String> publicProfitTaxOwnerByFacility,
                             Map<String, String> publicProfitTaxBodyByFacility,
                             Map<String, BusinessCreditor> unpaidExpenseCreditors) {
    public BusinessLedger {
        accounts = accounts == null ? Map.of() : Map.copyOf(accounts);
        unpaidExpenses = unpaidExpenses == null ? Map.of() : Map.copyOf(unpaidExpenses);
        contracts = contracts == null ? List.of() : List.copyOf(contracts);
        operatingDecisions = operatingDecisions == null ? Map.of() : Map.copyOf(operatingDecisions);
        constructionTeams = constructionTeams == null ? Map.of() : Map.copyOf(constructionTeams);
        serviceSectorsByBody = serviceSectorsByBody == null ? Map.of() : Map.copyOf(serviceSectorsByBody);
        unpaidPublicProfitTaxByFacility = unpaidPublicProfitTaxByFacility == null
                ? Map.of() : Map.copyOf(unpaidPublicProfitTaxByFacility);
        publicProfitTaxOwnerByFacility = publicProfitTaxOwnerByFacility == null
                ? Map.of() : Map.copyOf(publicProfitTaxOwnerByFacility);
        publicProfitTaxBodyByFacility = publicProfitTaxBodyByFacility == null
                ? Map.of() : Map.copyOf(publicProfitTaxBodyByFacility);
        unpaidExpenseCreditors = unpaidExpenseCreditors == null ? Map.of() : Map.copyOf(unpaidExpenseCreditors);
        if (!Double.isFinite(serviceClearingCredits) || serviceClearingCredits < 0 || lastClosedTurn < -1)
            throw new IllegalArgumentException("Invalid service clearing balance");
        unpaidExpenses.values().forEach(value -> {
            if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid unpaid service bill");
        });
        unpaidPublicProfitTaxByFacility.values().forEach(value -> {
            if (!Double.isFinite(value) || value < 0)
                throw new IllegalArgumentException("Invalid unpaid public profit tax");
        });
        if (contracts.stream().map(SupplyContract::id).distinct().count() != contracts.size())
            throw new IllegalArgumentException("Duplicate supply contract");
        serviceSectorsByBody.forEach((bodyId, account) -> {
            if (account == null || !bodyId.equals(account.bodyId()))
                throw new IllegalArgumentException("Service account key does not match its body");
        });
    }

    public BusinessLedger(Map<String, BusinessAccount> accounts, Map<String, Double> unpaidExpenses,
                          double serviceClearingCredits, List<SupplyContract> contracts, long lastClosedTurn,
                          Map<String, BusinessOperatingPlan.Decision> operatingDecisions,
                          Map<String, ConstructionTeam> constructionTeams,
                          Map<String, ServiceSectorAccount> serviceSectorsByBody,
                          Map<String, Double> unpaidPublicProfitTaxByFacility) {
        this(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceSectorsByBody,
                unpaidPublicProfitTaxByFacility, Map.of(), Map.of(), Map.of());
    }

    public BusinessLedger(Map<String, BusinessAccount> accounts, Map<String, Double> unpaidExpenses,
                          double serviceClearingCredits, List<SupplyContract> contracts, long lastClosedTurn,
                          Map<String, BusinessOperatingPlan.Decision> operatingDecisions,
                          Map<String, ConstructionTeam> constructionTeams,
                          Map<String, ServiceSectorAccount> serviceSectorsByBody,
                          Map<String, Double> unpaidPublicProfitTaxByFacility,
                          Map<String, String> publicProfitTaxOwnerByFacility,
                          Map<String, String> publicProfitTaxBodyByFacility) {
        this(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceSectorsByBody,
                unpaidPublicProfitTaxByFacility, publicProfitTaxOwnerByFacility,
                publicProfitTaxBodyByFacility, Map.of());
    }

    public BusinessLedger(Map<String, BusinessAccount> accounts, Map<String, Double> unpaidExpenses,
                          double serviceClearingCredits, List<SupplyContract> contracts, long lastClosedTurn,
                          Map<String, BusinessOperatingPlan.Decision> operatingDecisions,
                          Map<String, ConstructionTeam> constructionTeams,
                          Map<String, ServiceSectorAccount> serviceSectorsByBody) {
        this(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceSectorsByBody, Map.of(), Map.of(), Map.of(), Map.of());
    }

    public BusinessLedger(Map<String, BusinessAccount> accounts, Map<String, Double> unpaidExpenses,
                          double serviceClearingCredits, List<SupplyContract> contracts, long lastClosedTurn,
                          Map<String, BusinessOperatingPlan.Decision> operatingDecisions,
                          Map<String, ConstructionTeam> constructionTeams) {
        this(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, Map.of());
    }

    public BusinessLedger(Map<String, BusinessAccount> accounts, Map<String, Double> unpaidExpenses,
                          double serviceClearingCredits, List<SupplyContract> contracts, long lastClosedTurn,
                          Map<String, BusinessOperatingPlan.Decision> operatingDecisions) {
        this(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, Map.of(), Map.of());
    }

    public BusinessLedger(Map<String, BusinessAccount> accounts, Map<String, Double> unpaidExpenses,
                          double serviceClearingCredits, List<SupplyContract> contracts, long lastClosedTurn) {
        this(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                Map.of(), Map.of(), Map.of());
    }

    public static BusinessLedger empty() { return new BusinessLedger(Map.of(), Map.of(), 0, List.of(), -1); }
    public BusinessAccount account(String owner) { return accounts.getOrDefault(owner, BusinessAccount.empty()); }
    public ServiceSectorAccount serviceSectorAccount(String bodyId) {
        return serviceSectorsByBody.getOrDefault(bodyId, ServiceSectorAccount.empty(bodyId));
    }
    public double serviceCoverageRatio(String bodyId) {
        return serviceCoverageRatio(bodyId, null);
    }
    public double serviceCoverageRatio(String bodyId, String applicationId) {
        ServiceSectorAccount account = serviceSectorsByBody.get(bodyId);
        if (account == null || account.lastSettledTurn() < 0)
            return ServiceSectorPolicy.load().unobservedServiceCoverage();
        return ServiceCategoryPolicy.load().weightedFactoryCoverage(account, applicationId);
    }

    public BusinessLedger withContracts(List<SupplyContract> value) {
        return copy(accounts, unpaidExpenses, serviceClearingCredits, value, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceSectorsByBody, unpaidPublicProfitTaxByFacility,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, unpaidExpenseCreditors);
    }

    public BusinessLedger withAccount(String owner, BusinessAccount account) {
        var updated = new HashMap<>(accounts);
        updated.put(owner, account);
        return copy(updated, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceSectorsByBody, unpaidPublicProfitTaxByFacility,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, unpaidExpenseCreditors);
    }

    public BusinessLedger withDecisions(Map<String, BusinessOperatingPlan.Decision> value) {
        return copy(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                value, constructionTeams, serviceSectorsByBody, unpaidPublicProfitTaxByFacility,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, unpaidExpenseCreditors);
    }

    public BusinessLedger withConstructionTeams(Map<String, ConstructionTeam> value) {
        return copy(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, value, serviceSectorsByBody, unpaidPublicProfitTaxByFacility,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, unpaidExpenseCreditors);
    }

    public BusinessLedger withServiceSectorAccount(String bodyId, ServiceSectorAccount account) {
        if (bodyId == null || bodyId.isBlank() || account == null || !bodyId.equals(account.bodyId()))
            throw new IllegalArgumentException("Service account must match its body");
        var updated = new HashMap<>(serviceSectorsByBody);
        updated.put(bodyId, account);
        return copy(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, updated, unpaidPublicProfitTaxByFacility,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, unpaidExpenseCreditors);
    }

    public BusinessLedger withUnpaidPublicProfitTaxByFacility(Map<String, Double> value) {
        return copy(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceSectorsByBody, value,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, unpaidExpenseCreditors);
    }

    public BusinessLedger withPublicProfitTaxState(Map<String, Double> amounts,
            Map<String, String> owners, Map<String, String> bodies) {
        return copy(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceSectorsByBody, amounts, owners, bodies,
                unpaidExpenseCreditors);
    }

    public BusinessLedger withUnpaidExpenseCreditors(Map<String, BusinessCreditor> value) {
        return copy(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceSectorsByBody, unpaidPublicProfitTaxByFacility,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, value);
    }

    public double escrowCredits() { return contracts.stream().mapToDouble(SupplyContract::escrowCredits).sum(); }

    private BusinessLedger copy(Map<String, BusinessAccount> nextAccounts,
                                 Map<String, Double> nextUnpaidExpenses, double nextServiceClearingCredits,
                                 List<SupplyContract> nextContracts, long nextLastClosedTurn,
                                 Map<String, BusinessOperatingPlan.Decision> nextOperatingDecisions,
                                 Map<String, ConstructionTeam> nextConstructionTeams,
                                 Map<String, ServiceSectorAccount> nextServiceSectors,
                                 Map<String, Double> nextUnpaidPublicProfitTax,
                                 Map<String, String> nextPublicProfitTaxOwners,
                                 Map<String, String> nextPublicProfitTaxBodies,
                                 Map<String, BusinessCreditor> nextUnpaidExpenseCreditors) {
        return new BusinessLedger(nextAccounts, nextUnpaidExpenses, nextServiceClearingCredits,
                nextContracts, nextLastClosedTurn, nextOperatingDecisions,
                nextConstructionTeams, nextServiceSectors, nextUnpaidPublicProfitTax,
                nextPublicProfitTaxOwners, nextPublicProfitTaxBodies, nextUnpaidExpenseCreditors);
    }
}
