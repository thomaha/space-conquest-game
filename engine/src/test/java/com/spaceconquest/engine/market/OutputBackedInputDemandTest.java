package com.spaceconquest.engine.market;

import com.spaceconquest.engine.DataModelLoader;
import com.spaceconquest.engine.GameState;
import com.spaceconquest.engine.MarketOrder;
import com.spaceconquest.engine.economy.BusinessTestWorld;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OutputBackedInputDemandTest {
    @Test
    void stockedFoodOutputDoesNotCreateExtraCropInputDemand() throws Exception {
        GameState withProcessor = BusinessTestWorld.create("industrial_soil_cultivation");
        var hub = withProcessor.commercialHubs().getFirst();
        var orders = new HashMap<>(hub.activeOrders());
        MarketOrder food = orders.get("food_matrix");
        orders.put("food_matrix", new MarketOrder("food_matrix", 1.0e9,
                food.demandKg(), food.pricePerKg(), food.shortcomingScore()));
        withProcessor = withProcessor.withCommercialHubs(java.util.List.of(hub.withInventory(
                withProcessor.turn(), orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));

        GameState withoutProcessor = withoutProcessor(withProcessor);
        var processor = new MarketDemandProcessor();
        double baseline = processor.refresh(withoutProcessor, DataModelLoader.loadRaces()).getFirst()
                .activeOrders().get("harvested_crops").demandKg();
        double stockedOutputDemand = processor.refresh(withProcessor, DataModelLoader.loadRaces()).getFirst()
                .activeOrders().get("harvested_crops").demandKg();

        assertEquals(baseline, stockedOutputDemand, 1e-6);
    }

    private GameState withoutProcessor(GameState state) {
        var facilities = state.industrialFacilities().stream()
                .filter(facility -> !"processor".equals(facility.id())).toList();
        var accounts = state.industryAccounts().stream()
                .filter(account -> !"processor".equals(account.facilityId())).toList();
        var hubIds = new HashMap<>(state.facilityMarketHubIds());
        hubIds.remove("processor");
        return state.toBuilder().industrialFacilities(facilities).industryAccounts(accounts)
                .facilityMarketHubIds(Map.copyOf(hubIds)).build();
    }
}
