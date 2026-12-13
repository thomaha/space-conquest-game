package com.spaceconquest.control.command;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.ship.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ColonizePlanetCommandTest {
    private static final List<String> RESEARCHED = List.of("rocketry", "rocket_structural_materials",
            "planetary_colonization", "planetary_colonization_module_production");

    @Test
    void colonizationRequiresModuleResearchAndAnUnsettledExistingTarget() {
        var command = new ColonizePlanetCommand("owner", "sol", "mars", "fleet");
        var unsettled = state(RESEARCHED, List.of());
        assertTrue(command.validate(unsettled));
        assertFalse(command.validate(state(List.of("rocketry", "rocket_structural_materials",
                "planetary_colonization"), List.of())));
        assertFalse(command.validate(state(RESEARCHED, List.of(new Population("human", Map.of(20, 1L))))));
        assertFalse(new ColonizePlanetCommand("owner", "sol", "missing", "fleet").validate(unsettled));
    }

    @Test
    void colonizationSeedsRenewableFishForAnInhabitedWaterWorld() {
        GameState initial = state(RESEARCHED, List.of());
        Planet dry = initial.solarSystems().getFirst().planets().getFirst();
        Planet watery = new Planet(dry.id(), dry.name(), dry.description(), dry.mass(), dry.gravity(),
                dry.distance(), dry.inclination(), dry.diameter(), dry.type(), "Oxygen-Nitrogen",
                true, 0.35, dry.resources(), dry.moons(), dry.populations());
        SolarSystem system = new SolarSystem("sol", "Sol", "", 0, 0, 0,
                1, 1, "Yellow", List.of(watery), List.of());
        GameState waterWorld = initial.toBuilder().solarSystems(List.of(system)).build();

        GameState colonized = new ColonizePlanetCommand("owner", "sol", "mars", "fleet").apply(waterWorld);

        assertTrue(colonized.wildResourceStocks().stream().anyMatch(stock ->
                stock.bodyId().equals("mars") && stock.resourceId().equals("wild_fish_biomass")));
    }

    private GameState state(List<String> unlocked, List<Population> populations) {
        var empire = new Empire("owner", "Owner", "human", "Individualist", 1000, 0,
                List.of("sol"), List.of(), Map.of(), unlocked, List.of());
        var design = new ShipDesign("design", "Settler transport", "owner", "GENERAL_PURPOSE", "steel",
                List.of("mod_planetary_colonization", "mod_crewed_command_capsule"), "steel", 0,
                100000, 0, 0, 0, 1, 0, 0, false, false, ShipManufacturingProfile.baseline(), null);
        var ship = new ShipInstance("ship", "design", "owner", 100, 0, 0, Map.of(), 1,
                "human", ShipInstance.MODE_CONSCIOUS);
        var fleet = new Fleet("fleet", "Colony fleet", "owner", "sol", "", 0, 0, 0, false,
                "PASSIVE", List.of(ship), FleetLocation.at(FleetLocation.Site.orbit("mars")));
        var mars = new Planet("mars", "Mars", "", 1, 3.71, 1.5, 0, 6779,
                "TERRESTRIAL", "CO2", false, 0, List.of(), List.of(), populations);
        var sol = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1, 1, "Yellow", List.of(mars), List.of());
        return GameState.builder().empires(List.of(empire)).shipDesigns(List.of(design))
                .fleets(List.of(fleet)).solarSystems(List.of(sol)).build();
    }
}
