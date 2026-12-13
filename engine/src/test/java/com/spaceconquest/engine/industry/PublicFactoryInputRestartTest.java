package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.CommercialHub;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.BusinessOperatingPlan;
import com.spaceconquest.engine.economy.BusinessTestWorld;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PublicFactoryInputRestartTest {
    @Test
    void restocksInputsForUnmetOutputDemandAfterInputStarvation() throws Exception {
        GameState initial = BusinessTestWorld.create("industrial_soil_cultivation");
        IndustrialFacility configured = initial.industrialFacilities().stream()
                .filter(value -> value.applicationId().equals("food_processing")).findFirst().orElseThrow();
        IndustrialFacility plant = com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(
                new IndustrialFacility(configured.id(), configured.planetId(), configured.applicationId(), "owner",
                        IndustrialFacility.PUBLIC_STATE, configured.tier(), configured.allocatedWorkers(),
                        configured.workerProfessionId(), false, 0, configured.productionEquipment()));
        var facilities = new ArrayList<>(initial.industrialFacilities());
        facilities.replaceAll(value -> value.id().equals(plant.id()) ? plant : value);
        var accounts = new ArrayList<>(initial.industryAccounts());
        accounts.replaceAll(value -> value.facilityId().equals(plant.id())
                ? value.withOperatingCash(1_000_000) : value);
        CommercialHub hub = initial.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        orders.put("harvested_crops", new MarketOrder("harvested_crops", 100_000, 1_000, 2, 0));
        orders.put("food_matrix", new MarketOrder("food_matrix", 0, 1_000, 4, 0));
        orders.put("agricultural_biomass", new MarketOrder("agricultural_biomass", 0, 1_000, 2, 0));
        hub = hub.withInventory(initial.turn(), orders.values().stream()
                .mapToDouble(MarketOrder::supplyKg).sum(), orders);
        var idleDecision = new BusinessOperatingPlan.Decision(0, false,
                "ui.industry.operating.decision.no_order_backed_work", 0, 0);
        initial = initial.toBuilder().industrialFacilities(facilities).industryAccounts(accounts)
                .commercialHubs(java.util.List.of(hub)).businessLedger(initial.businessLedger()
                        .withDecisions(Map.of(plant.id(), idleDecision))).build();

        var result = new IndustryMarketProcessor().replenishInputs(initial, Map.of(plant.id(), 0), null);

        assertTrue(result.industryAccounts().stream().filter(value -> value.facilityId().equals(plant.id()))
                        .findFirst().orElseThrow().inputStockKg().getOrDefault("harvested_crops", 0.0) > 0,
                "state-run production should restock inputs for unmet output demand after an idle day");
        assertTrue(result.hubs().getFirst().activeOrders().get("harvested_crops").supplyKg() < 100_000,
                "the restarted input request should actually purchase available local stock");
    }
}
