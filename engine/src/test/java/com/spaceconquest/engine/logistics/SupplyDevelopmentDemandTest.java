package com.spaceconquest.engine.logistics;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.Empire;
import com.spaceconquest.engine.GameState;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SupplyDevelopmentDemandTest {
    @Test
    void batchedHubRequestsMatchSingleHubValidation() throws Exception {
        var state = state(List.of("sol"));

        assertEquals(SupplyDevelopmentDemand.requests(state, "source"),
                SupplyDevelopmentDemand.requestsByHub(state).get("source"));
    }

    @Test
    void uncontrolledSupplyPlansAreNotIncluded() throws Exception {
        var state = state(List.of());

        assertEquals(Map.of(), SupplyDevelopmentDemand.requestsByHub(state));
    }

    private GameState state(List<String> controlledSystems) throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1_000, 0,
                controlledSystems, List.of(), Map.of(), List.of(), List.of());
        var source = new CommercialHub("source", "earth", 0, 10_000, 0, 10, Map.of());
        var destination = new CommercialHub("destination", "mars", 0, 10_000, 0, 10, Map.of());
        var plan = new SupplyDevelopmentPlan("plan", "owner", "source", "destination",
                "steel", 100, 100, 0, "", false);
        return GameState.builder().empires(List.of(owner)).solarSystems(DataModelLoader.loadSolarSystems())
                .commercialHubs(List.of(source, destination)).supplyDevelopmentPlans(List.of(plan)).build();
    }
}
