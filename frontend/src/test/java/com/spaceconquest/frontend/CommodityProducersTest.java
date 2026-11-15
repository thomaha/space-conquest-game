package com.spaceconquest.frontend;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class CommodityProducersTest {
    @BeforeAll static void load() throws Exception { DataModelLoader.loadTechnologies(); }
    @Test void localRecipesAndReceiptsIdentifyHealthyBlockedUnreportedAndHistoricalProducers() {
        var facilities = List.of(facility("healthy", "earth", "alloy_steel", IndustrialFacility.PUBLIC_STATE, 1),
                facility("blocked", "earth", "alloy_steel", IndustrialFacility.PRIVATE_CORPORATE, 1),
                facility("new", "earth", "alloy_steel", IndustrialFacility.PUBLIC_STATE, 0),
                facility("byproduct", "earth", "food_processing", IndustrialFacility.PUBLIC_STATE, 1),
                facility("remote", "mars", "alloy_steel", IndustrialFacility.PUBLIC_STATE, 1),
                facility("orbital", "earth-port", "alloy_steel", IndustrialFacility.PUBLIC_STATE, 1));
        var decision = new com.spaceconquest.engine.economy.BusinessOperatingPlan.Decision(10, true, "Input missing", 0, 0,
                List.of(new com.spaceconquest.engine.economy.ProductionConstraints.Constraint("Material", "refined_iron", 10, 0)));
        var state = GameState.builder().industrialFacilities(facilities).industryAccounts(List.of(account("healthy", 20),
                account("blocked", 0), account("byproduct", 3), account("remote", 9000), account("orbital", 5000))).build();
        state = state.toBuilder().businessLedger(state.businessLedger().withDecisions(Map.of("blocked", decision))).build();
        var rows = CommodityProducers.rows(state, "earth", "crude_steel");
        assertEquals(Set.of("healthy", "blocked", "new", "byproduct"), rows.stream().map(CommodityProducers.Producer::facility)
                .collect(java.util.stream.Collectors.toSet()));
        var healthy = rows.stream().filter(p -> p.facility().equals("healthy")).findFirst().orElseThrow();
        assertEquals("Producing", healthy.status()); assertEquals(20, healthy.outputKg()); assertTrue(healthy.configured());
        assertEquals("Waiting for inputs", rows.stream().filter(p -> p.facility().equals("blocked")).findFirst().orElseThrow().status());
        var planned = rows.stream().filter(p -> p.facility().equals("new")).findFirst().orElseThrow();
        assertEquals("Under construction", planned.status()); assertNull(planned.outputKg());
        assertFalse(rows.stream().filter(p -> p.facility().equals("byproduct")).findFirst().orElseThrow().configured());
        assertTrue(CommodityProducers.rows(state, "earth", "refined_gold").isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> rows.clear());
    }
    private IndustrialFacility facility(String id, String body, String application, String ownership, int tier) {
        return new IndustrialFacility(id, body, application, "owner", ownership, tier, 10, "industrial_worker", false, 0);
    }
    private IndustryAccount account(String id, double output) {
        return new IndustryAccount(id, Map.of(), output > 0 ? Map.of("crude_steel", output) : Map.of(), Map.of(),
                0, 0, 0, 0, 0, 0, 0, false, 0, 0, 10);
    }
}
