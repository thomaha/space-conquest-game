package com.spaceconquest.control;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.technology.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class MetalProductionLifecycleTest {
    @TempDir Path directory;
    @Test void copperResearchConstructionAndFiniteOreBecomeFundedMarketProductsThroughReload() throws Exception {
        chain("copper_ore_mining", "copper_refining", "copper_ore", "refined_copper", 600);
    }
    @Test void aluminumResearchConstructionAndFiniteOreBecomeFundedMarketProductsThroughReload() throws Exception {
        chain("aluminum_ore_mining", "aluminum_refining", "aluminum_ore", "refined_aluminum", 500);
    }
    @Test void siliconResearchConstructionAndFiniteSilicatesBecomeFundedMarketProductsThroughReload() throws Exception {
        chain("silicates_mining", "silicon_refining", "silicates", "silicon", 500);
    }

    @Test void constructionUsesApplicationMinimumTierAndRejectsAnIncompatibleGravitySite() throws Exception {
        var knowledge = new ArrayList<String>();
        DataModelLoader.loadTechnologies().forEach(t -> { knowledge.add(t.id()); t.applications().forEach(a -> knowledge.add(a.id())); });
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e8, 0, List.of("sol"), List.of(), Map.of(), knowledge, List.of());
        var low = new Planet("low", "Low", "", 1e20, .1, 1e8, 0, 1000, "terrestrial", "vacuum", false, 0, List.of(), List.of(), List.of());
        var high = new Planet("high", "High", "", 1e24, 9.81, 1e8, 0, 10000, "terrestrial", "vacuum", false, 0, List.of(), List.of(), List.of());
        var system = new SolarSystem("sol", "Sol", "", 0, 0, 0, 1e30, 1e6, "Yellow", List.of(low, high), List.of());
        var state = GameState.builder().empires(List.of(owner)).solarSystems(List.of(system)).build();
        for (var recipe : IndustryRecipeCatalog.all()) if (recipe.factory() != null && recipe.minTier() > 1) {
            var equipment = ProductionWork.initialEquipment(recipe.applicationId());
            String site = recipe.infrastructure().permitsSite(state, "low") ? "low" : "high";
            var build = new BuildFacilityCommand(site, recipe.applicationId(), "owner", IndustrialFacility.PUBLIC_STATE,
                    equipment.referenceOperators(), equipment.operatorProfession());
            assertTrue(build.validate(state));
            assertEquals(recipe.minTier(), build.apply(state).expansionProjects().getFirst().targetTier(), recipe.applicationId());
        }
        assertFalse(new BuildFacilityCommand("high", "zero_g_platinum", "owner", IndustrialFacility.PUBLIC_STATE, 100, "industrial_worker").validate(state));
    }

    @Test void allThreeRefineriesPayForWorkersInputsAndElectricityOnNormalTicksThroughReload() throws Exception {
        var apps = List.of("copper_refining", "aluminum_refining", "silicon_refining");
        var knowledge = new ArrayList<>(apps); knowledge.addAll(List.of("industrial_production", "electricity", "solar_power"));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e8, 0, List.of("sol"), List.of(), Map.of(), knowledge, List.of());
        var state = ResearchTestWorld.staffed(GameState.builder().empires(List.of(owner)).corporations(List.of(
                new Corporation("corp", "Corp", "owner", "research-world", "METALLURGY", 1e8, List.of(), List.of(), List.of()))).build());
        var planet = new Planet("research-world", "Research world", "", 5.97e24, 9.81, SolarRadiation.AU_KM, 0, 12742,
                "terrestrial", "breathable", true, 1, List.of(), List.of(), state.solarSystems().getFirst().planets().getFirst().populations());
        state = state.withSolarSystems(List.of(new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG,
                1392700, "Yellow", List.of(planet), List.of())));
        var orders = new HashMap<String, MarketOrder>();
        for (String material : List.of("refined_iron", "refined_aluminum", "refined_copper", "silicon", "metalworking_tools_l0",
                "aluminum_ore", "copper_ore", "silicates", "carbon", "food_matrix", "purified_water", "oxygen_gas", "consumer_goods", "luxury_goods"))
            orders.put(material, new MarketOrder(material, 1000000, 0, 1, 0));
        var targets = new HashMap<String, com.spaceconquest.engine.market.HubStockTarget>();
        for (String app : apps) IndustryRecipeCatalog.find(app).outputsKg().keySet().forEach(id -> {
            orders.put(id, new MarketOrder(id, 0, 0, 10, 0));
            targets.put(id, new com.spaceconquest.engine.market.HubStockTarget(10000, 10000, true));
        });
        // Keep the construction goods available; production receipts below track newly manufactured output.
        for (String id : List.of("refined_aluminum", "refined_copper", "silicon")) orders.put(id, new MarketOrder(id, 10000, 0, 10, 0));
        state = state.toBuilder().commercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e9,
                        orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders, targets)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e8)))
                .industrialFacilities(List.of(com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("solar", "research-world", "solar_power", "owner", IndustrialFacility.PUBLIC_STATE,
                        1, 100, "technician", false, 0))))
                .industryAccounts(List.of(IndustryAccount.empty("solar").withOperatingCash(50000))).build();
        for (String app : apps) {
            var command = new BuildDevelopedFactoryCommand("corp", "research-world", app, 1, 1, null);
            assertTrue(command.validate(state)); state = command.apply(state);
        }
        var totals = new HashMap<String, Double>(); var engine = new SpaceConquestEngine(42); engine.applyGameState(state);
        for (int day = 0; day < 20; day++) {
            engine.stepTurn(); state = engine.getGameState();
            if (day == 5) {
                for (var factory : state.industrialFacilities()) if (apps.contains(factory.applicationId())) {
                    var recipe = IndustryRecipeCatalog.find(factory.applicationId());
                    String product = recipe.outputsKg().keySet().stream().filter(id -> !recipe.factory().byproductMaterialIds().contains(id)).findFirst().orElseThrow();
                    var ordered = com.spaceconquest.engine.market.SupplyProcurement.accept(state, "order-" + factory.applicationId(), factory.id(),
                            "hub", product, 5000, 100, state.turn() + 20);
                    assertNotSame(state, ordered, "The buyer must fund an actual accepted contract"); state = ordered;
                }
                engine.applyGameState(state);
            }
            for (var factory : state.industrialFacilities()) if (apps.contains(factory.applicationId())) {
                var receipt = state.industryAccounts().stream().filter(a -> a.facilityId().equals(factory.id())).findFirst().orElseThrow();
                if (receipt.producedKg().isEmpty()) continue;
                totals.merge(factory.applicationId(), receipt.producedKg().values().stream().mapToDouble(Double::doubleValue).sum(), Double::sum);
                assertTrue(receipt.wageCostsCredits() > 0); assertTrue(receipt.inputCostsCredits() > 0); assertTrue(receipt.powerCostsCredits() > 0);
                assertTrue(receipt.salesCredits() > 0);
            }
            if (day == 9) {
                var saves = new SaveGameManager(directory); var file = saves.save("paid-metals", state, 1, GameClock.START_TIME.toString());
                var loaded = saves.load(file.toFile()).toGameState(state.turn(), state.status());
                assertEquals(state.industrialFacilities(), loaded.industrialFacilities());
                assertEquals(state.industryAccounts(), loaded.industryAccounts()); assertEquals(state.commercialHubs(), loaded.commercialHubs());
                assertEquals(state.businessLedger(), loaded.businessLedger()); assertEquals(state.marketAccounts(), loaded.marketAccounts());
                engine = new SpaceConquestEngine(42); engine.applyGameState(loaded);
            }
        }
        assertTrue(totals.keySet().containsAll(apps), totals + " " + state.businessLedger().operatingDecisions() + " " + state.powerGrids());
        assertTrue(state.expansionProjects().isEmpty());
    }

    private void chain(String mine, String refinery, String ore, String metal, double outputPerBatch) throws Exception {
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e8, 0, List.of("sol"), List.of(), Map.of(), List.of("industrial_production"), List.of());
        var state = ResearchTestWorld.staffed(GameState.builder().empires(List.of(owner))
                .corporations(List.of(new Corporation("corp", "Corp", "owner", "research-world", "METALLURGY", 1e8, List.of(), List.of(), List.of()))).build());
        var research = new ResearchProcessor(new Random() { @Override public double nextDouble() { return .01; } });
        var queue = new CommandQueue();
        var orders = new HashMap<String, MarketOrder>();
        for (String id : List.of("refined_iron", "refined_aluminum", "refined_copper", "silicon", "carbon", "metalworking_tools_l0"))
            orders.put(id, new MarketOrder(id, 10000, 1e6, 1, 0));
        state = state.toBuilder().commercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e8, 60000, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e8))).build();
        for (String application : List.of(mine, refinery)) {
            var equipment = ProductionWork.initialEquipment(application);
            var build = new BuildFacilityCommand("research-world", application, "corp", IndustrialFacility.PRIVATE_CORPORATE,
                    equipment.referenceOperators(), equipment.operatorProfession());
            assertFalse(build.validate(state));
            var start = new StartResearchCommand("owner", application, true, 30); assertTrue(start.validate(state));
            queue.submit(start); state = queue.drainAndExecute(state);
            for (int tick = 0; tick < 100 && !state.researchProjects().isEmpty(); tick++) {
                var result = new ResearchTickProcessor().process(state, List.of(), research);
                state = state.toBuilder().empires(result.empires()).researchProjects(result.projects()).applicationOptimizations(result.optimizations()).build();
            }
            assertTrue(state.empires().getFirst().unlockedTechIds().contains(application));
            state = new ResolveApplicationResearchCommand("owner", application, true).apply(state);
            assertTrue(build.validate(state)); queue.submit(build); state = queue.drainAndExecute(state);
        }
        orders = new HashMap<>(state.commercialHubs().getFirst().activeOrders());
        for (String id : IndustryRecipeCatalog.find(refinery).outputsKg().keySet()) orders.putIfAbsent(id, new MarketOrder(id, 0, 1e6, 1, 0));
        orders.put(ore, new MarketOrder(ore, 0, 1e6, 1, 0));
        state = state.toBuilder().commercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e8, 40000, 10, orders)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e8))).build();
        for (int tick = 0; tick < 20 && !state.expansionProjects().isEmpty(); tick++) state = new IndustryProcessor().processIndustrialProduction(state);
        assertTrue(state.expansionProjects().isEmpty());
        assertEquals(9700, state.commercialHubs().getFirst().activeOrders().get("metalworking_tools_l0").supplyKg());
        var installed = state.industrialFacilities().stream().filter(f -> f.applicationId().equals(refinery)).findFirst().orElseThrow();
        assertEquals(1, DevelopedFactory.installation(installed).sophistication());
        assertEquals(100, DevelopedFactory.installation(installed).machinery().getFirst().kg());
        orders = new HashMap<>(state.commercialHubs().getFirst().activeOrders());
        orders.put(metal, new MarketOrder(metal, 0, 1e6, 1, 0));
        state = state.toBuilder().commercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e8,
                        orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders)))
                .geologicalDeposits(List.of(new GeologicalDeposit("ore", "research-world", ore, 750, 750, 1, true, "corp"))).build();
        var saves = new SaveGameManager(directory); var file = saves.save("metals", state, 1, GameClock.START_TIME.toString());
        state = saves.load(file.toFile()).toGameState(state.turn(), state.status());
        var workers = new HashMap<String, Integer>(); var budgets = new HashMap<String, ProductionWork.EnergyBudget>();
        state.industrialFacilities().forEach(f -> { workers.put(f.id(), f.allocatedWorkers()); budgets.put(f.id(), new ProductionWork.EnergyBudget(10000, 0)); });
        double priorCash = state.corporations().getFirst().liquidCapitalReserves() + state.marketAccounts().getFirst().unsettledSalesCredits();
        var result = new IndustryMarketProcessor().process(state, workers, Map.of(), workers, budgets);
        assertEquals(priorCash, result.corporations().getFirst().liquidCapitalReserves() + result.marketAccounts().getFirst().unsettledSalesCredits(), 1e-6);
        assertEquals(0, result.deposits().getFirst().remainingVolumeKg(), 1e-8);
        assertEquals(outputPerBatch * .75, result.hubs().getFirst().activeOrders().get(metal).supplyKg(), 1e-8);
        assertTrue(result.industryAccounts().stream().anyMatch(a -> a.soldKg().containsKey(metal)));
        state = state.toBuilder().commercialHubs(result.hubs()).industryAccounts(result.industryAccounts()).marketAccounts(result.marketAccounts())
                .geologicalDeposits(result.deposits()).empires(result.empires()).corporations(result.corporations()).build();
        file = saves.save("completed", state, 1, GameClock.START_TIME.toString());
        var reloaded = saves.load(file.toFile()).toGameState(state.turn(), state.status());
        assertEquals(state.industryAccounts(), reloaded.industryAccounts());
        assertEquals(state.commercialHubs(), reloaded.commercialHubs());
    }
}
