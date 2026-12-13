package com.spaceconquest.engine.ecology;

import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.Moon;
import com.spaceconquest.engine.Planet;
import com.spaceconquest.engine.Population;
import com.spaceconquest.engine.SolarSystem;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WildResourceStockSeederTest {
    @Test
    void seedsForestBiomassFromInhabitedForestAreaAndKeepsItIdempotent() {
        var population = new Population("human", Map.of(25, 10L));
        var forestWorld = new Planet("forest-world", "Forest world", "", 1, 1, 1, 0,
                10000, "terrestrial", "Oxygen-Nitrogen", true, 0.5,
                List.of(), List.of(), List.of(population));
        var system = new SolarSystem("system", "System", "", 0, 0, 0,
                1, 1, "Yellow", List.of(forestWorld), List.of());
        var initial = GameState.builder().solarSystems(List.of(system)).build();

        var seeded = WildResourceStockSeeder.seed(initial);
        var forest = seeded.wildResourceStocks().stream()
                .filter(stock -> stock.resourceId().equals("wild_forest_biomass")).findFirst().orElseThrow();

        assertEquals("forest-world", forest.bodyId());
        assertTrue(forest.carryingCapacityKg() > 0);
        assertEquals(forest.carryingCapacityKg() * 0.5, forest.biomassKg(), 1e-6);
        var game = seeded.wildResourceStocks().stream()
                .filter(stock -> stock.resourceId().equals("wild_game_biomass")).findFirst().orElseThrow();
        assertEquals("forest-world", game.bodyId());
        assertTrue(game.carryingCapacityKg() > 0);
        assertEquals(seeded.wildResourceStocks(), WildResourceStockSeeder.seed(seeded).wildResourceStocks());
    }

    @Test
    void seedsOnlyInhabitedLiquidWaterMoonsAndIsIdempotent() {
        var population = new Population("human", Map.of(25, 10L));
        var wetMoon = new Moon("wet", "Wet moon", "", 1, 1, 1000, 1000,
                "Oxygen-Nitrogen", true, 0.2, List.of(), List.of(population));
        var dryMoon = new Moon("dry", "Dry moon", "", 1, 1, 2000, 1000,
                "None", false, 0, List.of(), List.of(population));
        var emptyMoon = new Moon("empty", "Empty moon", "", 1, 1, 3000, 1000,
                "Oxygen-Nitrogen", true, 0.4, List.of(), List.of());
        var host = new Planet("host", "Host", "", 1, 1, 1, 0, 10000, "TERRESTRIAL",
                "None", false, 0, List.of(), List.of(wetMoon, dryMoon, emptyMoon), List.of());
        var system = new SolarSystem("system", "System", "", 0, 0, 0,
                1, 1, "Yellow", List.of(host), List.of());
        var initial = GameState.builder().solarSystems(List.of(system)).build();

        var seeded = WildResourceStockSeeder.seed(initial);
        var reseeded = WildResourceStockSeeder.seed(seeded);

        assertEquals(List.of("wet"), seeded.wildResourceStocks().stream()
                .filter(stock -> stock.resourceId().equals("wild_fish_biomass"))
                .map(WildResourceStock::bodyId).toList());
        assertEquals(seeded.wildResourceStocks(), reseeded.wildResourceStocks());
    }
}
