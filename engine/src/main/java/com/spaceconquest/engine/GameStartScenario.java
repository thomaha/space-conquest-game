package com.spaceconquest.engine;

import java.util.List;
import java.time.LocalDateTime;

/**
 * Represents the starting technological and expansion era chosen by the player at game start.
 */
public enum GameStartScenario {
    PRE_SPACE_FLIGHT(
            LocalDateTime.of(2027, 1, 1, 8, 0),
            List.of("electricity", "solar_power", "rocketry", "nuclear_fission", "industrial_production", "ship_cannons", "guided_missile_weapons"),
            List.of()
    ),
    ADVANCED_ROCKETRY(
            LocalDateTime.of(2050, 1, 1, 8, 0),
            List.of("electricity", "solar_power", "rocketry", "nuclear_fission", "industrial_production", "ship_cannons", "guided_missile_weapons",
                    "computers", "robotics", "supply_chain_automation", "methalox_propulsion"),
            List.of("cargo_transport_mk1", "mining_vessel_mk1")
    ),
    BASIC_WARP(
            LocalDateTime.of(2200, 1, 1, 8, 0),
            List.of("electricity", "solar_power", "rocketry", "nuclear_fission", "industrial_production", "ship_cannons", "guided_missile_weapons",
                    "computers", "robotics", "supply_chain_automation", "superconductors",
                    "geological_prospecting", "nuclear_fusion", "methalox_propulsion",
                    "hydrolox_propulsion", "energy_fields",
                    "gravitational_engineering", "warp"),
            List.of("cargo_transport_mk1", "mining_vessel_mk1", "scout_corvette_mk1", "colony_transport_mk1")
    );

    private final LocalDateTime startTime;
    private final List<String> startingTechnologies;
    private final List<String> startingShipDesigns;

    GameStartScenario(LocalDateTime startTime, List<String> startingTechnologies, List<String> startingShipDesigns) {
        this.startTime = startTime;
        this.startingTechnologies = startingTechnologies;
        this.startingShipDesigns = startingShipDesigns;
    }

    public LocalDateTime startTime() {
        return startTime;
    }

    public List<String> startingTechnologies() {
        return startingTechnologies;
    }

    public List<String> startingShipDesigns() {
        return startingShipDesigns;
    }

}
