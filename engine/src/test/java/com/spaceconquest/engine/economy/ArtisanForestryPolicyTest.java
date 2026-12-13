package com.spaceconquest.engine.economy;

import com.spaceconquest.engine.ecology.WildResourceStock;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArtisanForestryPolicyTest {
    @Test
    void loggingUsesTheSharedDailyForestHarvestBudget() {
        var policy = ArtisanForestryPolicy.load();
        var stock = new WildResourceStock("forest-stock", "body", "wild_forest_biomass",
                1000, 2000, 0.00004, 0.1, 100, 0);
        var stocks = Map.of(stock.id(), stock);

        assertEquals(2, policy.viableWorkers("body", 20, List.of(stock), 1));
        var harvest = policy.harvest("body", 1, 2, stocks);

        assertEquals(2, harvest.workers());
        assertEquals(90, harvest.biomassKg(), 1e-9);
        assertEquals(72, harvest.outputsKg().get("industrial_roundwood"), 1e-9);
        assertEquals(18, harvest.outputsKg().get("wood_chips"), 1e-9);
        assertEquals(910, harvest.stocks().get(stock.id()).biomassKg(), 1e-9);
        assertTrue(policy.hasHarvestableStock("body", List.copyOf(harvest.stocks().values()), 1));
    }

    @Test
    void forestryDoesNotAssignAWorkerForASubdayBiomassAllowance() {
        var policy = ArtisanForestryPolicy.load();
        var stock = new WildResourceStock("forest-stock", "body", "wild_forest_biomass",
                1000, 2000, 0.00004, 0.1, 44.99, 0);

        assertEquals(0, policy.viableWorkers("body", 20, List.of(stock), 1));
        var harvest = policy.harvest("body", 1, 1, Map.of(stock.id(), stock));
        assertEquals(0, harvest.workers());
        assertEquals(0, harvest.biomassKg(), 1e-9);
    }
}
