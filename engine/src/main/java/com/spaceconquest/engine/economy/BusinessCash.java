package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.*;
import java.util.HashMap;
import java.util.Map;

/** Explicit transfers to and from the owner's spendable cash. */
public final class BusinessCash {
    private BusinessCash() {}
    public static GameState change(GameState state, String owner, double delta) {
        double cash = EconomicOwnership.cash(state, owner);
        if (!Double.isFinite(delta) || cash + delta < -1e-6) throw new IllegalArgumentException("Unfunded business payment");
        return state.toBuilder().corporations(state.corporations().stream().map(c -> !c.id().equals(owner) ? c
                : new Corporation(c.id(), c.name(), c.empireId(), c.headquartersEntityId(), c.marketOrientation(),
                Math.max(0, c.liquidCapitalReserves() + delta), c.ownedFacilityIds(), c.ownedShipIds(), c.claimedVeinIds(), c.controlledSystemIds())).toList())
                .empires(state.empires().stream().map(e -> !e.id().equals(owner) ? e : new Empire(e.id(), e.name(), e.raceId(),
                        e.societyStructure(), Math.max(0, e.treasuryCredits() + delta), e.corporateTaxRate(), e.controlledSystemIds(),
                        e.ministries(), e.systemGovernorAssignments(), e.unlockedTechIds(), e.activeShipDesignIds(), e.corporateInterestExpenseDeductibility())).toList()).build();
    }

    public static GameState changeAll(GameState state, Map<String, Double> changes) {
        if (changes == null || changes.isEmpty()) return state;
        var deltas = new HashMap<String, Double>();
        changes.forEach((owner, delta) -> {
            if (owner == null || delta == null) return;
            if (!Double.isFinite(delta)) throw new IllegalArgumentException("Unfunded business payment");
            if (delta != 0) deltas.put(owner, delta);
        });
        if (deltas.isEmpty()) return state;
        var corporations = state.corporations().stream().map(corporation -> {
            Double delta = deltas.get(corporation.id());
            if (delta == null) return corporation;
            double balance = adjusted(corporation.liquidCapitalReserves(), delta);
            return new Corporation(corporation.id(), corporation.name(), corporation.empireId(),
                    corporation.headquartersEntityId(), corporation.marketOrientation(), balance,
                    corporation.ownedFacilityIds(), corporation.ownedShipIds(), corporation.claimedVeinIds(),
                    corporation.controlledSystemIds());
        }).toList();
        var empires = state.empires().stream().map(empire -> {
            Double delta = deltas.get(empire.id());
            if (delta == null) return empire;
            double balance = adjusted(empire.treasuryCredits(), delta);
            return new Empire(empire.id(), empire.name(), empire.raceId(), empire.societyStructure(), balance,
                    empire.corporateTaxRate(), empire.controlledSystemIds(), empire.ministries(),
                    empire.systemGovernorAssignments(), empire.unlockedTechIds(), empire.activeShipDesignIds(),
                    empire.corporateInterestExpenseDeductibility());
        }).toList();
        return state.toBuilder().corporations(corporations).empires(empires).build();
    }

    private static double adjusted(double balance, double delta) {
        if (!Double.isFinite(delta) || balance + delta < -1e-6)
            throw new IllegalArgumentException("Unfunded business payment");
        return Math.max(0, balance + delta);
    }
}
