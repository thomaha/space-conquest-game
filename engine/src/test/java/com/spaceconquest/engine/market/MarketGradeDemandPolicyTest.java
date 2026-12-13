package com.spaceconquest.engine.market;

import com.spaceconquest.engine.DataModelLoader;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MarketGradeDemandPolicyTest {
    @Test
    void maintenanceDemandUsesLowestLocallyProducedGradeThatCanSatisfyIt() throws IOException {
        var demand = Map.of("metalworking_tools_l0", 10_000.0,
                "metalworking_tools_l1", 25.0,
                "refined_iron", 300.0);

        var routed = MarketGradeDemandPolicy.routeToLocalProductionGrades(demand,
                Set.of("metalworking_tools_l1", "metalworking_tools_l3"), DataModelLoader.loadMaterials());

        assertEquals(10_025.0, routed.get("metalworking_tools_l1"), 1e-9);
        assertEquals(300.0, routed.get("refined_iron"), 1e-9);
        assertFalse(routed.containsKey("metalworking_tools_l0"));
        assertFalse(routed.containsKey("metalworking_tools_l3"));
    }

    @Test
    void exactGradeProducerKeepsItsOwnOrderAndHigherGradeDoesNotCreateDuplicateDemand() throws IOException {
        var routed = MarketGradeDemandPolicy.routeToLocalProductionGrades(
                Map.of("metalworking_tools_l0", 10_000.0, "metalworking_tools_l1", 25.0),
                Set.of("metalworking_tools_l0", "metalworking_tools_l1"), DataModelLoader.loadMaterials());

        assertEquals(10_000.0, routed.get("metalworking_tools_l0"), 1e-9);
        assertEquals(25.0, routed.get("metalworking_tools_l1"), 1e-9);
    }
}
