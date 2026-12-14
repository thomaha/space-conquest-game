package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.governance.EmpirePolicyCatalog;
import java.util.*;

/** Tick-owned working capital transfers from the local system or empire treasury under policy. */
public final class PublicOperatingCapital {
    private PublicOperatingCapital() {}
    public static GameState prepare(GameState state) {
        GameState policyState = state;
        var candidates = state.industrialFacilities().stream()
                .filter(f -> IndustrialFacility.PUBLIC_STATE.equals(f.ownershipType()))
                .filter(f -> automaticallyFund(policyState, f,
                        OperatingReservePolicy.forFacilityApplication(f.applicationId())))
                .sorted(Comparator.comparing((IndustrialFacility f) -> PowerPlantCatalog.forFacility(f) == null)
                        .thenComparing(IndustrialFacility::id)).toList();
        for (var facility : candidates) {
            var quote = FacilityOperatingReadiness.inspect(state, facility.ownerEntityId(), facility.id());
            var accounts = new ArrayList<>(state.industryAccounts());
            var old = accounts.stream().filter(a -> a.facilityId().equals(facility.id())).findFirst().orElse(IndustryAccount.empty(facility.id()));
            var policy = OperatingReservePolicy.forFacilityApplication(facility.applicationId());
            double observedDailyCost = old.inputCostsCredits() + old.wageCostsCredits() + old.tariffCredits()
                    + old.powerCostsCredits() + old.maintenanceCostsCredits();
            double dailyCost = Math.max(observedDailyCost, quote.dailyCostCredits());
            double reserveCap = policy.maximumCashCredits() * OperatingReservePolicy.capacityUnits(facility);
            double target = Math.min(reserveCap, dailyCost * policy.targetDays());
            double refillThreshold = Math.min(target, dailyCost * policy.refillBelowDays());
            if (!Double.isFinite(target) || target <= 0 || old.operatingCashCredits() >= refillThreshold) continue;
            double required = Math.max(0.0, target - old.operatingCashCredits());
            Funding funding = funding(state, facility, policy, required);
            if (funding == null) continue;
            accounts.removeIf(a -> a.facilityId().equals(facility.id()));
            accounts.add(old.withOperatingCash(old.operatingCashCredits() + funding.total()));
            if (funding.localSheet() != null)
                state = state.withPlanetaryBalanceSheets(replaceSheet(state.planetaryBalanceSheets(), funding.localSheet()));
            if (funding.empireAmount() > 0)
                state = BusinessCash.change(state, facility.ownerEntityId(), -funding.empireAmount());
            state = state.withIndustryAccounts(accounts);
            var ledger = state.financialDebtLedger();
            if (funding.localAmount() > 0)
                ledger = ledger.recordCashTransfer("MUNICIPAL_BALANCE_SHEET", facility.planetId(), "LOCAL_RESERVES",
                        "INDUSTRY_ACCOUNT", facility.id(), "OPERATING_CASH", funding.localAmount(), state.turn(),
                        "PUBLIC_FACILITY_WORKING_CAPITAL", facility.id() + ":" + state.turn() + ":local");
            if (funding.empireAmount() > 0)
                ledger = ledger.recordCashTransfer("EMPIRE", facility.ownerEntityId(), "CASH", "INDUSTRY_ACCOUNT",
                        facility.id(), "OPERATING_CASH", funding.empireAmount(), state.turn(),
                        "PUBLIC_FACILITY_WORKING_CAPITAL", facility.id() + ":" + state.turn() + ":empire");
            state = state.toBuilder().financialDebtLedger(ledger).build();
        }
        return state;
    }

    private record Funding(double localAmount, double empireAmount, PlanetaryBalanceSheet localSheet) {
        double total() { return localAmount + empireAmount; }
    }

    private static Funding funding(GameState state, IndustrialFacility facility,
                                   OperatingReservePolicy policy, double required) {
        if (required <= 0.0) return null;
        PlanetaryBalanceSheet local = state.planetaryBalanceSheets().stream()
                .filter(sheet -> sheet.planetId().equals(facility.planetId())).findFirst().orElse(null);
        double localAvailable = local == null ? 0 : Math.max(0,
                local.uncollectedLocalCredits() - local.outstandingDebtCredits());
        double fromLocal = Math.min(required, localAvailable);
        double remaining = required - fromLocal;
        Empire owner = state.empires().stream().filter(empire -> empire.id().equals(facility.ownerEntityId()))
                .findFirst().orElse(null);
        double empireAvailable = owner == null ? 0 : Math.max(0,
                owner.treasuryCredits() - policy.treasuryReserveCredits());
        double fromEmpire = Math.min(remaining, empireAvailable);
        if (fromLocal + fromEmpire <= 0) return null;
        PlanetaryBalanceSheet updatedLocal = fromLocal <= 0 ? null
                : local.withUncollectedLocalCredits(local.uncollectedLocalCredits() - fromLocal);
        return new Funding(fromLocal, fromEmpire, updatedLocal);
    }

    private static List<PlanetaryBalanceSheet> replaceSheet(List<PlanetaryBalanceSheet> sheets,
                                                             PlanetaryBalanceSheet replacement) {
        return sheets.stream().map(sheet -> sheet.planetId().equals(replacement.planetId())
                ? replacement : sheet).toList();
    }

    static boolean automaticallyFund(GameState state, IndustrialFacility facility, OperatingReservePolicy policy) {
        if (!IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) return false;
        return policy.automaticFunding() || !EmpirePolicyCatalog.selectedEffect(state,
                facility.ownerEntityId(), "state_industry_operation", "require_funded_profitability");
    }
}
