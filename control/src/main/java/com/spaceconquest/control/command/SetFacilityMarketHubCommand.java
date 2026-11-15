package com.spaceconquest.control.command;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.industry.FacilityMarketAccess;
import java.util.HashMap;

/** Assigns or disconnects a facility from one co-located commercial hub. */
public record SetFacilityMarketHubCommand(String empireId, String facilityId, String hubId)
        implements GameCommand {
    @Override
    public boolean validate(GameState state) {
        if (state == null || empireId == null || facilityId == null || hubId == null) return false;
        var facility = state.industrialFacilities().stream().filter(item -> facilityId.equals(item.id()))
                .findFirst().orElse(null);
        if (facility == null || !empireId.equals(ownerEmpire(state, facility))) return false;
        String systemId = com.spaceconquest.engine.industry.ConstructionMaterials.systemForBody(state, facility.planetId());
        boolean controlsBody = systemId != null && state.empires().stream().anyMatch(empire -> empireId.equals(empire.id())
                && empire.controlledSystemIds().contains(systemId));
        if (!controlsBody) return false;
        return hubId.isBlank() || FacilityMarketAccess.eligibleHubs(state, facility).stream()
                .anyMatch(hub -> hub.id().equals(hubId));
    }

    @Override
    public GameState apply(GameState state) {
        if (!validate(state)) return state;
        var assignments = new HashMap<>(state.facilityMarketHubIds());
        assignments.put(facilityId, hubId);
        return state.toBuilder().facilityMarketHubIds(assignments).build();
    }

    private static String ownerEmpire(GameState state, com.spaceconquest.engine.industry.IndustrialFacility facility) {
        return state.corporations().stream().filter(corporation -> corporation.id().equals(facility.ownerEntityId()))
                .map(com.spaceconquest.engine.Corporation::empireId).findFirst().orElse(facility.ownerEntityId());
    }
}
