package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.Corporation;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.ConstructionMaterials;

import java.util.Optional;

/** Resolves the entity whose funds capitalize a local market hub. */
public final class MarketHubOwner {
    public record Owner(String entityId, String empireId, boolean corporation) {}

    private MarketHubOwner() {}

    public static Optional<Owner> resolve(GameState state, CommercialHub hub) {
        if (state == null || hub == null) return Optional.empty();
        var station = state.orbitalStations().stream()
                .filter(value -> hub.entityId().equals(value.id())).findFirst().orElse(null);
        if (station != null) return resolveEntity(state, station.ownerEntityId());
        var base = state.asteroidMiningBases().stream()
                .filter(value -> hub.entityId().equals(value.beltId())).findFirst().orElse(null);
        if (base != null) return resolveEntity(state, base.ownerEntityId());
        String systemId = ConstructionMaterials.systemForBody(state, hub.entityId());
        if (systemId == null) return Optional.empty();
        var economy = state.systemEconomies().stream().filter(value -> systemId.equals(value.systemId()))
                .findFirst().orElse(null);
        return economy == null ? Optional.empty() : resolveEntity(state, economy.empireId());
    }

    public static double availableCredits(GameState state, Owner owner) {
        if (state == null || owner == null) return 0;
        if (owner.corporation()) return state.corporations().stream()
                .filter(value -> owner.entityId().equals(value.id()))
                .mapToDouble(Corporation::liquidCapitalReserves).findFirst().orElse(0);
        return state.empires().stream().filter(value -> owner.entityId().equals(value.id()))
                .mapToDouble(Empire::treasuryCredits).findFirst().orElse(0);
    }

    private static Optional<Owner> resolveEntity(GameState state, String entityId) {
        if (entityId == null || entityId.isBlank()) return Optional.empty();
        Corporation corporation = state.corporations().stream()
                .filter(value -> entityId.equals(value.id())).findFirst().orElse(null);
        if (corporation != null) return Optional.of(new Owner(corporation.id(), corporation.empireId(), true));
        Empire empire = state.empires().stream().filter(value -> entityId.equals(value.id())).findFirst().orElse(null);
        return empire == null ? Optional.empty() : Optional.of(new Owner(empire.id(), empire.id(), false));
    }
}
