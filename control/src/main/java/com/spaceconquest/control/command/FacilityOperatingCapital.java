package com.spaceconquest.control.command;

import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.IndustrialFacility;
import com.spaceconquest.engine.industry.IndustryAccount;

import java.util.ArrayList;
import java.util.List;

/** Transfers opening working capital from the owning state treasury to a new facility. */
final class FacilityOperatingCapital {
    private FacilityOperatingCapital() {}

    static GameState addFacility(GameState state, IndustrialFacility facility) {
        List<IndustrialFacility> facilities = new ArrayList<>(state.industrialFacilities());
        facilities.add(facility);
        GameState next = state.withIndustrialFacilities(facilities);
        if (!IndustrialFacility.PUBLIC_STATE.equals(facility.ownershipType())) return next;
        Empire owner = state.empires().stream().filter(empire -> empire.id().equals(facility.ownerEntityId()))
                .findFirst().orElse(null);
        if (owner == null) return next;
        var plant = com.spaceconquest.engine.industry.PowerPlantCatalog.find(facility.applicationId());
        double capital = Math.clamp(owner.treasuryCredits(), 0.0, plant == null ? 50_000.0 : plant.operatingCapitalCredits());
        List<Empire> empires = new ArrayList<>(state.empires());
        empires.remove(owner);
        empires.add(new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(),
                owner.treasuryCredits() - capital, owner.corporateTaxRate(), owner.controlledSystemIds(),
                owner.ministries(), owner.systemGovernorAssignments(), owner.unlockedTechIds(),
                owner.activeShipDesignIds(), owner.corporateInterestExpenseDeductibility()));
        List<IndustryAccount> accounts = new ArrayList<>(state.industryAccounts());
        accounts.add(IndustryAccount.empty(facility.id()).withOperatingCash(capital));
        var ledger = next.financialDebtLedger().recordCashTransfer("EMPIRE", owner.id(), "CASH",
                "INDUSTRY_ACCOUNT", facility.id(), "OPERATING_CASH", capital, state.turn(),
                "FACILITY_OPENING_WORKING_CAPITAL", facility.id());
        return next.toBuilder().empires(empires).industryAccounts(accounts).financialDebtLedger(ledger).build();
    }
}
