package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ScenarioFactoryAssetsTest {
    @Test void allStartingErasEndowRealInstalledMetalworkingAssetsAndMatchingKnowledge() throws Exception {
        for (var era : GameStartScenario.values()) {
            var state = new GalaxyGenerator().generateGameState(2, 0, era);
            var factories = state.industrialFacilities().stream().filter(f -> DevelopmentKnowledge.definition(f.applicationId()) != null).toList();
            assertFalse(factories.isEmpty());
            for (var factory : factories) {
                var installation = DevelopedFactory.installation(factory);
                assertNotNull(installation); assertEquals(1, factory.tier());
                assertTrue(DevelopedFactory.canOperate(state, factory));
                var needs = DevelopmentKnowledge.definition(factory.applicationId()).generation(1).size(installation.size()).equipment();
                assertEquals(needs.stream().mapToDouble(n -> n.quantityKg()).sum() * DevelopedFactory.equipmentPools(factory), installation.machinery().stream().mapToDouble(m -> m.kg()).sum(), 1e-6);
                assertTrue(installation.retiredMachinery().isEmpty());
            }
            assertTrue(state.commercialHubs().stream().allMatch(h -> h.activeOrders().get("metalworking_tools_l0") == null
                    || h.activeOrders().get("metalworking_tools_l0").supplyKg() == 0), "Opening installed assets are not loose market goods");
        }
    }
}
