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
                             Map<String, ServiceDeliveryRecord> serviceDeliveryByBody,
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
        serviceDeliveryByBody = serviceDeliveryByBody == null ? Map.of() : Map.copyOf(serviceDeliveryByBody);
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
        serviceDeliveryByBody.forEach((bodyId, deliveryRecord) -> {
            if (deliveryRecord == null || !bodyId.equals(deliveryRecord.bodyId()))
                throw new IllegalArgumentException("Service delivery key does not match its body");
        });
    }

    public BusinessLedger(Map<String, BusinessAccount> accounts, Map<String, Double> unpaidExpenses,
                          double serviceClearingCredits, List<SupplyContract> contracts, long lastClosedTurn,
                          Map<String, BusinessOperatingPlan.Decision> operatingDecisions,
                          Map<String, ConstructionTeam> constructionTeams,
                          Map<String, ServiceDeliveryRecord> serviceDeliveryByBody,
                          Map<String, Double> unpaidPublicProfitTaxByFacility) {
        this(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceDeliveryByBody,
                unpaidPublicProfitTaxByFacility, Map.of(), Map.of(), Map.of());
    }

    public BusinessLedger(Map<String, BusinessAccount> accounts, Map<String, Double> unpaidExpenses,
                          double serviceClearingCredits, List<SupplyContract> contracts, long lastClosedTurn,
                          Map<String, BusinessOperatingPlan.Decision> operatingDecisions,
                          Map<String, ConstructionTeam> constructionTeams,
                          Map<String, ServiceDeliveryRecord> serviceDeliveryByBody,
                          Map<String, Double> unpaidPublicProfitTaxByFacility,
                          Map<String, String> publicProfitTaxOwnerByFacility,
                          Map<String, String> publicProfitTaxBodyByFacility) {
        this(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceDeliveryByBody,
                unpaidPublicProfitTaxByFacility, publicProfitTaxOwnerByFacility,
                publicProfitTaxBodyByFacility, Map.of());
    }

    public BusinessLedger(Map<String, BusinessAccount> accounts, Map<String, Double> unpaidExpenses,
                          double serviceClearingCredits, List<SupplyContract> contracts, long lastClosedTurn,
                          Map<String, BusinessOperatingPlan.Decision> operatingDecisions,
                          Map<String, ConstructionTeam> constructionTeams,
                          Map<String, ServiceDeliveryRecord> serviceDeliveryByBody) {
        this(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceDeliveryByBody, Map.of(), Map.of(), Map.of(), Map.of());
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
    public ServiceDeliveryRecord serviceDeliveryRecord(String bodyId) {
        return serviceDeliveryByBody.getOrDefault(bodyId, ServiceDeliveryRecord.empty(bodyId));
    }
    public double serviceCoverageRatio(String bodyId) {
        return serviceCoverageRatio(bodyId, null);
    }
    public double serviceCoverageRatio(String bodyId, String applicationId) {
        ServiceDeliveryRecord delivery = serviceDeliveryByBody.get(bodyId);
        if (delivery == null || delivery.lastSettledTurn() < 0)
            return ServiceSectorPolicy.load().unobservedServiceCoverage();
        return ServiceCategoryPolicy.load().weightedFactoryCoverage(delivery, applicationId);
    }

    public BusinessLedger withContracts(List<SupplyContract> value) {
        return copy(accounts, unpaidExpenses, serviceClearingCredits, value, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceDeliveryByBody, unpaidPublicProfitTaxByFacility,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, unpaidExpenseCreditors);
    }

    public BusinessLedger withAccount(String owner, BusinessAccount account) {
        var updated = new HashMap<>(accounts);
        updated.put(owner, account);
        return copy(updated, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceDeliveryByBody, unpaidPublicProfitTaxByFacility,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, unpaidExpenseCreditors);
    }

    public BusinessLedger withDecisions(Map<String, BusinessOperatingPlan.Decision> value) {
        return copy(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                value, constructionTeams, serviceDeliveryByBody, unpaidPublicProfitTaxByFacility,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, unpaidExpenseCreditors);
    }

    public BusinessLedger withConstructionTeams(Map<String, ConstructionTeam> value) {
        return copy(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, value, serviceDeliveryByBody, unpaidPublicProfitTaxByFacility,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, unpaidExpenseCreditors);
    }

    public BusinessLedger withServiceDeliveryRecord(String bodyId, ServiceDeliveryRecord delivery) {
        if (bodyId == null || bodyId.isBlank() || delivery == null || !bodyId.equals(delivery.bodyId()))
            throw new IllegalArgumentException("Service delivery must match its body");
        var updated = new HashMap<>(serviceDeliveryByBody);
        updated.put(bodyId, delivery);
        return copy(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, updated, unpaidPublicProfitTaxByFacility,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, unpaidExpenseCreditors);
    }

    public BusinessLedger withUnpaidPublicProfitTaxByFacility(Map<String, Double> value) {
        return copy(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceDeliveryByBody, value,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, unpaidExpenseCreditors);
    }

    public BusinessLedger withPublicProfitTaxState(Map<String, Double> amounts,
            Map<String, String> owners, Map<String, String> bodies) {
        return copy(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceDeliveryByBody, amounts, owners, bodies,
                unpaidExpenseCreditors);
    }

    public BusinessLedger withUnpaidExpenseCreditors(Map<String, BusinessCreditor> value) {
        return copy(accounts, unpaidExpenses, serviceClearingCredits, contracts, lastClosedTurn,
                operatingDecisions, constructionTeams, serviceDeliveryByBody, unpaidPublicProfitTaxByFacility,
                publicProfitTaxOwnerByFacility, publicProfitTaxBodyByFacility, value);
    }

    public double escrowCredits() { return contracts.stream().mapToDouble(SupplyContract::escrowCredits).sum(); }

    private BusinessLedger copy(Map<String, BusinessAccount> nextAccounts,
                                 Map<String, Double> nextUnpaidExpenses, double nextServiceClearingCredits,
                                 List<SupplyContract> nextContracts, long nextLastClosedTurn,
                                 Map<String, BusinessOperatingPlan.Decision> nextOperatingDecisions,
                                 Map<String, ConstructionTeam> nextConstructionTeams,
                                 Map<String, ServiceDeliveryRecord> nextServiceSectors,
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
