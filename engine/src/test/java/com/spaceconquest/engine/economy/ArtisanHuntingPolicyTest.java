package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.ecology.WildResourceStock;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ArtisanHuntingPolicyTest {
    @Test
    void huntingDrawsFromSharedDailyWildlifeStockAndRetainsAllMaterialStreams() {
        var policy = ArtisanHuntingPolicy.load();
        var stock = new WildResourceStock("game-stock", "body", "wild_game_biomass",
                1000, 2000, 0.00004, 0.1, 100, 0);

        assertEquals(20, policy.viableWorkers("body", 20, List.of(stock), 1));
        var harvest = policy.harvest("body", 1, 10, Map.of(stock.id(), stock));

        assertEquals(10, harvest.workers());
        assertEquals(45, harvest.biomassKg(), 1e-9);
        assertEquals(29.25, harvest.outputsKg().get("animal_source_food"), 1e-9);
        assertEquals(4.5, harvest.outputsKg().get("raw_hide"), 1e-9);
        assertEquals(11.25, harvest.outputsKg().get("wild_game_residue"), 1e-9);
        assertEquals(955, harvest.stocks().get(stock.id()).biomassKg(), 1e-9);
    }

    @Test
    void huntingDoesNotAssignAWorkerForASubdayBiomassAllowance() {
        var policy = ArtisanHuntingPolicy.load();
        var stock = new WildResourceStock("game-stock", "body", "wild_game_biomass",
                1000, 2000, 0.00004, 0.1, 4.49, 0);

        assertEquals(0, policy.viableWorkers("body", 20, List.of(stock), 1));
        var harvest = policy.harvest("body", 1, 1, Map.of(stock.id(), stock));
        assertEquals(0, harvest.workers());
        assertEquals(0, harvest.biomassKg(), 1e-9);
    }
}
