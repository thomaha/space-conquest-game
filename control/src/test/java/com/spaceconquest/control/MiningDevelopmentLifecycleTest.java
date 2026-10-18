package com.spaceconquest.control;

import com.spaceconquest.control.command.*;
import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.industry.*;
import com.spaceconquest.engine.market.*;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class MiningDevelopmentLifecycleTest {
    private static final List<String> MINES = List.of("mining_outpost", "copper_ore_mining", "aluminum_ore_mining", "silicates_mining", "carbon_mining");
    private static final List<String> REFINERIES = List.of("pyro_iron_smelting", "alloy_steel", "copper_refining", "aluminum_refining", "silicon_refining");
    @TempDir Path directory;

    @Test void expandedMinesConsumeOnlyDiscoveredMatchingDepositsAndStopAfterExhaustionAndReload() throws Exception {
        for (String app : MINES) {
            var state = complete(build(world(), app, 1, null));
            var factory = state.industrialFacilities().getLast();
            var expansion = new BuildDevelopedFactoryCommand("corp", "research-world", app, 1, 2, factory.id());
            var quote = expansion.quote(state); assertTrue(quote.valid(), quote.blocker());
            assertEquals(100, quote.materialsKg().get("metalworking_tools_l0")); assertEquals(100, quote.work());
            state = complete(reload(expansion.apply(state))); factory = state.industrialFacilities().getLast();
            assertEquals(300, DevelopedFactory.installation(factory).machinery().stream().mapToDouble(FactoryInstallation.Machine::kg).sum());
            var recipe = IndustryRecipeCatalog.find(app); var source = recipe.inputSources().getFirst();
            double available = source.kgPerBatch() * 1.25;
            state = state.withGeologicalDeposits(List.of(deposit("live", source.materialId(), available, true, "research-world"),
                    deposit("hidden", source.materialId(), 100000, false, "research-world"),
                    deposit("remote", source.materialId(), 100000, true, "mars"), deposit("other", source.materialId().equals("carbon") ? "iron_ore" : "carbon", 100000, true, "research-world")));
            var workers = Map.of(factory.id(), factory.allocatedWorkers());
            var energy = Map.of(factory.id(), new ProductionWork.EnergyBudget(recipe.work().energyKwhPerBatch() * 2, 0));
            var result = new IndustryMarketProcessor().process(state, workers, Map.of(), workers, energy);
            double extracted = result.industryAccounts().stream().filter(a -> !a.facilityId().equals("solar"))
                    .mapToDouble(a -> a.producedKg().getOrDefault(source.materialId(), 0.0)).sum();
            assertEquals(available, extracted, 1e-8);
            assertEquals(0, result.deposits().stream().filter(d -> d.id().equals("live")).findFirst().orElseThrow().remainingVolumeKg(), 1e-8);
            assertTrue(result.deposits().stream().filter(d -> !d.id().equals("live")).allMatch(d -> d.remainingVolumeKg() == 100000));
            assertEquals(recipe.work().energyKwhPerBatch() * 1.25, result.productionEnergyKwh().get("research-world"), 1e-8);
            state = reload(state.toBuilder().commercialHubs(result.hubs()).industryAccounts(result.industryAccounts()).marketAccounts(result.marketAccounts())
                    .corporations(result.corporations()).empires(result.empires()).geologicalDeposits(result.deposits()).build());
            var stopped = new IndustryMarketProcessor().process(state, workers, Map.of(), workers, energy);
            assertTrue(stopped.industryAccounts().stream().allMatch(a -> a.producedKg().isEmpty()));
            assertTrue(stopped.productionEnergyKwh().isEmpty());
        }
    }

    @Test void paidMinesFeedEveryConstructionMaterialChainOnNormalTicksAcrossReload() throws Exception {
        var state = world();
        for (String app : MINES) state = build(state, app, 1, null);
        for (String app : REFINERIES) state = build(state, app, 1, null);
        state = complete(state);
        for (var factory : List.copyOf(state.industrialFacilities())) if (MINES.contains(factory.applicationId()))
            state = build(state, factory.applicationId(), 2, factory.id());
        state = complete(reload(state));
        var hub = state.commercialHubs().getFirst(); var orders = new HashMap<>(hub.activeOrders());
        for (String product : List.of("refined_iron", "steel", "refined_copper", "refined_aluminum", "silicon"))
            orders.put(product, new MarketOrder(product, 0, 0, 10, 0));
        var deposits = new ArrayList<GeologicalDeposit>();
        for (String app : MINES) { String product = IndustryRecipeCatalog.find(app).outputsKg().keySet().iterator().next();
            orders.put(product, new MarketOrder(product, 0, 0, 10, 0)); deposits.add(deposit(app, product, 5000, true, "research-world")); }
        state = state.withCommercialHubs(List.of(hub.withInventory(state.turn(), orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)))
                .withGeologicalDeposits(deposits);
        var engine = new SpaceConquestEngine(42); engine.applyGameState(state);
        var contracted = new HashSet<String>(); var produced = new HashMap<String, Double>(); var sold = new HashMap<String, Double>();
        for (int day = 0; day < 60; day++) {
            state = engine.getGameState();
            for (var factory : state.industrialFacilities()) if (!factory.id().equals("solar") && !contracted.contains(factory.applicationId())) {
                var recipe = IndustryRecipeCatalog.find(factory.applicationId());
                String product = recipe.outputsKg().keySet().stream().filter(id -> !recipe.factory().byproductMaterialIds().contains(id)).findFirst().orElseThrow();
                var forecast = GridSupplyPricing.forecast(state);
                var offer = FacilitySupplyPricing.offers(state, state.commercialHubs().getFirst(), forecast.tariffs().getOrDefault("research-world", .02),
                        forecast.productionEnergyKwh(), factory.id(), product).stream().filter(o -> o.materialId().equals(product)).findFirst().orElse(null);
                if (offer == null) continue;
                var ordered = SupplyProcurement.accept(state, "contract-" + factory.applicationId(), factory.id(), "hub", product, 1000,
                        offer.retailPricePerKg() * IndustryMarketProcessor.WHOLESALE_SHARE * 1.1, state.turn() + 40);
                if (ordered != state) { contracted.add(factory.applicationId()); state = ordered; }
            }
            engine.applyGameState(state); engine.stepTurn(); state = engine.getGameState();
            for (var factory : state.industrialFacilities()) if (!factory.id().equals("solar")) {
                var account = state.industryAccounts().stream().filter(a -> a.facilityId().equals(factory.id())).findFirst().orElseThrow();
                if (account.producedKg().isEmpty()) continue;
                produced.merge(factory.applicationId(), account.producedKg().values().stream().mapToDouble(Double::doubleValue).sum(), Double::sum);
                sold.merge(factory.applicationId(), account.salesCredits(), Double::sum);
                assertTrue(account.wageCostsCredits() > 0); assertTrue(account.powerCostsCredits() > 0);
                if (REFINERIES.contains(factory.applicationId())) assertTrue(account.inputCostsCredits() > 0);
            }
            if (day == 14) { var loaded = reload(state); assertEquals(state.geologicalDeposits(), loaded.geologicalDeposits());
                assertEquals(state.businessLedger(), loaded.businessLedger()); assertEquals(state.industryAccounts(), loaded.industryAccounts());
                assertEquals(state.commercialHubs(), loaded.commercialHubs()); engine = new SpaceConquestEngine(42); engine.applyGameState(loaded); }
        }
        var all = new ArrayList<>(MINES); all.addAll(REFINERIES);
        assertTrue(contracted.containsAll(all), "Contracted applications: " + contracted);
        assertTrue(produced.keySet().containsAll(all), "Actual production: " + produced);
        assertTrue(all.stream().allMatch(app -> sold.getOrDefault(app, 0.0) > 0), "Actual sales: " + sold);
        for (String app : MINES) {
            var deposit = state.geologicalDeposits().stream().filter(d -> d.id().equals(app)).findFirst().orElseThrow();
            assertEquals(5000 - deposit.remainingVolumeKg(), produced.getOrDefault(app, 0.0), 1e-6);
        }
    }

    private GameState world() throws Exception {
        var knowledge = new ArrayList<>(MINES); knowledge.addAll(REFINERIES); knowledge.addAll(List.of("industrial_production", "electricity", "solar_power"));
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e8, 0, List.of("sol"), List.of(), Map.of(), knowledge, List.of());
        var state = ResearchTestWorld.staffed(GameState.builder().empires(List.of(owner)).corporations(List.of(
                new Corporation("corp", "Corp", "owner", "research-world", "EXTRACTION", 1e8, List.of(), List.of(), List.of()))).build());
        var planet = new Planet("research-world", "World", "", 5.97e24, 9.81, SolarRadiation.AU_KM, 0, 12742, "terrestrial", "breathable", true, 1,
                List.of(), List.of(), state.solarSystems().getFirst().planets().getFirst().populations());
        var orders = new HashMap<String, MarketOrder>(); var targets = new HashMap<String, HubStockTarget>();
        for (String id : List.of("refined_iron", "refined_aluminum", "refined_copper", "silicon", "metalworking_tools_l0", "food_matrix", "purified_water", "oxygen_gas", "consumer_goods", "luxury_goods"))
            orders.put(id, new MarketOrder(id, 1000000, 0, 1, 0));
        for (String app : MINES) IndustryRecipeCatalog.find(app).outputsKg().keySet().forEach(id -> { orders.put(id, new MarketOrder(id, 0, 10000, 10, 0)); targets.put(id, new HubStockTarget(10000, 10000, true)); });
        for (String app : REFINERIES) IndustryRecipeCatalog.find(app).outputsKg().keySet().forEach(id -> targets.put(id, new HubStockTarget(20000, 20000, true)));
        return state.toBuilder().solarSystems(List.of(new SolarSystem("sol", "Sol", "", 0, 0, 0, SolarRadiation.SOLAR_MASS_KG, 1392700, "Yellow", List.of(planet), List.of())))
                .commercialHubs(List.of(new CommercialHub("hub", "research-world", 0, 1e9, orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), 10, orders, targets)))
                .marketAccounts(List.of(new MarketAccount("hub", 1e8))).industrialFacilities(List.of(com.spaceconquest.engine.scenario.ScenarioFactoryAssets.commission(new IndustrialFacility("solar", "research-world", "solar_power", "owner",
                        IndustrialFacility.PUBLIC_STATE, 1, 100, "technician", false, 0))))
                .industryAccounts(List.of(IndustryAccount.empty("solar").withOperatingCash(50000))).build();
    }
    private GeologicalDeposit deposit(String id, String material, double kg, boolean discovered, String body) {
        return new GeologicalDeposit(id, body, material, kg, kg, 1, discovered, "corp");
    }
    private GameState build(GameState state, String app, int size, String id) {
        var command = new BuildDevelopedFactoryCommand("corp", "research-world", app, 1, size, id);
        assertTrue(command.validate(state), command.quote(state).blocker()); return command.apply(state);
    }
    private GameState complete(GameState state) {
        for (int day = 0; day < 20 && !state.expansionProjects().isEmpty(); day++) state = new IndustryProcessor().processIndustrialProduction(state);
        assertTrue(state.expansionProjects().isEmpty()); return state;
    }
    private GameState reload(GameState state) throws Exception {
        var manager = new SaveGameManager(directory); var file = manager.save("mining", state, 1, GameClock.START_TIME.toString());
        return manager.load(file.toFile()).toGameState(state.turn(), state.status());
    }
}
