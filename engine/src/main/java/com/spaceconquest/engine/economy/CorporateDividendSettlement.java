package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Pays the annual household share of realized corporate earnings after the profit-tax close. */
public final class CorporateDividendSettlement {
    public record Result(List<Corporation> corporations, FinancialDebtLedger financialDebtLedger,
                         Map<String, Double> dailyIncomePerResidentByBodyRaceStratum) {}

    private CorporateDividendSettlement() {}

    public static Result settle(GameState state) {
        var policy = HouseholdDividendPolicy.current();
        if (!policy.paymentDue(state.turn()))
            return new Result(state.corporations(), state.financialDebtLedger(), Map.of());
        var accountsByFacility = new HashMap<String, IndustryAccount>();
        state.industryAccounts().forEach(account -> accountsByFacility.put(account.facilityId(), account));
        var taxesByCorporation = new HashMap<String, CorporateTaxAccount>();
        state.corporateTaxAccounts().forEach(account -> taxesByCorporation.put(account.corporationId(), account));
        var corporations = new ArrayList<Corporation>(state.corporations().size());
        var incomeByStratum = new TreeMap<String, Double>();
        var residentsByStratum = new HashMap<String, Long>();
        state.householdAccounts().stream().filter(account -> account.headcount() > 0).forEach(account ->
                residentsByStratum.merge(householdStratumKey(account.bodyId(), account.raceId(),
                        account.incomeStratum()), account.headcount(), Long::sum));
        FinancialDebtLedger ledger = state.financialDebtLedger();

        for (Corporation corporation : state.corporations()) {
            List<HouseholdAccount> owners = eligibleHouseholds(state, corporation);
            double amount = dividendAmount(state, corporation, accountsByFacility,
                    taxesByCorporation.get(corporation.id()), policy);
            Map<String, Double> allocation = allocate(corporation, owners, amount, policy);
            double paid = allocation.values().stream().mapToDouble(Double::doubleValue).sum();
            Corporation updated = withCash(corporation, corporation.liquidCapitalReserves() - paid);
            corporations.add(updated);
            for (HouseholdAccount owner : owners) {
                double payment = allocation.getOrDefault(owner.key(), 0.0);
                if (payment <= 0) continue;
                String key = householdStratumKey(owner.bodyId(), owner.raceId(), owner.incomeStratum());
                incomeByStratum.merge(key, payment, Double::sum);
                ledger = ledger.recordHouseholdDividendPayment(corporation.id(), owner.key(), payment, state.turn());
            }
        }
        var incomePerResident = new TreeMap<String, Double>();
        incomeByStratum.forEach((key, amount) -> incomePerResident.put(key,
                amount / Math.max(1, residentsByStratum.getOrDefault(key, 0L))));
        return new Result(List.copyOf(corporations), ledger, Map.copyOf(incomePerResident));
    }

    public static String householdStratumKey(String bodyId, String raceId, String stratum) {
        return bodyId + "/" + raceId + "/" + stratum;
    }

    private static double dividendAmount(GameState state, Corporation corporation,
            Map<String, IndustryAccount> accountsByFacility, CorporateTaxAccount taxAccount,
            HouseholdDividendPolicy policy) {
        if (taxAccount == null || policy.householdProfitShareFraction() <= 0) return 0;
        double dailyOperatingCosts = 0;
        for (IndustrialFacility facility : state.industrialFacilities()) {
            if (!corporation.id().equals(facility.ownerEntityId())
                    || !IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())) continue;
            IndustryAccount account = accountsByFacility.get(facility.id());
            if (account == null) continue;
            dailyOperatingCosts += account.inputCostsCredits() + account.wageCostsCredits()
                    + account.tariffCredits() + account.powerCostsCredits() + account.maintenanceCostsCredits();
        }
        double afterTaxProfit = Math.max(0.0,
                taxAccount.taxableProfitCredits() - taxAccount.assessedTaxCredits());
        double taxReserve = taxAccount.unpaidTaxCredits();
        double interestReserve = state.financialDebtLedger().instruments().stream()
                .filter(debt -> "CORPORATION".equals(debt.borrowerType())
                        && corporation.id().equals(debt.borrowerId()))
                .mapToDouble(DebtInstrument::accruedInterestCredits).sum();
        double workingCapital = dailyOperatingCosts * policy.minimumOperatingReserveDays();
        double availableCash = Math.max(0.0, corporation.liquidCapitalReserves()
                - workingCapital - taxReserve - interestReserve);
        return Math.min(afterTaxProfit * policy.householdProfitShareFraction(), availableCash);
    }

    private static List<HouseholdAccount> eligibleHouseholds(GameState state, Corporation corporation) {
        return state.householdAccounts().stream().filter(account -> account.headcount() > 0)
                .filter(account -> corporation.isIndependentNation()
                        ? corporation.controlledSystemIds().contains(account.systemId())
                        : corporation.empireId().equals(account.empireId()))
                .toList();
    }

    private static Map<String, Double> allocate(Corporation corporation, List<HouseholdAccount> owners,
            double amount, HouseholdDividendPolicy policy) {
        if (amount <= 0 || owners.isEmpty()) return Map.of();
        var representedResidents = new HashMap<String, Long>();
        for (HouseholdAccount owner : owners)
            representedResidents.merge(owner.incomeStratum(), owner.headcount(), Long::sum);
        double representedWeight = representedResidents.keySet().stream()
                .mapToDouble(policy::ownershipWeight).sum();
        if (representedWeight <= 0) return Map.of();
        var allocation = new HashMap<String, Double>();
        for (HouseholdAccount owner : owners) {
            long stratumResidents = representedResidents.getOrDefault(owner.incomeStratum(), 0L);
            double stratumWeight = policy.ownershipWeight(owner.incomeStratum());
            if (stratumResidents <= 0 || stratumWeight <= 0) continue;
            double stratumAmount = amount * stratumWeight / representedWeight;
            allocation.put(owner.key(), stratumAmount * owner.headcount() / stratumResidents);
        }
        return Map.copyOf(allocation);
    }

    private static Corporation withCash(Corporation corporation, double cash) {
        return new Corporation(corporation.id(), corporation.name(), corporation.empireId(),
                corporation.headquartersEntityId(), corporation.marketOrientation(), Math.max(0.0, cash),
                corporation.ownedFacilityIds(), corporation.ownedShipIds(), corporation.claimedVeinIds(),
                corporation.controlledSystemIds());
    }
}
