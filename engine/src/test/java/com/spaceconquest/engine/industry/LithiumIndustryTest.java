package com.spaceconquest.engine.industry;

import com.spaceconquest.engine.*;
import com.spaceconquest.engine.economy.MarketAccount;
import com.spaceconquest.engine.market.MarketProcessor;
import com.spaceconquest.engine.scenario.ScenarioFactoryAssets;
import com.spaceconquest.engine.technology.DevelopmentCatalogValidation;
import com.spaceconquest.engine.technology.DevelopmentKnowledge;
import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class LithiumIndustryTest {
    @TempDir Path directory;
    private static final String POND = "lithium_brine_evaporation";
    private static final List<String> APPS = List.of("lithium_ore_mining", "spodumene_beneficiation", "spodumene_activation",
            "spodumene_acid_leaching", "lithium_refining", "lithium_carbonate_purification", "lime_hydration",
            "lithium_brine_extraction", POND, "lithium_brine_cleanup", "lithium_brine_carbonation",
            "lithium_hydroxide_conversion", "lithium_chloride_preparation", "lithium_metal_electrolysis", "lco_cathode_manufacturing");

    @Test void lithiumCarbonateReferencePriceCoversTheRefiningRouteInputBill() {
        var recipe = recipe("lithium_refining");
        double inputs = recipe.inputsKg().entrySet().stream()
                .mapToDouble(entry -> entry.getValue() * MarketProcessor.basePricePerKg(entry.getKey())).sum();
        double outputs = recipe.outputsKg().entrySet().stream()
                .mapToDouble(entry -> entry.getValue() * MarketProcessor.basePricePerKg(entry.getKey())).sum();

        assertEquals(8.10, MarketProcessor.basePricePerKg("lithium_carbonate"), 1e-9);
        assertTrue(outputs > inputs, "reference output value should exceed purchased input value");
    }

    @Test void separateChemicalAndMetalProductsConserveActualLithiumAndCapital() throws Exception {
        DevelopmentCatalogValidation.validate(DataModelLoader.loadTechnologies(), DataModelLoader.loadMaterials());
        for (String app : APPS) {
            var state = world(app); var recipe = recipe(app); var result = execute(state, app, 1);
            var account = result.industryAccounts().getFirst();
            var receipt = account;
            if (app.equals(POND)) {
                assertTrue(account.producedKg().isEmpty()); var held = account.pendingProduction().getFirst();
                receipt = new IndustryAccount("held", held.outputsKg(), held.outputsKg(), Map.of(), 0, 0, 0, 0, 0, 0)
                        .withOreInventory(held.oreInventory());
            }
            var actual = receipt;
            recipe.outputsKg().forEach((id, kg) -> assertEquals(kg, actual.producedKg().getOrDefault(id, 0.0), 1e-3, app + "/" + id));
            assertConserved(state, recipe, receipt);
            assertEquals(recipe.work().energyKwhPerBatch(), result.productionEnergyKwh().get("earth"), 1e-3, app);
            assertTrue(account.operatingCashCredits() >= 0, app);
            var generation = DevelopmentKnowledge.definition(app).generation(1); assertEquals(recipe, generation.recipe(), app);
            assertEquals(1000, recipe.work().equipment().referenceCrew(), app);
            generation.size(1).materialsKg().forEach((id, kg) -> assertEquals(kg * FactorySizing.multiplier(10),
                    generation.size(10).materialsKg().get(id), .01, app));
            assertEquals(generation.size(1).equipment().getFirst().quantityKg() * FactorySizing.multiplier(10),
                    generation.size(10).equipment().getFirst().quantityKg(), .01, app);
        }
        assertEquals(100000, recipe("lithium_carbonate_purification").outputsKg().get("battery_lithium_carbonate"));
        assertEquals(18918.9189189189, OreAssay.standard("battery_lithium_carbonate").elementsKg(100000).get("Li"), 1e-5);
        assertFalse(recipe("lithium_refining").outputsKg().containsKey("refined_lithium"));
        assertFalse(recipe("lithium_refining").inputsKg().containsKey("lithium_ore"));
        assertEquals(9500, recipe("lithium_metal_electrolysis").outputsKg().get("refined_lithium"));
        assertTrue(recipe("lco_cathode_manufacturing").inputsKg().containsKey("battery_lithium_carbonate"));
        assertFalse(recipe("lco_cathode_manufacturing").inputsKg().containsKey("refined_lithium"));
        var recycledState = world("lco_black_mass_leaching");
        var recycled = execute(recycledState, "lco_black_mass_leaching", 1).industryAccounts().getFirst();
        assertEquals(52857.142857142855, recycled.producedKg().get("lithium_carbonate"), 1e-5);
        assertConserved(recycledState, recipe("lco_black_mass_leaching"), recycled);
    }

    @Test void paidPondInventoryWaits540DaysPersistsAndOccupiesItsLine() throws Exception {
        var start = world(POND); var admitted = execute(start, POND, 1);
        var holding = admitted.industryAccounts().getFirst();
        assertTrue(holding.producedKg().isEmpty()); assertTrue(holding.unsoldStockKg().isEmpty());
        assertEquals(1, holding.pendingProduction().size());
        assertEquals(540, holding.pendingProduction().getFirst().readyTurn());
        assertEquals(0, admitted.hubs().getFirst().activeOrders().get("lithium_salar_brine").supplyKg(), 1e-6);
        var pending = holding.pendingProduction();
        assertEquals(pending, holding.withPowerCost(10).withSubsidy(20).withPublicSubsidy(true)
                .withOperatingCash(1e12).withPaidWorkers(500).pendingProduction());
        assertEquals(pending, holding.withDailyTransactions(holding).pendingProduction());
        var staged = after(start, admitted).withTurn(1); var orders = orders(staged);
        orders.put("lithium_salar_brine", orders.get("lithium_salar_brine").withSupply(24000000));
        staged = withOrders(staged, orders);
        var blocked = execute(staged, POND, 1);
        assertTrue(blocked.industryAccounts().getFirst().producedKg().isEmpty());
        assertEquals(24000000, blocked.hubs().getFirst().activeOrders().get("lithium_salar_brine").supplyKg(), 1e-6);
        assertEquals(1, blocked.industryAccounts().getFirst().pendingProduction().size());
        var saves = new SaveGameManager(directory); var saved = after(staged, blocked);
        var path = saves.save("pending-brine", saved, 1, GameClock.START_TIME.toString());
        var loaded = saves.load(path.toFile()).toGameState(saved.turn(), saved.status());
        assertEquals(pending, loaded.industryAccounts().getFirst().pendingProduction());
        var early = execute(loaded.withTurn(539), POND, 0);
        assertTrue(early.industryAccounts().getFirst().producedKg().isEmpty());
        var mature = execute(after(loaded, early).withTurn(540), POND, 0);
        var completed = mature.industryAccounts().getFirst();
        recipe(POND).outputsKg().forEach((id, kg) -> assertEquals(kg, completed.producedKg().get(id), 1e-3));
        assertTrue(completed.pendingProduction().isEmpty());
        assertTrue(execute(after(loaded, mature).withTurn(541), POND, 0).industryAccounts().getFirst().producedKg().isEmpty());
    }

    @Test void laterPondChargesCannotMatureWithEarlierMaterial() throws Exception {
        var state = world(POND); var orders = orders(state);
        orders.put("lithium_salar_brine", orders.get("lithium_salar_brine").withSupply(12000000));
        state = withOrders(state, orders); var first = execute(state, POND, 1);
        state = after(state, first).withTurn(10); orders = orders(state);
        orders.put("lithium_salar_brine", orders.get("lithium_salar_brine").withSupply(24000000));
        state = withOrders(state, orders); var second = execute(state, POND, 1);
        assertEquals(2, second.industryAccounts().getFirst().pendingProduction().size());
        assertEquals(1, second.industryAccounts().getFirst().pendingProduction().stream().mapToDouble(PendingProduction::batches).sum());
        var early = execute(after(state, second).withTurn(540), POND, 0);
        assertEquals(1200000, early.industryAccounts().getFirst().producedKg().get("concentrated_lithium_brine"), 1e-3);
        assertEquals(1, early.industryAccounts().getFirst().pendingProduction().size());
        var later = execute(after(state, early).withTurn(550), POND, 0);
        assertEquals(1200000, later.industryAccounts().getFirst().producedKg().get("concentrated_lithium_brine"), 1e-3);
        assertTrue(later.industryAccounts().getFirst().pendingProduction().isEmpty());
    }

    @Test void leanOreAndFiniteChemicalsBoundProduction() throws Exception {
        var state = world("spodumene_beneficiation"); var orders = orders(state); var feed = orders.get("lithium_ore");
        var assay = DataModelLoader.loadMaterials().stream().filter(m -> m.id().equals("lithium_ore")).findFirst().orElseThrow().depositAssays().get(1);
        orders.put("lithium_ore", feed.withInventory(new OreInventory(List.of(new OreLot("lithium_ore", "lean", feed.supplyKg(), assay)))));
        state = withOrders(state, orders); var account = execute(state, "spodumene_beneficiation", 1).industryAccounts().getFirst();
        assertConserved(state, recipe("spodumene_beneficiation"), account);
        double kg = account.producedKg().get("spodumene_concentrate");
        assertTrue(AssayProductionTestAssertions.plannedElementKg(state, recipe("spodumene_beneficiation"), account,
                "spodumene_concentrate", "Li") > 0);
        for (String app : List.of("lithium_refining", "lithium_brine_carbonation", "lithium_carbonate_purification")) {
            var base = world(app);
            assertTrue(execute(withOrders(base, Map.of()), app, 1).industryAccounts().getFirst().producedKg().isEmpty());
            assertTrue(execute(base, app, 0).industryAccounts().getFirst().producedKg().isEmpty());
        }
        var geology = GeologicalSurveySeeder.seed(GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).build());
        assertTrue(geology.geologicalDeposits().stream().anyMatch(d -> d.planetId().equals("earth") && d.materialId().equals("lithium_salar_brine")));
    }

    private GameState after(GameState state, IndustryMarketProcessor.TurnResult result) {
        return state.toBuilder().empires(result.empires()).corporations(result.corporations()).commercialHubs(result.hubs())
                .marketAccounts(result.marketAccounts()).industryAccounts(result.industryAccounts()).geologicalDeposits(result.deposits()).build();
    }

    private void assertConserved(GameState state, IndustryRecipeCatalog.Recipe recipe, IndustryAccount account) {
        if (recipe.assayProcess() != null) {
            AssayProductionTestAssertions.assertMatchesDeclaredPlan(state, recipe, account);
            return;
        }
        var inputs = new TreeMap<String, Double>(); var outputs = new TreeMap<String, Double>();
        for (var source : recipe.inputSources()) {
            var order = state.commercialHubs().getFirst().activeOrders().get(source.materialId());
            var assay = source.source() != ProcessInput.Source.MARKET ? OreAssay.standard(source.materialId())
                    : order.oreInventory().assay(source.materialId(), order.supplyKg());
            assay.elementsKg(source.kgPerBatch()).forEach((e, kg) -> inputs.merge(e, kg, Double::sum));
        }
        account.producedKg().forEach((id, kg) -> account.oreInventory().assay(id, kg).elementsKg(kg)
                .forEach((e, amount) -> outputs.merge(e, amount, Double::sum)));
        if (account.refineryState().latestReceipt() != null) account.refineryState().latestReceipt().residue().elementsKg().forEach((e, amount) -> outputs.merge(e, amount, Double::sum)); var elements = new HashSet<>(inputs.keySet()); elements.addAll(outputs.keySet());
        elements.forEach(e -> assertEquals(inputs.getOrDefault(e, 0.0), outputs.getOrDefault(e, 0.0),
                1e-4, recipe.applicationId() + "/" + e));
    }

    private GameState world(String app) throws Exception {
        var recipe = recipe(app); var orders = new TreeMap<String, MarketOrder>();
        recipe.inputsKg().forEach((id, kg) -> orders.put(id, new MarketOrder(id, kg, 0, 1, 0)));
        recipe.outputsKg().forEach((id, kg) -> orders.compute(id, (key, old) -> old == null
                ? new MarketOrder(id, 0, kg, 1, 0)
                : new MarketOrder(id, old.supplyKg(), Math.max(old.demandKg(), kg),
                        old.pricePerKg(), old.shortcomingScore(), old.oreInventory())));
        var known = new ArrayList<String>();
        for (var technology : DataModelLoader.loadTechnologies()) {
            known.add(technology.id()); technology.applications().forEach(a -> known.add(a.id()));
        }
        var owner = new Empire("owner", "Owner", "human", "Individualist", 1e12, 0,
                List.of("sol"), List.of(), Map.of(), known, List.of());
        var facility = ScenarioFactoryAssets.commission(new IndustrialFacility("factory", "earth", app, "owner",
                IndustrialFacility.PUBLIC_STATE, 1, 1000, recipe.work().equipment().operatorProfession(), false, 0));
        var deposits = recipe.inputSources().stream().filter(i -> i.source() == ProcessInput.Source.DEPOSIT)
                .map(i -> new GeologicalDeposit(i.materialId(), "earth", i.materialId(), i.kgPerBatch(),
                        i.kgPerBatch(), 1, true, "owner")).toList();
        return GameState.builder().solarSystems(DataModelLoader.loadSolarSystems()).empires(List.of(owner))
                .industrialFacilities(List.of(facility)).geologicalDeposits(deposits)
                .commercialHubs(List.of(new CommercialHub("hub", "earth", 0, 1e14,
                        recipe.inputsKg().values().stream().mapToDouble(Double::doubleValue).sum(), 10, orders)))
                .industryAccounts(List.of(IndustryAccount.empty("factory").withOperatingCash(1e12)))
                .marketAccounts(List.of(new MarketAccount("hub", 0))).build();
    }

    private Map<String, MarketOrder> orders(GameState state) {
        return new TreeMap<>(state.commercialHubs().getFirst().activeOrders());
    }
    private GameState withOrders(GameState state, Map<String, MarketOrder> orders) {
        var hub = state.commercialHubs().getFirst();
        return state.withCommercialHubs(List.of(hub.withInventory(state.turn(),
                orders.values().stream().mapToDouble(MarketOrder::supplyKg).sum(), orders)));
    }
    private IndustryMarketProcessor.TurnResult execute(GameState state, String app, double energyFraction) {
        return new IndustryMarketProcessor().process(state, Map.of("factory", 1000), Map.of(), Map.of("factory", 1000),
                Map.of("factory", new ProductionWork.EnergyBudget(recipe(app).work().energyKwhPerBatch() * energyFraction, 0)));
    }
    private IndustryRecipeCatalog.Recipe recipe(String app) { return IndustryRecipeCatalog.find(app); }
}
