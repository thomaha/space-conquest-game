package com.spaceconquest.engine;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Represents the starting technological and expansion era chosen by the player at game start.
 */
public enum GameStartScenario {
    PRE_SPACE_FLIGHT(
            LocalDateTime.of(2027, 1, 1, 8, 0),
            List.of()
    ),
    ADVANCED_ROCKETRY(
            LocalDateTime.of(2050, 1, 1, 8, 0),
            List.of("cargo_transport_mk1", "mining_vessel_mk1")
    ),
    BASIC_WARP(
            LocalDateTime.of(2200, 1, 1, 8, 0),
            List.of("cargo_transport_mk1", "mining_vessel_mk1", "scout_corvette_mk1", "colony_transport_mk1")
    );

    private final LocalDateTime startTime;
    private final List<String> startingShipDesigns;

    GameStartScenario(LocalDateTime startTime, List<String> startingShipDesigns) {
        this.startTime = startTime;
        this.startingShipDesigns = startingShipDesigns;
    }

    public LocalDateTime startTime() {
        return startTime;
    }

    public List<String> startingTechnologies() {
        return com.spaceconquest.engine.scenario.StartingEconomySetup.load().startingTechnologies(this);
    }

    public List<String> startingShipDesigns() {
        return startingShipDesigns;
    }

}
