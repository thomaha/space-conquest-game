package com.spaceconquest.frontend;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.IndependentShip;
import com.spaceconquest.engine.ship.ShipDesign;
import com.spaceconquest.engine.ship.ShipInstance;
import com.spaceconquest.engine.ship.ShipRole;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CombatParticipantNameTest {
    @Test
    void independentShipUsesItsDesignNameInCombatPresentation() {
        var design = new ShipDesign("cargo-design", "Mercury freighter", "civilian", ShipRole.CARGO_TRANSPORT,
                "steel", List.of(), "steel", 0, 100, 20, 0, 0, 1, 0, 0, false, false);
        var ship = new ShipInstance("freighter-1", design.id(), "civilian", 100, 0, 0, Map.of());
        var independent = new IndependentShip(ship, "sol", 0, 0,
                com.spaceconquest.engine.ship.FleetLocation.at(
                        com.spaceconquest.engine.ship.FleetLocation.Site.deepSpace()), "ALL");
        var state = GameState.builder().shipDesigns(List.of(design)).independentShips(List.of(independent)).build();

        assertEquals("Mercury freighter", CombatParticipantName.resolve(
                "freighter-1", "DEEP_SPACE", "civilian", state));
    }

    @Test
    void removedCombatantFallsBackToItsEmpireName() {
        var empire = new com.spaceconquest.engine.Empire("vulkan", "Vulkan", "human", "Individualist",
                0, 0, List.of(), List.of(), Map.of(), List.of(), List.of());
        var state = GameState.builder().empires(List.of(empire)).build();

        assertEquals("Vulkan forces", CombatParticipantName.resolve("lost-fleet", "DEEP_SPACE", "vulkan", state));
    }

    @Test
    void unresolvedCombatantsDoNotExposeInternalIdentifiers() {
        assertEquals("Unknown combatant", CombatParticipantName.resolve(
                "private-fleet-id", "DEEP_SPACE", "missing-empire", GameState.builder().build()));
        assertEquals("Planetary defenses", CombatParticipantName.resolve(
                "surface-defense-secret-id", "SURFACE_BATTERY", "missing-empire", GameState.builder().build()));
    }
}
