package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.OperatingReservePolicy;

import java.util.ArrayList;
import java.util.HashMap;

/** Remits realized private-factory profit above working capital to its corporate owner. */
public final class PrivateFacilityProfitDistribution {
    private PrivateFacilityProfitDistribution() {}

    public static GameState settle(GameState state) {
        var corporations = new HashMap<String, Corporation>();
        state.corporations().forEach(corporation -> corporations.put(corporation.id(), corporation));
        var facilities = new HashMap<String, IndustrialFacility>();
        state.industrialFacilities().forEach(facility -> facilities.put(facility.id(), facility));
        var accounts = new ArrayList<IndustryAccount>();
        var ledger = state.financialDebtLedger();
        var remittanceTransfers = new ArrayList<FinancialDebtLedger.CashTransfer>();
        for (IndustryAccount account : state.industryAccounts()) {
            IndustrialFacility facility = facilities.get(account.facilityId());
            Corporation owner = facility == null ? null : corporations.get(facility.ownerEntityId());
            if (!eligible(facility, owner, account)) {
                accounts.add(account);
                continue;
            }
            double reserve = operatingReserve(facility, account);
            double remittance = Math.min(account.realizedResultCredits(),
                    Math.max(0.0, account.operatingCashCredits() - reserve));
            if (remittance <= 0.0) {
                accounts.add(account);
                continue;
            }
            accounts.add(account.withOperatingCash(account.operatingCashCredits() - remittance));
            corporations.put(owner.id(), withCash(owner, owner.liquidCapitalReserves() + remittance));
            remittanceTransfers.add(new FinancialDebtLedger.CashTransfer("INDUSTRY_ACCOUNT", facility.id(),
                    "OPERATING_CASH", "CORPORATION", owner.id(), "CASH", remittance, state.turn(),
                    "PRIVATE_FACILITY_PROFIT_REMITTANCE", facility.id() + ":" + state.turn()));
        }
        ledger = ledger.recordCashTransfers(remittanceTransfers);
        return state.toBuilder().industryAccounts(accounts)
                .corporations(state.corporations().stream()
                        .map(corporation -> corporations.get(corporation.id())).toList())
                .financialDebtLedger(ledger).build();
    }

    private static boolean eligible(IndustrialFacility facility, Corporation owner, IndustryAccount account) {
        return facility != null && owner != null
                && IndustrialFacility.PRIVATE_CORPORATE.equals(facility.ownershipType())
                && account.realizedResultCredits() > 0.0;
    }

    private static double operatingReserve(IndustrialFacility facility, IndustryAccount account) {
        OperatingReservePolicy policy = OperatingReservePolicy.forFacilityApplication(facility.applicationId());
        double dailyCost = account.inputCostsCredits() + account.wageCostsCredits()
                + account.tariffCredits() + account.powerCostsCredits() + account.maintenanceCostsCredits();
        if (!Double.isFinite(dailyCost) || dailyCost <= 0.0) return account.operatingCashCredits();
        double dataCap = policy.maximumCashCredits() * OperatingReservePolicy.capacityUnits(facility);
        return Math.min(account.operatingCashCredits(), Math.min(dataCap, dailyCost * policy.targetDays()));
    }

    private static Corporation withCash(Corporation corporation, double cash) {
        return new Corporation(corporation.id(), corporation.name(), corporation.empireId(),
                corporation.headquartersEntityId(), corporation.marketOrientation(), cash,
                corporation.ownedFacilityIds(), corporation.ownedShipIds(), corporation.claimedVeinIds(),
                corporation.controlledSystemIds());
    }
}
