package com.spaceconquest.engine.scenario;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.MarketStockpilePolicy;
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
                assertNotNull(installation); assertTrue(factory.tier() >= 1, era + "/" + factory.applicationId());
                var needs = DevelopmentKnowledge.definition(factory.applicationId()).generation(1).size(installation.size()).equipment();
                var generation = DevelopmentKnowledge.definition(factory.applicationId()).generation(1);
                if (state.developmentKnowledge().meets(state, factory.ownerEntityId(), generation.productRequirements()))
                    assertTrue(DevelopedFactory.canOperate(state, factory), factory.applicationId());
                assertEquals(needs.stream().mapToDouble(n -> n.quantityKg()).sum() * DevelopedFactory.equipmentPools(factory), installation.machinery().stream().mapToDouble(m -> m.kg()).sum(), 1e-6);
                assertTrue(installation.retiredMachinery().isEmpty());
                double embodiedKg = installation.embodiedMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum();
                assertEquals(generation.size(installation.size()).materialsKg().values().stream().mapToDouble(Double::doubleValue).sum()
                        * DevelopedFactory.equipmentPools(factory), embodiedKg, Math.max(1e-6, embodiedKg * 1e-12));
                assertEquals(installation.embodiedMaterialsKg().values().stream().mapToDouble(Double::doubleValue).sum()
                                + installation.machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum(),
                        installation.installedMaterialSourcesKg().values().stream().mapToDouble(Double::doubleValue).sum(),
                        Math.max(1e-6, installation.installedMaterialSourcesKg().values().stream()
                                .mapToDouble(Double::doubleValue).sum() * 1e-12));
                assertEquals(EquipmentRecoveryCatalog.constructionRecoveryProfiles(generation,
                                MaterialGradePolicy.catalog()).keySet(),
                        installation.constructionRecoveryOutputsKgPerInputKg().keySet());
                assertEquals(embodiedKg, installation.constructionMaterialReceipts().stream()
                        .mapToDouble(FactoryConstructionMaterialReceipt::quantityKg).sum(), Math.max(1e-6, embodiedKg * 1e-12));
            }
            for (var hub : state.commercialHubs()) {
                var order = hub.activeOrders().get("metalworking_tools_l0");
                if (order == null) continue;
                double expectedStock = Math.max(MarketStockpilePolicy.baseTargetKg(order.resourceId()),
                        Math.max(0, order.demandKg()) * MarketStockpilePolicy.refillHorizonDays());
                assertEquals(Math.round(expectedStock), Math.round(order.supplyKg()),
                        "Opening installed assets must not be duplicated into loose market stock " + era);
            }
        }
    }
}
