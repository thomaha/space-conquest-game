package com.spaceconquest.control.command;

import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.espionage.PirateBase;

import java.util.List;

/**
 * Command directed by a shadow syndicate to extort private corporate supply lines.
 */
public record ExtortSupplyLineCommand(
        String pirateBaseId,
        String targetCorporationId,
        double extortionDemandCredits
) implements GameCommand {

    @Override
    public boolean validate(GameState state) {
        if (state == null || pirateBaseId == null || targetCorporationId == null
                || !Double.isFinite(extortionDemandCredits) || extortionDemandCredits <= 0.0) {
            return false;
        }
        PirateBase base = state.pirateBases().stream().filter(candidate -> candidate.id().equals(pirateBaseId))
                .findFirst().orElse(null);
        Corporation target = state.corporations().stream()
                .filter(candidate -> candidate.id().equals(targetCorporationId)).findFirst().orElse(null);
        if (base == null || target == null) return false;
        if (base.sponsorCorporationId() == null || base.sponsorCorporationId().isBlank()) return true;
        Corporation sponsor = state.corporations().stream()
                .filter(candidate -> candidate.id().equals(base.sponsorCorporationId())).findFirst().orElse(null);
        if (sponsor == null || !sponsor.isIndependentNation() || sponsor.id().equals(target.id())
                || target.empireId() == null || target.empireId().isBlank()
                || !base.targetEmpireIds().contains(target.empireId())
                || state.empires().stream().noneMatch(empire -> empire.id().equals(target.empireId()))) return false;
        boolean activeFreightRoute = state.tradeRoutes().stream().anyMatch(route ->
                target.id().equals(route.ownerEntityId()) && route.isActive() && !route.assignedFreighterIds().isEmpty());
        return activeFreightRoute;
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) {
            return state;
        }

        Corporation targetCorp = state.corporations().stream()
                .filter(c -> c.id().equals(targetCorporationId))
                .findFirst()
                .orElse(null);
        if (targetCorp == null) return state;

        double extorted = Math.min(extortionDemandCredits, targetCorp.liquidCapitalReserves() * 0.20);

        List<Corporation> updatedCorps = state.corporations().stream().map(c -> {
            if (c.id().equals(targetCorporationId)) {
                return new Corporation(
                        c.id(), c.name(), c.empireId(), c.headquartersEntityId(),
                        c.marketOrientation(), c.liquidCapitalReserves() - extorted,
                        c.ownedFacilityIds(), c.ownedShipIds(), c.claimedVeinIds(), c.controlledSystemIds()
                );
            }
            return c;
        }).toList();

        List<PirateBase> updatedBases = state.pirateBases().stream().map(b -> {
            if (b.id().equals(pirateBaseId)) {
                return new PirateBase(
                        b.id(), b.syndicateId(), b.systemId(), b.celestialLocationId(),
                        b.illicitCapitalStored() + extorted, b.pirateShipCount(), b.isHidden(),
                        b.sponsorCorporationId(), b.targetEmpireIds(), b.dailyExtortionLimitCredits()
                );
            }
            return b;
        }).toList();

        var ledger = state.financialDebtLedger().recordCashTransfer("CORPORATION", targetCorporationId,
                "CASH", "PIRATE_BASE", pirateBaseId, "ILLICIT_CAPITAL", extorted, state.turn(),
                "CORPORATE_EXTORTION", pirateBaseId + ":" + targetCorporationId + ":" + state.turn());
        return state.toBuilder()
                .corporations(updatedCorps)
                .pirateBases(updatedBases)
                .financialDebtLedger(ledger)
                .build();
    }
}
