package com.spaceconquest.engine.espionage;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Advances data-configured corporate piracy against selected empire freight routes. */
public final class CorporatePiracyProcessor {
    private final EspionageProcessor extortion = new EspionageProcessor();

    public GameState process(GameState state) {
        if (state == null || state.pirateBases().isEmpty() || state.corporations().isEmpty()) return state;
        List<Corporation> corporations = new ArrayList<>(state.corporations());
        List<PirateBase> bases = new ArrayList<>(state.pirateBases());
        var financialLedger = state.financialDebtLedger();
        for (int i = 0; i < bases.size(); i++) {
            PirateBase base = bases.get(i);
            if (base.dailyExtortionLimitCredits() <= 0.0 || base.pirateShipCount() <= 0) continue;
            Corporation sponsor = findCorporation(corporations, base.sponsorCorporationId());
            if (sponsor == null || !sponsor.isIndependentNation()) continue;
            List<Corporation> targets = eligibleTargets(state, corporations, base, sponsor);
            if (targets.isEmpty()) continue;
            int selectedIndex = (int) Math.floorMod(state.turn(), (long) targets.size());
            Corporation target = targets.get(selectedIndex);
            var result = extortion.processSupplyLineExtortion(base, target, base.dailyExtortionLimitCredits());
            if (!result.isSuccessful()) continue;
            replaceCorporation(corporations, target, result.creditsExtorted());
            financialLedger = financialLedger.recordCashTransfer("CORPORATION", target.id(),
                    "PIRATE_BASE", base.id(), result.creditsExtorted(), state.turn(),
                    "PIRACY_EXTORTION", base.id() + ":" + target.id() + ":" + state.turn());
            bases.set(i, new PirateBase(base.id(), base.syndicateId(), base.systemId(), base.celestialLocationId(),
                    base.illicitCapitalStored() + result.creditsExtorted(), base.pirateShipCount(), base.isHidden(),
                    base.sponsorCorporationId(), base.targetEmpireIds(), base.dailyExtortionLimitCredits()));
        }
        return state.toBuilder().corporations(corporations).pirateBases(bases)
                .financialDebtLedger(financialLedger).build();
    }

    private List<Corporation> eligibleTargets(GameState state, List<Corporation> corporations,
                                              PirateBase base, Corporation sponsor) {
        if (base.targetEmpireIds().isEmpty()) return List.of();
        return corporations.stream().filter(target -> target != sponsor && target.empireId() != null
                        && base.targetEmpireIds().contains(target.empireId())
                        && target.liquidCapitalReserves() > 0.0
                        && state.empires().stream().anyMatch(empire -> empire.id().equals(target.empireId()))
                        && state.tradeRoutes().stream().anyMatch(route -> target.id().equals(route.ownerEntityId())
                        && route.isActive() && !route.assignedFreighterIds().isEmpty()))
                .sorted(Comparator.comparing(Corporation::id)).toList();
    }

    private Corporation findCorporation(List<Corporation> corporations, String id) {
        if (id == null || id.isBlank()) return null;
        return corporations.stream().filter(corporation -> corporation.id().equals(id)).findFirst().orElse(null);
    }

    private void replaceCorporation(List<Corporation> corporations, Corporation target, double amount) {
        int index = corporations.indexOf(target);
        corporations.set(index, new Corporation(target.id(), target.name(), target.empireId(),
                target.headquartersEntityId(), target.marketOrientation(),
                Math.max(0.0, target.liquidCapitalReserves() - amount), target.ownedFacilityIds(),
                target.ownedShipIds(), target.claimedVeinIds(), target.controlledSystemIds()));
    }
}
