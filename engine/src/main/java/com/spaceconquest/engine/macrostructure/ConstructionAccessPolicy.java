package com.spaceconquest.engine.macrostructure;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.EconomicOwnership;
import com.spaceconquest.engine.governance.*;
import java.util.*;

/** Shared territorial access rules for planetary facilities and space structures. */
public final class ConstructionAccessPolicy {
    public enum TerritoryStatus { UNKNOWN_SYSTEM, UNCLAIMED, SOVEREIGN, DISPUTED }
    public enum ConstructionType { CIVILIAN, MILITARY }
    public record Territory(TerritoryStatus status, DiplomaticParticipant sovereign) {}

    private ConstructionAccessPolicy() {}

    /** Builder must own the territory or hold an accepted construction license from its sovereign. */
    public static boolean canConstruct(GameState state, String builderOwnerId, String systemId) {
        return canConstruct(state, builderOwnerId, systemId, ConstructionType.CIVILIAN);
    }

    /** Military construction requires a military license, while a military license also grants civilian access. */
    public static boolean canConstruct(GameState state, String builderOwnerId, String systemId,
                                       ConstructionType constructionType) {
        if (state == null || builderOwnerId == null || systemId == null || systemId.isBlank()) return false;
        if (constructionType == null) return false;
        if (state.solarSystems().stream().noneMatch(system -> systemId.equals(system.id()))) return false;
        var corporation = state.corporations().stream().filter(value -> builderOwnerId.equals(value.id())).findFirst().orElse(null);
        var builderEmpire = EconomicOwnership.empireFor(state, builderOwnerId);
        if (builderEmpire != null && corporation != null && !EconomicOwnership.corporationsAllowed(builderEmpire)) return false;
        if (builderEmpire == null && (corporation == null || !corporation.isIndependentNation())) return false;

        Territory territory = territory(state, systemId);
        if (territory.status() == TerritoryStatus.UNCLAIMED) return corporation != null;
        if (territory.status() != TerritoryStatus.SOVEREIGN) return false;
        DiplomaticParticipant territoryOwner = territory.sovereign();
        String builderDiplomaticId = builderEmpire == null ? corporation.id() : builderEmpire.id();
        DiplomaticParticipant.Type builderType = builderEmpire == null
                ? DiplomaticParticipant.Type.CORPORATION : DiplomaticParticipant.Type.EMPIRE;
        var builder = new DiplomaticParticipant(builderType, builderDiplomaticId);
        if (territoryOwner.equals(builder)) return true;
        if (DiplomacyProcessor.TOTAL_WAR.equalsIgnoreCase(new DiplomacyProcessor().getDiplomaticTier(
                builder, territoryOwner, state.diplomaticRelations()))) return true;
        boolean militaryLicense = state.diplomaticProposals().stream().anyMatch(proposal ->
                DiplomaticPact.MILITARY_CONSTRUCTION_LICENSE.equalsIgnoreCase(proposal.proposalType())
                        && DiplomaticProposal.STATUS_ACCEPTED.equals(proposal.status())
                        && proposal.sender().equals(builder) && proposal.receiver().equals(territoryOwner));
        if (militaryLicense) return true;
        return constructionType == ConstructionType.CIVILIAN && state.diplomaticProposals().stream().anyMatch(proposal ->
                DiplomaticPact.CIVILIAN_CONSTRUCTION_LICENSE.equalsIgnoreCase(proposal.proposalType())
                        && DiplomaticProposal.STATUS_ACCEPTED.equals(proposal.status())
                        && proposal.sender().equals(builder) && proposal.receiver().equals(territoryOwner));
    }

    /** Resolves the authoritative sovereign, with empire control taking precedence over conflicting corporate data. */
    public static DiplomaticParticipant sovereignForSystem(GameState state, String systemId) {
        Territory territory = territory(state, systemId);
        return territory.status() == TerritoryStatus.SOVEREIGN ? territory.sovereign() : null;
    }

    /** Distinguishes unclaimed systems from invalid or conflicting territorial data. */
    public static Territory territory(GameState state, String systemId) {
        if (state == null || systemId == null || systemId.isBlank()
                || state.solarSystems().stream().noneMatch(system -> systemId.equals(system.id())))
            return new Territory(TerritoryStatus.UNKNOWN_SYSTEM, null);
        var empires = state.empires().stream().filter(value -> value.controlledSystemIds().contains(systemId)).toList();
        if (empires.size() > 1) return new Territory(TerritoryStatus.DISPUTED, null);
        if (empires.size() == 1) return new Territory(TerritoryStatus.SOVEREIGN,
                DiplomaticParticipant.empire(empires.getFirst().id()));
        var independent = state.corporations().stream().filter(Corporation::isIndependentNation)
                .filter(value -> value.controlledSystemIds().contains(systemId)).toList();
        if (independent.size() > 1) return new Territory(TerritoryStatus.DISPUTED, null);
        if (independent.size() == 1) return new Territory(TerritoryStatus.SOVEREIGN,
                DiplomaticParticipant.corporation(independent.getFirst().id()));
        return new Territory(TerritoryStatus.UNCLAIMED, null);
    }

    public static boolean militaryLicenseTrustSatisfied(GameState state, DiplomaticParticipant sender,
                                                         DiplomaticParticipant receiver) {
        if (state == null || sender == null || receiver == null) return false;
        String tier = new DiplomacyProcessor().getDiplomaticTier(sender, receiver, state.diplomaticRelations());
        return DiplomacyProcessor.COMMERCIAL_ALLIANCE.equalsIgnoreCase(tier)
                || DiplomacyProcessor.INTEGRATED_FEDERATION.equalsIgnoreCase(tier);
    }

}
