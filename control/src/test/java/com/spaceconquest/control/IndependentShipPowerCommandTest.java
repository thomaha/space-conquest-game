package com.spaceconquest.control;

import com.spaceconquest.control.command.SetShipSolarArraysCommand;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.ship.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class IndependentShipPowerCommandTest {
    @Test void independentShipCanDeployAndStowItsSolarArrays() {
        var power = new ShipPowerProfile(120, 0, 0, 100, 50, 50,
                0, 0, 1, 0, 0, .65, Map.of());
        var design = new ShipDesign("solar-design", "Solar ship", "owner", ShipRole.EXPLORER,
                "steel", List.of("mod_solar_array"), "steel", 0, 1000, 1000, 100,
                0, 1, 0, 1000, true, false, ShipManufacturingProfile.baseline(), power);
        var ship = new ShipInstance("solo", design.id(), "owner", 100, 0, 0, Map.of())
                .withPowerState(ShipPowerState.empty());
        var independent = new IndependentShip(ship, "system", 0, 0,
                FleetLocation.at(FleetLocation.Site.deepSpace()), null);
        var state = GameState.builder().shipDesigns(List.of(design)).independentShips(List.of(independent)).build();

        var deploy = new SetShipSolarArraysCommand("solo", true);
        assertTrue(deploy.validate(state));
        state = deploy.apply(state);
        assertTrue(state.independentShips().getFirst().ship().powerState().arraysDeployed());
        assertTrue(state.fleets().isEmpty());

        var stow = new SetShipSolarArraysCommand("solo", false);
        assertTrue(stow.validate(state));
        state = stow.apply(state);
        assertFalse(state.independentShips().getFirst().ship().powerState().arraysDeployed());
        assertTrue(state.fleets().isEmpty());
    }
}
