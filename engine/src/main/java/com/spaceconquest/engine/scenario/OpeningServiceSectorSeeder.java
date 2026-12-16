package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.economy.BusinessLedger;
import com.spaceconquest.engine.economy.ServiceCategoryPolicy;
import com.spaceconquest.engine.economy.ServiceSectorAccount;
import com.spaceconquest.engine.economy.ServiceSectorPolicy;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.IndustrialFacility;

import java.util.HashMap;
import java.util.Map;

/** Funds the agreed opening service coverage from existing public cash rather than leaving it unfunded. */
public final class OpeningServiceSectorSeeder {
    public GameState seed(GameState state) {
        var categories = ServiceCategoryPolicy.load();
        var servicePolicy = ServiceSectorPolicy.load();
        double coverage = servicePolicy.unobservedServiceCoverage();
        Map<String, Map<String, Double>> demand = residentDemand(state, categories);
        addFacilityDemand(state, categories, demand);
        var empires = new java.util.ArrayList<>(state.empires());
        BusinessLedger ledger = state.businessLedger();
        var accounts = new HashMap<String, ServiceSectorAccount>(ledger.serviceSectorsByBody());
        var finance = state.financialDebtLedger();
        for (var entry : demand.entrySet()) {
            String bodyId = entry.getKey();
            double capital = openingCapital(categories, entry.getValue(), coverage,
                    servicePolicy.operatingCashReserveDays());
            if (capital <= 0) continue;
            String empireId = state.householdAccounts().stream().filter(account -> bodyId.equals(account.bodyId()))
                    .map(account -> account.empireId()).findFirst().orElse(null);
            int ownerIndex = indexOfEmpire(empires, empireId);
            if (ownerIndex < 0) continue;
            Empire owner = empires.get(ownerIndex);
            double empireFunding = Math.min(capital, Math.max(0, owner.treasuryCredits()));
            double endowmentFunding = capital - empireFunding;
            if (capital <= 0) continue;
            if (empireFunding > 0)
                empires.set(ownerIndex, withTreasury(owner, owner.treasuryCredits() - empireFunding));
            ServiceSectorAccount account = accounts.getOrDefault(bodyId, ServiceSectorAccount.empty(bodyId))
                    .withOpeningCapital(capital);
            accounts.put(bodyId, account);
            ledger = ledger.withServiceSectorAccount(bodyId, account);
            if (empireFunding > 0) finance = finance.recordCashTransfer("EMPIRE", owner.id(), "CASH",
                    "SERVICE_SECTOR", bodyId, "CASH", empireFunding, state.turn(),
                    "OPENING_SERVICE_WORKING_CAPITAL", bodyId);
            if (endowmentFunding > 0) finance = finance.recordCashTransfer("SCENARIO_ENDOWMENT", bodyId,
                    "OPENING_CAPITAL", "SERVICE_SECTOR", bodyId, "CASH", endowmentFunding,
                    state.turn(), "OPENING_SERVICE_WORKING_CAPITAL", bodyId);
        }
        return state.toBuilder().empires(empires).businessLedger(ledger).financialDebtLedger(finance).build();
    }

    private Map<String, Map<String, Double>> residentDemand(GameState state, ServiceCategoryPolicy categories) {
        var demand = new HashMap<String, Map<String, Double>>();
        for (var account : state.householdAccounts()) {
            var byCategory = demand.computeIfAbsent(account.bodyId(), ignored -> new HashMap<>());
            categories.residentDemand(account.headcount(), account.incomeStratum())
                    .forEach((category, units) -> byCategory.merge(category, units, Double::sum));
        }
        return demand;
    }

    private void addFacilityDemand(GameState state, ServiceCategoryPolicy categories,
                                   Map<String, Map<String, Double>> demand) {
        Map<String, IndustryAccount> accounts = new HashMap<>();
        state.industryAccounts().forEach(account -> accounts.put(account.facilityId(), account));
        for (IndustrialFacility facility : state.industrialFacilities()) {
            if (facility.tier() <= 0) continue;
            long workers = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id())).paidWorkers();
            var byCategory = demand.computeIfAbsent(facility.planetId(), ignored -> new HashMap<>());
            categories.factoryDemand(workers, facility.applicationId())
                    .forEach((category, units) -> byCategory.merge(category, units, Double::sum));
        }
    }

    private double openingCapital(ServiceCategoryPolicy categories, Map<String, Double> demand,
                                  double coverage, double reserveDays) {
        double fullDailyCost = 0;
        for (var entry : categories.categories().entrySet()) {
            var definition = entry.getValue();
            double units = demand.getOrDefault(entry.getKey(), 0.0);
            long workers = (long) Math.ceil(units / definition.unitsPerWorkerDay());
            fullDailyCost += workers * definition.referenceDailyWageCredits()
                    + units * definition.dailyUnitCostCredits() * definition.consumerGoodsOperatingCostShare();
        }
        return fullDailyCost * coverage * reserveDays;
    }

    private int indexOfEmpire(java.util.List<Empire> empires, String id) {
        for (int index = 0; index < empires.size(); index++)
            if (empires.get(index).id().equals(id)) return index;
        return -1;
    }

    private Empire withTreasury(Empire empire, double treasury) {
        return new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(), treasury,
                empire.corporateTaxRate(), empire.controlledSystemIds(), empire.ministries(),
                empire.systemGovernorAssignments(), empire.unlockedTechIds(), empire.activeShipDesignIds(),
                empire.corporateInterestExpenseDeductibility());
    }
}
