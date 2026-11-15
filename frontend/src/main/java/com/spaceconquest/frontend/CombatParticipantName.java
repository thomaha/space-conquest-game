package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;

/** Resolves readable participant names for map markers and combat choices. */
final class CombatParticipantName {
    private CombatParticipantName() {}

    static String resolve(String participantId, String siteKind, String empireId, GameState state) {
        if (participantId == null) return LocalizationCatalog.text("ui.combat.unknown_combatant");
        if ("SURFACE_BATTERY".equals(siteKind) && participantId.startsWith("surface-defense-"))
            return LocalizationCatalog.text("ui.combat.planetary_defenses");
        if (state == null) return LocalizationCatalog.text("ui.combat.unknown_combatant");
        String fleetName = state.fleets().stream().filter(fleet -> fleet.id().equals(participantId))
                .map(com.spaceconquest.engine.ship.Fleet::name).findFirst().orElse(null);
        if (fleetName != null) return fleetName;
        String stationName = state.orbitalStations().stream().filter(station -> station.id().equals(participantId))
                .map(com.spaceconquest.engine.macrostructure.OrbitalStation::name).findFirst().orElse(null);
        if (stationName != null) return stationName;
        String shipName = independentShipName(participantId, state);
        if (shipName != null) return shipName;
        return state.empires().stream().filter(empire -> empire.id().equals(empireId))
                .map(empire -> LocalizationCatalog.format("ui.combat.empire_forces", empire.name()))
                .findFirst().orElse(LocalizationCatalog.text("ui.combat.unknown_combatant"));
    }

    private static String independentShipName(String shipId, GameState state) {
        var independent = state.independentShips().stream().filter(ship -> ship.id().equals(shipId))
                .findFirst().orElse(null);
        if (independent == null) return null;
        return state.shipDesigns().stream().filter(design -> design.id().equals(independent.ship().designId()))
                .map(com.spaceconquest.engine.ship.ShipDesign::name).findFirst().orElse(null);
    }
}
