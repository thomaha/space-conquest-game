package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.FacilityOperatingReadiness;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;
import com.spaceconquest.engine.industry.OperatingReservePolicy;

import java.util.ArrayList;
import java.util.HashMap;

/** Endows opening public plants with their data-defined operating reserve before the first tick. */
public final class OpeningPublicFacilityCapitalSeeder {
    private OpeningPublicFacilityCapitalSeeder() {}

    public static GameState seed(GameState state) {
        var accounts = new HashMap<String, IndustryAccount>();
        state.industryAccounts().forEach(account -> accounts.put(account.facilityId(), account));
        var empires = new HashMap<String, Empire>();
        state.empires().forEach(empire -> empires.put(empire.id(), empire));
        var ledger = state.financialDebtLedger();
        var facilities = new ArrayList<>(state.industrialFacilities());
        var readiness = FacilityOperatingReadiness.snapshot(state);
        for (IndustrialFacility facility : facilities) {
            if (!IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) continue;
            OperatingReservePolicy policy = OperatingReservePolicy.forFacilityApplication(facility.applicationId());
            var quote = readiness.inspect(facility.ownerEntityId(), facility.id(), policy);
            double target = quote.targetCashCredits();
            IndustryAccount account = accounts.getOrDefault(facility.id(), IndustryAccount.empty(facility.id()));
            double required = Math.max(0, target - account.operatingCashCredits());
            if (!Double.isFinite(required) || required < 1 || target <= 0) continue;
            Empire owner = empires.get(facility.ownerEntityId());
            double reserve = owner == null ? 0 : policy.treasuryReserveCredits();
            double available = owner == null ? 0 : Math.max(0, owner.treasuryCredits() - reserve);
            double fromEmpire = Math.min(required, available);
            double scenarioEndowment = required - fromEmpire;
            accounts.put(facility.id(), account.withOperatingCash(account.operatingCashCredits() + required));
            if (fromEmpire > 0) {
                empires.put(owner.id(), withTreasury(owner, owner.treasuryCredits() - fromEmpire));
                ledger = ledger.recordCashTransfer("EMPIRE", owner.id(), "CASH", "INDUSTRY_ACCOUNT",
                        facility.id(), "OPERATING_CASH", fromEmpire, state.turn(),
                        "OPENING_PUBLIC_FACILITY_OPERATING_RESERVE", facility.id());
            }
            if (scenarioEndowment > 0) ledger = ledger.recordCashTransfer("SCENARIO_ENDOWMENT", facility.id(),
                    "OPENING_CAPITAL", "INDUSTRY_ACCOUNT", facility.id(), "OPERATING_CASH", scenarioEndowment,
                    state.turn(), "OPENING_PUBLIC_FACILITY_OPERATING_RESERVE", facility.id());
        }
        return state.toBuilder()
                .empires(state.empires().stream().map(empire -> empires.get(empire.id())).toList())
                .industryAccounts(state.industryAccounts().stream()
                        .map(account -> accounts.getOrDefault(account.facilityId(), account)).toList())
                .financialDebtLedger(ledger).build();
    }

    private static Empire withTreasury(Empire empire, double credits) {
        return new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(), credits,
                empire.corporateTaxRate(), empire.controlledSystemIds(), empire.ministries(),
                empire.systemGovernorAssignments(), empire.unlockedTechIds(), empire.activeShipDesignIds(),
                empire.corporateInterestExpenseDeductibility());
    }
}
