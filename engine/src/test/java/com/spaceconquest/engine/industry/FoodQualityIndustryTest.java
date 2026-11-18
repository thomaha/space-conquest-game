package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FoodQualityIndustryTest {
    @Test void qualityFoodRoutesPayForFiniteFeedAndWorkAndConserveElements() throws Exception {
        for (String app : List.of("fine_food_preparation", "exclusive_food_preparation")) {
            var state = world(app); var recipe = IndustryRecipeCatalog.find(app); var end = execute(state, 1);
            var account = end.industryAccounts().getFirst(); var input = recipe.inputsKg().entrySet().iterator().next();
            String output = recipe.outputsKg().keySet().iterator().next();
            assertEquals(1000, account.producedKg().get(output), 1e-9);
            assertTrue(account.inputCostsCredits() > 0, output);
            assertEquals(recipe.work().energyKwhPerBatch(), end.productionEnergyKwh().get("earth"), 1e-9);
            var last = end.hubs().getFirst(); double sold = last.activeOrders().get(output).supplyKg();
            var elements = new TreeMap<>(account.oreInventory().elementsKg(output, account.unsoldStockKg().getOrDefault(output, 0.0)));
            last.activeOrders().get(output).oreInventory().elementsKg(output, sold).forEach((e, kg) -> elements.merge(e, kg, Double::sum));
            OreAssay.standard(input.getKey()).elementsKg(input.getValue()).forEach((e, kg) -> assertEquals(kg, elements.get(e), 1e-7));
            assertTrue(execute(state, 0).industryAccounts().getFirst().producedKg().isEmpty());
            assertTrue(execute(state.withIndustryAccounts(List.of(IndustryAccount.empty("factory"))), 1)
                    .industryAccounts().getFirst().producedKg().isEmpty());
            var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
            orders.put(input.getKey(), orders.get(input.getKey()).withSupply(0));
            assertTrue(execute(state.withCommercialHubs(List.of(hub.withInventory(0, 0, orders))), 1)
                    .industryAccounts().getFirst().producedKg().isEmpty());
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertFalse(generation.size(1).equipment().isEmpty());
            assertFalse(generation.researchRequirements().isEmpty());
            var owner = state.empires().getFirst();
            var locked = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), owner.treasuryCredits(),
                    0, owner.controlledSystemIds(), owner.ministries(), owner.systemGovernorAssignments(), List.of("industrial_production"), List.of());
            assertTrue(execute(state.withEmpires(List.of(locked)), 1).industryAccounts().getFirst().producedKg().isEmpty());
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), 1e-8));
        }
    }
    private GameState world(String app) throws Exception {
        var known = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var recipe = IndustryRecipeCatalog.find(app);
        var factory = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner", IndustrialFacility.PUBLIC_STATE,
                1, recipe.workersPerBatch(), "industrial_worker", false, 0));
        var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 2, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        recipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, kg, 8, 0)));
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner)).industrialFacilities(List.of(factory))
                .industryAccounts(List.of(IndustryAccount.empty(factory.id()).withOperatingCash(1e9)))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e6, 1000, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
    }
    private IndustryMarketProcessor.TurnResult execute(GameState state, double energy) {
        var factory = state.industrialFacilities().getFirst(); var recipe = IndustryRecipeCatalog.find(factory.applicationId());
        return new IndustryMarketProcessor().process(state, Map.of("factory", factory.allocatedWorkers()), Map.of(),
                Map.of("factory", factory.allocatedWorkers()), Map.of("factory", new ProductionWork.EnergyBudget(recipe.work().energyKwhPerBatch() * energy, 0)));
    }
}
