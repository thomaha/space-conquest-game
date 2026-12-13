package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FoodQualityIndustryTest {
    @Test void qualityFoodPreparationProducesDeclaredYieldAndDiscardsUnrecoveredMass() throws Exception {
        for (String app : List.of("fine_food_preparation", "exclusive_food_preparation")) {
            var state = world(app); var recipe = IndustryRecipeCatalog.find(app); var end = execute(state, 1);
            var account = end.industryAccounts().getFirst(); var input = recipe.inputsKg().entrySet().iterator().next();
            String primaryOutput = recipe.outputsKg().keySet().stream()
                    .filter(output -> !recipe.infrastructure().byproductMaterialIds().contains(output)).findFirst().orElseThrow();
            double batches = account.producedKg().getOrDefault(primaryOutput, 0.0) / recipe.outputsKg().get(primaryOutput);
            assertTrue(batches > 0, app);
            recipe.outputsKg().forEach((output, kg) -> assertEquals(kg * batches,
                    account.producedKg().getOrDefault(output, 0.0), 1e-9, output));
            double outputMass = account.producedKg().values().stream().mapToDouble(Double::doubleValue).sum();
            double remainingInput = account.inputStockKg().getOrDefault(input.getKey(), 0.0);
            double consumedInput = input.getValue() - remainingInput;
            assertEquals(recipe.outputsKg().values().stream().mapToDouble(Double::doubleValue).sum() * batches,
                    outputMass, 1.0);
            assertTrue(consumedInput > outputMass, app + " should leave some process loss unrecovered");
            assertTrue(Collections.disjoint(recipe.outputsKg().keySet(), recipe.infrastructure().byproductMaterialIds()),
                    app + " does not create a tracked residue product");
            var last = end.hubs().getFirst();
            var elements = new TreeMap<String, Double>();
            recipe.outputsKg().keySet().forEach(output -> {
                var unsold = account.unsoldStockKg().getOrDefault(output, 0.0);
                account.oreInventory().elementsKg(output, unsold)
                        .forEach((element, kg) -> elements.merge(element, kg, Double::sum));
                var order = last.activeOrders().get(output);
                order.oreInventory().elementsKg(output, order.supplyKg())
                        .forEach((element, kg) -> elements.merge(element, kg, Double::sum));
            });
            account.inputOreInventory().elementsKg(input.getKey(), remainingInput)
                    .forEach((element, kg) -> elements.merge(element, kg, Double::sum));
            OreAssay.standard(input.getKey()).elementsKg(consumedInput + remainingInput).forEach((e, kg) ->
                    assertTrue(elements.getOrDefault(e, 0.0) <= kg + 2.0, app + " cannot create " + e));
            assertTrue(execute(state, 0).industryAccounts().getFirst().producedKg().isEmpty());
            assertTrue(execute(state.withIndustryAccounts(List.of(IndustryAccount.empty("factory"))), 1)
                    .industryAccounts().getFirst().producedKg().isEmpty());
            var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
            orders.put(input.getKey(), orders.get(input.getKey()).withSupply(0));
            assertTrue(execute(state.withCommercialHubs(List.of(hub.withInventory(0, 0, orders))), 1)
                    .industryAccounts().getFirst().producedKg().isEmpty());
            var generation = DevelopmentKnowledge.definition(app).generation(1);
            assertEquals(recipe.outputsKg(), generation.recipe().outputsKg());
            assertFalse(generation.size(1).equipment().isEmpty());
            assertFalse(generation.researchRequirements().isEmpty());
            var owner = state.empires().getFirst();
            var locked = new Empire(owner.id(), owner.name(), owner.raceId(), owner.societyStructure(), owner.treasuryCredits(),
                    0, owner.controlledSystemIds(), owner.ministries(), owner.systemGovernorAssignments(), List.of("industrial_production"), List.of());
            assertTrue(execute(state.withEmpires(List.of(locked)), 1).industryAccounts().getFirst().producedKg().isEmpty());
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10), generation.size(10).materialsKg().get(id), 1.0));
        }
    }
    private GameState world(String app) throws Exception {
        var known = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { known.add(t.id()); t.applications().forEach(a -> known.add(a.id())); });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e9, 0, List.of("sol"), List.of(), Map.of(), known, List.of());
        var recipe = IndustryRecipeCatalog.find(app);
        var factory = installMachinery(ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app,
                "owner", IndustrialFacility.PUBLIC_STATE, 1, recipe.workersPerBatch(), "industrial_worker", false, 0)), recipe);
        var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 2, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        recipe.outputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, 0, kg, 8, 0)));
        var state = GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner)).industrialFacilities(List.of(factory))
                .industryAccounts(List.of(IndustryAccount.empty(factory.id()).withOperatingCash(1e9)))
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e6, 1000, 10, orders)))
                .developmentKnowledge(DevelopmentKnowledge.empty().learn("owner", app, 1))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
        assertTrue(DevelopedFactory.canOperate(state, factory), "installed equipment for " + app);
        assertTrue(IndustryRecipeCatalog.isUnlocked(state, factory), "unlock for " + app);
        return state;
    }
    private IndustrialFacility installMachinery(IndustrialFacility facility, IndustryRecipeCatalog.Recipe recipe) throws Exception {
        var generation = DevelopmentKnowledge.definition(recipe.applicationId()).generation(1);
        var materials = DataModelLoader.loadMaterials();
        var installed = generation.equipment().stream().map(need -> {
            var material = materials.stream().filter(m -> m.equipment() != null
                    && m.equipment().type().equals(need.type()) && m.equipment().level() >= need.minimumLevel())
                    .findFirst().orElseThrow();
            return new FactoryInstallation.Machine(material.id(), need.type(), material.equipment().level(), need.quantityKg());
        }).toList();
        var equipment = recipe.work().equipment().withInstallation(new FactoryInstallation(generation.level(), 1, installed, List.of()));
        return new IndustrialFacility(facility.id(), facility.planetId(), facility.applicationId(), facility.ownerEntityId(),
                facility.ownershipType(), facility.tier(), facility.allocatedWorkers(), facility.workerProfessionId(), false, 0, equipment);
    }
    private IndustryMarketProcessor.TurnResult execute(GameState state, double energy) {
        var factory = state.industrialFacilities().getFirst(); var recipe = IndustryRecipeCatalog.find(factory.applicationId());
        var processor = new IndustryMarketProcessor();
        var workers = Map.of("factory", factory.allocatedWorkers());
        var restocked = processor.replenishInputs(state, workers, null);
        var productionState = state.toBuilder().turn(state.turn() + 1).empires(restocked.empires())
                .corporations(restocked.corporations()).commercialHubs(restocked.hubs())
                .marketAccounts(restocked.marketAccounts()).industryAccounts(restocked.industryAccounts())
                .businessLedger(restocked.businessLedger()).geologicalDeposits(restocked.deposits())
                .wildResourceStocks(restocked.wildResourceStocks()).build();
        return processor.process(productionState, workers, Map.of(),
                Map.of("factory", factory.allocatedWorkers()), Map.of("factory", new ProductionWork.EnergyBudget(recipe.work().energyKwhPerBatch() * energy, 0)));
    }
}
